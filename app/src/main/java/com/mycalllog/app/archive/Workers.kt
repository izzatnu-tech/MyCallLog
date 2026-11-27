package com.mycalllog.app.archive

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.CallLog
import android.telephony.TelephonyManager
import androidx.work.BackoffPolicy
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.mycalllog.app.Prefs
import com.mycalllog.app.widget.Widgets
import java.util.concurrent.TimeUnit

class ArchiveWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val full = inputData.getBoolean("full", false)
        val prefs = Prefs.get(applicationContext)
        return try {
            LegacyMigration.run(applicationContext)
            ArchiveEngine.sync(applicationContext, full)
            if (full && ArchiveEngine.hasContacts(applicationContext) &&
                System.currentTimeMillis() - prefs.lastContactsRefresh > 20 * 3600_000L) {
                ArchiveEngine.refreshContacts(applicationContext)
            }
            Widgets.updateAll(applicationContext)
            Result.success()
        } catch (e: SecurityException) {
            prefs.lastFailure = System.currentTimeMillis(); prefs.lastError = "PERMISSION"
            ArchiveEngine.log(applicationContext, "ERROR", "PERMISSION", "call log permission missing")
            Widgets.updateAll(applicationContext)
            Result.failure()
        } catch (e: Exception) {
            prefs.lastFailure = System.currentTimeMillis(); prefs.failures = prefs.failures + 1
            prefs.lastError = e.javaClass.simpleName
            ArchiveEngine.log(applicationContext, "ERROR", "SYNC_FAIL", e.javaClass.simpleName + ": " + (e.message ?: ""))
            if (runAttemptCount < 5) Result.retry() else Result.failure()
        }
    }
}

object Archive {
    private const val PERIODIC = "archive_periodic"
    private const val DAILY = "archive_full_daily"
    private const val NOW = "archive_now"

    fun schedule(ctx: Context) {
        val wm = WorkManager.getInstance(ctx)
        wm.enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<ArchiveWorker>(15, TimeUnit.MINUTES)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS).build())
        wm.enqueueUniquePeriodicWork(DAILY, ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<ArchiveWorker>(24, TimeUnit.HOURS)
                .setInputData(workDataOf("full" to true))
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 60, TimeUnit.SECONDS).build())
    }

    /** Run soon (debounced: a newer request replaces a pending one). */
    fun now(ctx: Context, full: Boolean = false, delaySec: Long = 3) {
        WorkManager.getInstance(ctx).enqueueUniqueWork(if (full) "$NOW-full" else NOW, ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<ArchiveWorker>()
                .setInitialDelay(delaySec, TimeUnit.SECONDS)
                .setInputData(workDataOf("full" to full))
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS).build())
    }

    fun nowFlow(ctx: Context) = WorkManager.getInstance(ctx).getWorkInfosForUniqueWorkFlow("$NOW-full")

    private var observer: ContentObserver? = null

    /** Event-driven capture while the process is alive. */
    fun observe(ctx: Context) {
        if (observer != null || !ArchiveEngine.hasCallLog(ctx)) return
        val app = ctx.applicationContext
        val o = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { now(app, delaySec = 2) }
        }
        try {
            app.contentResolver.registerContentObserver(CallLog.Calls.CONTENT_URI, true, o)
            observer = o
        } catch (_: Exception) {
        }
    }
}

/** Call ended / boot / app updated → catch up. */
class ArchiveReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        when (intent.action) {
            TelephonyManager.ACTION_PHONE_STATE_CHANGED -> {
                if (intent.getStringExtra(TelephonyManager.EXTRA_STATE) == TelephonyManager.EXTRA_STATE_IDLE)
                    Archive.now(ctx, delaySec = 4)
            }
            else -> {
                Archive.schedule(ctx)
                Archive.now(ctx, full = true, delaySec = 20)
            }
        }
    }
}
