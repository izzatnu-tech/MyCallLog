package com.mycalllog.app.archive

import android.content.Context
import android.os.PowerManager
import android.os.StatFs
import androidx.sqlite.db.SimpleSQLiteQuery
import com.mycalllog.app.Prefs
import com.mycalllog.app.data.AppDb

enum class HealthState { OK, WARN, STOPPED }

data class HealthCheck(val title: String, val ok: Boolean?, val detail: String, val fix: String? = null)

data class HealthReport(
    val state: HealthState,
    val summary: String,
    val checks: List<HealthCheck>,
    val archived: Int,
    val suspect: Int,
    val lastSuccess: Long,
    val lastFull: Long,
    val lastBackup: Long,
    val dbBytes: Long,
    val freeBytes: Long,
)

object Health {

    fun batteryUnrestricted(ctx: Context): Boolean =
        ctx.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(ctx.packageName) ?: false

    /** Light check: no heavy queries. Honest: never green when something is actually wrong. */
    fun quick(ctx: Context): HealthState {
        val p = Prefs.get(ctx)
        if (!ArchiveEngine.hasCallLog(ctx)) return HealthState.STOPPED
        if (p.lastError == "INTEGRITY") return HealthState.STOPPED
        val now = System.currentTimeMillis()
        if (p.lastSuccess == 0L) return HealthState.WARN
        if (p.failures >= 3 && now - p.lastSuccess > 24 * 3600_000L) return HealthState.STOPPED
        if (p.failures > 0 || now - p.lastSuccess > 6 * 3600_000L) return HealthState.WARN
        return HealthState.OK
    }

    /** Full report (runs SQL; call off the main thread). */
    fun report(ctx: Context, integrity: Boolean = false): HealthReport {
        val p = Prefs.get(ctx)
        val db = AppDb.get(ctx)
        val checks = mutableListOf<HealthCheck>()
        val now = System.currentTimeMillis()

        val callLog = ArchiveEngine.hasCallLog(ctx)
        checks += HealthCheck("صلاحية سجل المكالمات", callLog,
            if (callLog) "ممنوحة" else "غير ممنوحة — الأرشفة متوقفة", if (callLog) null else "PERM_CALLLOG")
        val phone = ArchiveEngine.hasPhoneState(ctx)
        checks += HealthCheck("صلاحية الهاتف", phone,
            if (phone) "ممنوحة (الالتقاط فور انتهاء المكالمة ومعلومات الخط)" else "غير ممنوحة — الالتقاط يعتمد على الفحص الدوري فقط",
            if (phone) null else "PERM_PHONE")
        val contacts = ArchiveEngine.hasContacts(ctx)
        checks += HealthCheck("صلاحية جهات الاتصال (اختيارية)", if (contacts) true else null,
            if (contacts) "ممنوحة" else "غير ممنوحة — تظهر الأرقام دون الأسماء الحالية", if (contacts) null else "PERM_CONTACTS")
        val battery = batteryUnrestricted(ctx)
        checks += HealthCheck("العمل في الخلفية والبطارية", battery,
            if (battery) "بدون قيود" else "مقيّد — قد يتأخر الفحص الدوري", if (battery) null else "BATTERY")

        var integrityOk: Boolean? = null
        if (integrity) {
            integrityOk = try {
                db.openHelper.readableDatabase.query("PRAGMA quick_check").use { c -> c.moveToFirst() && c.getString(0) == "ok" }
            } catch (e: Exception) { false }
            if (integrityOk == false) p.lastError = "INTEGRITY" else if (p.lastError == "INTEGRITY") p.lastError = ""
        }
        checks += HealthCheck("سلامة قاعدة البيانات", integrityOk,
            when (integrityOk) { true -> "سليمة"; false -> "خلل — يلزم إصلاح"; null -> "لم تُفحص في هذه الجلسة" },
            if (integrityOk == false) "REPAIR" else null)

        val archived = db.calls().count()
        val suspect = db.calls().suspectCount()
        val syncAge = if (p.lastSuccess == 0L) null else now - p.lastSuccess
        checks += HealthCheck("آخر فحص ناجح", syncAge?.let { it < 6 * 3600_000L },
            if (p.lastSuccess == 0L) "لم يتم بعد" else ago(syncAge!!))
        checks += HealthCheck("آخر فحص شامل للاكتمال", if (p.lastFullCheck == 0L) null else now - p.lastFullCheck < 48 * 3600_000L,
            if (p.lastFullCheck == 0L) "لم يتم بعد"
            else ago(now - p.lastFullCheck) + " — في سجل الهاتف ${p.lastFullFound}، أُضيف ${p.lastFullAdded} غير مؤرشف")
        if (p.failures > 0) checks += HealthCheck("محاولات فاشلة متتالية", false, "${p.failures} (${p.lastError})")

        val dbFile = ctx.getDatabasePath(AppDb.NAME)
        val dbBytes = (dbFile.length() + java.io.File(dbFile.path + "-wal").length())
        val free = try { StatFs(dbFile.parent).availableBytes } catch (_: Exception) { -1L }
        checks += HealthCheck("التخزين", free < 0 || free > 200L * 1024 * 1024,
            "قاعدة البيانات ${mb(dbBytes)} — المتاح ${if (free < 0) "غير متاح" else mb(free)}")
        val lastBk = db.meta().lastBackup()
        checks += HealthCheck("آخر نسخة احتياطية", lastBk?.let { it.verified && now - it.time < 8L * 24 * 3600_000 },
            lastBk?.let { ago(now - it.time) + if (it.verified) " — تم التحقق" else " — لم يتم التحقق" } ?: "لا توجد نسخة",
            if (lastBk == null) "BACKUP" else null)

        val state = quick(ctx)
        val summary = when (state) {
            HealthState.OK -> "الأرشفة تعمل بشكل طبيعي"
            HealthState.WARN -> if (p.failures > 0) "جارٍ الاسترداد بعد خطأ" else "تعمل مع ملاحظات تحتاج انتباهك"
            HealthState.STOPPED -> "الأرشفة متوقفة — يلزم تدخل"
        }
        return HealthReport(state, summary, checks, archived, suspect, p.lastSuccess, p.lastFullCheck,
            lastBk?.time ?: 0, dbBytes, free)
    }

