package com.mycalllog.app.archive

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.mycalllog.app.Prefs
import com.mycalllog.app.data.AppDb
import com.mycalllog.app.data.CallEntity
import com.mycalllog.app.data.ImportRecord
import com.mycalllog.app.data.Normalize

/**
 * Moves the archive of the first version (calls.db) into the new database.
 * Non-destructive: the old file is kept (renamed) and every old row is checked by content
 * in the new database before the migration is marked done.
 */
object LegacyMigration {

    const val OLD = "calls.db"
    const val KEPT = "calls_v1_backup.db"

    fun run(ctx: Context) {
        val prefs = Prefs.get(ctx)
        if (prefs.legacyDone) return
        val file = ctx.getDatabasePath(OLD)
        if (!file.exists()) { prefs.legacyDone = true; return }
        val db = AppDb.get(ctx)
        val dao = db.calls()
        val dev = ArchiveEngine.deviceId(ctx)
        val region = ArchiveEngine.region(ctx)
        val old = SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY)
        var total = 0; var added = 0; var dup = 0; var missing = 0
        try {
            val fps = ArrayList<String>()
            old.rawQuery("SELECT number, name, type, date, duration FROM calls", null).use { c ->
                db.beginTransaction()
                try {
                    while (c.moveToNext()) {
                        total++
                        val raw = c.getString(0) ?: ""
                        val name = c.getString(1)?.takeIf { it.isNotBlank() }
                        val type = c.getInt(2); val date = c.getLong(3); val dur = c.getLong(4)
                        val p = Normalize.number(raw, region)
                        val fp = Normalize.fingerprint(p.norm, date, type, dur)
                        fps += fp
                        if (name != null) ArchiveEngine.recordName(db.meta(), p.norm, name, date)
                        if (dao.countFingerprint(fp) > 0) { dup++; continue }
                        val id = dao.insertIgnore(
                            CallEntity(sourceId = null, deviceId = dev, rawNumber = raw, normNumber = p.norm,
                                countryCode = p.countryCode, nameAtCall = name, type = type, date = date, duration = dur,
                                phoneAccountId = null, simSlot = null, simLabel = null, operatorName = null, tech = null,
                                presentation = null, importSource = "legacy_v1", fingerprint = fp,
                                suspect = dao.countNear(p.norm, date - 2000, date + 2000) > 0)
                        )
                        if (id > 0) added++ else dup++
                    }
                    db.setTransactionSuccessful()
                } finally { db.endTransaction() }
            }
            // Content verification: every old call must exist in the new archive.
            for (fp in fps) if (dao.countFingerprint(fp) == 0) missing++
        } finally {
            old.close()
        }
        val ok = missing == 0
        db.meta().insertImport(ImportRecord(time = System.currentTimeMillis(), source = "legacy_v1", fileName = OLD,
            found = total, added = added, duplicates = dup, suspect = 0, invalid = missing,
            status = if (ok) "OK" else "VERIFY_FAILED", note = null))
        if (ok) {
            file.renameTo(ctx.getDatabasePath(KEPT))
            prefs.legacyDone = true
            prefs.legacyNote = "نُقلت $total مكالمة من النسخة الأولى وتم التحقق منها"
            ArchiveEngine.log(ctx, "INFO", "LEGACY_OK", "total=$total added=$added dup=$dup")
        } else {
            // Keep the old file untouched; will retry next run.
            ArchiveEngine.log(ctx, "ERROR", "LEGACY_VERIFY", "missing=$missing of $total")
        }
    }
}
