package com.mycalllog.app;

import android.Manifest;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.provider.CallLog;

/** Copies new calls from the phone's call log into the app's own database. */
public class CallSync {

    static final int JOB_PERIODIC = 1;
    static final int JOB_NOW = 2;

    /** @return number of calls that were new. */
    public static synchronized int sync(Context ctx) {
        if (ctx.checkSelfPermission(Manifest.permission.READ_CALL_LOG) != PackageManager.PERMISSION_GRANTED) {
            return 0;
        }
        Db helper = Db.get(ctx);
        long last = helper.maxDate();
        // Look back a week before the newest saved call, so nothing slips through.
        long from = last > 0 ? last - 7L * 24 * 3600 * 1000 : 0;

        String[] proj = {CallLog.Calls.NUMBER, CallLog.Calls.CACHED_NAME, CallLog.Calls.TYPE,
                CallLog.Calls.DATE, CallLog.Calls.DURATION};
        int added = 0;
        Cursor c = null;
        SQLiteDatabase db = helper.getWritableDatabase();
        try {
            c = ctx.getContentResolver().query(CallLog.Calls.CONTENT_URI, proj,
                    CallLog.Calls.DATE + ">=?", new String[]{String.valueOf(from)},
                    CallLog.Calls.DATE + " ASC");
            if (c == null) return 0;
            db.beginTransaction();
            while (c.moveToNext()) {
                if (Db.insert(db, c.getString(0), c.getString(1), c.getInt(2), c.getLong(3), c.getLong(4))) {
                    added++;
                }
            }
            db.setTransactionSuccessful();
        } catch (Exception e) {
            // ignore; next run will retry
        } finally {
            if (db.inTransaction()) db.endTransaction();
            if (c != null) c.close();
        }
        AutoBackup.maybeRun(ctx);
        return added;
    }

    public static void schedulePeriodic(Context ctx) {
        JobScheduler js = ctx.getSystemService(JobScheduler.class);
        if (js == null) return;
        if (js.getPendingJob(JOB_PERIODIC) != null) return;
        JobInfo job = new JobInfo.Builder(JOB_PERIODIC, new ComponentName(ctx, SyncJobService.class))
                .setPeriodic(15 * 60 * 1000L)
                .setPersisted(true)
                .build();
        js.schedule(job);
    }

    /** Run a sync a few seconds from now (used right after a call ends). */
    public static void scheduleSoon(Context ctx) {
        JobScheduler js = ctx.getSystemService(JobScheduler.class);
        if (js == null) return;
        JobInfo job = new JobInfo.Builder(JOB_NOW, new ComponentName(ctx, SyncJobService.class))
                .setMinimumLatency(5000)
                .setOverrideDeadline(60000)
                .build();
        js.schedule(job);
    }

    public static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences("settings", Context.MODE_PRIVATE);
    }
}