    /** Diagnostics without names or numbers. */
    fun diagnostics(ctx: Context): String {
        val r = report(ctx, integrity = true)
        val db = AppDb.get(ctx)
        val sb = StringBuilder()
        sb.appendLine("MyLog diagnostics — ${java.util.Date()}")
        sb.appendLine("app=${com.mycalllog.app.BuildConfig.VERSION_NAME} sdk=${android.os.Build.VERSION.SDK_INT} device=${ArchiveEngine.deviceLabel()}")
        sb.appendLine("state=${r.state} archived=${r.archived} suspect=${r.suspect} dbBytes=${r.dbBytes} free=${r.freeBytes}")
        r.checks.forEach { sb.appendLine("- ${it.title}: ${it.ok} | ${it.detail}") }
        sb.appendLine("--- log (no names/numbers) ---")
        db.meta().recentLog(200).forEach { sb.appendLine("${java.util.Date(it.time)} ${it.level} ${it.code} ${it.message}") }
        return sb.toString()
    }

    fun repair(ctx: Context): String {
        val db = AppDb.get(ctx)
        return try {
            db.openHelper.writableDatabase.execSQL("REINDEX")
            db.calls().checkpoint(SimpleSQLiteQuery("PRAGMA wal_checkpoint(TRUNCATE)"))
            val ok = db.openHelper.readableDatabase.query("PRAGMA integrity_check").use { c -> c.moveToFirst() && c.getString(0) == "ok" }
            if (ok) { Prefs.get(ctx).lastError = ""; "تم إعادة بناء الفهارس والتحقق: سليمة" }
            else "ما زال هناك خلل. استعد آخر نسخة احتياطية سليمة (دمج)."
        } catch (e: Exception) { "تعذر الإصلاح: ${e.javaClass.simpleName}" }
    }

    fun ago(ms: Long): String {
        val m = ms / 60000
        return when {
            m < 1 -> "قبل لحظات"
            m < 60 -> "قبل $m دقيقة"
            m < 1440 -> "قبل ${m / 60} ساعة"
            else -> "قبل ${m / 1440} يوم"
        }
    }

    fun mb(b: Long) = if (b < 1024 * 1024) "${b / 1024} KB" else "%.1f MB".format(b / 1048576.0)
}
