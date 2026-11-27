package com.mycalllog.app.backup

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.util.JsonReader
import android.util.JsonToken
import android.util.JsonWriter
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.mycalllog.app.Prefs
import com.mycalllog.app.archive.ArchiveEngine
import com.mycalllog.app.data.AppDb
import com.mycalllog.app.data.BackupRecord
import com.mycalllog.app.data.CallEntity
import com.mycalllog.app.data.CallTag
import com.mycalllog.app.data.ImportRecord
import com.mycalllog.app.data.NameHistory
import com.mycalllog.app.data.Normalize
import com.mycalllog.app.data.NumberTag
import com.mycalllog.app.data.SavedFilter
import com.mycalllog.app.data.SimSeen
import com.mycalllog.app.data.TagEntity
import com.mycalllog.app.data.TimeSheetDraft
import com.mycalllog.app.ui.Notifier
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

data class RestoreResult(val calls: Int, val added: Int, val duplicates: Int, val suspect: Int, val kind: String, val created: Long)

/**
 * Portable, compressed, encrypted .mylog backups. Restore always merges (never replaces) with de-duplication.
 */
object BackupManager {

    const val FORMAT = "mylog-backup"
    private val PREF_KEYS = listOf("theme", "density", "fontScale", "swipeRight", "swipeLeft", "haptics", "reduceMotion",
        "grouped", "callSort", "groupSort", "dashCards", "dashPeriod", "widgetHide", "reportLang")

    // ---------- key setup ----------
    fun isConfigured(ctx: Context) = Prefs.get(ctx).backupSecret.isNotEmpty()

    /** Creates new key material. Returns the recovery key, to be shown once. */
    fun setup(ctx: Context, password: String): String {
        val rec = Crypto.newRecoveryKey()
        val km = Crypto.create(password, rec)
        save(ctx, km)
        return rec
    }

    fun changePassword(ctx: Context, oldSecret: String, newPassword: String) {
        val km = load(ctx)
        // verify old secret against current material
        val h = Crypto.Header(km.saltP, km.wrapP, km.saltR, km.wrapR, ByteArray(8))
        Crypto.openKey(h, oldSecret)
        val sp = Crypto.random(16)
        save(ctx, km.copy(saltP = sp, wrapP = Crypto.wrap(Crypto.kek(newPassword, sp), km.mk)))
    }

    private fun save(ctx: Context, km: Crypto.KeyMaterial) {
        val s = listOf(km.mk, km.saltP, km.wrapP, km.saltR, km.wrapR).joinToString(".") { Crypto.b64(it) }
        Prefs.get(ctx).backupSecret = Crypto.sealLocal(s.toByteArray())
    }

    private fun load(ctx: Context): Crypto.KeyMaterial {
        val s = String(Crypto.openLocal(Prefs.get(ctx).backupSecret)).split(".").map { Crypto.unb64(it) }
        return Crypto.KeyMaterial(s[0], s[1], s[2], s[3], s[4])
    }

    // ---------- write ----------
    fun fileName(kind: String, t: Long = System.currentTimeMillis()) =
        "MyLog-" + SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date(t)) + (if (kind == "INCR") "-inc" else "") + ".mylog"

    /** Writes a backup to [out]. kind FULL or INCR (calls newer than [sinceId]). Returns number of calls written. */
    fun write(ctx: Context, out: OutputStream, kind: String, sinceId: Long = 0): Int {
        val km = load(ctx)
        val db = AppDb.get(ctx)
        val bout = BufferedOutputStream(out, 64 * 1024)
        val prefix = Crypto.writeHeader(bout, km)
        val enc = Crypto.EncOut(bout, km.mk, prefix)
        val gz = GZIPOutputStream(enc, 64 * 1024)
        val w = JsonWriter(OutputStreamWriter(gz, Charsets.UTF_8))
        var n = 0
        w.beginObject()
        w.name("format").value(FORMAT); w.name("version").value(1); w.name("dbVersion").value(1)
        w.name("kind").value(kind); w.name("created").value(System.currentTimeMillis())
        w.name("device").value(ArchiveEngine.deviceLabel())
        w.name("calls").beginArray()
        var offset = 0
        while (true) {
            val page = db.calls().page(2000, offset)
            if (page.isEmpty()) break
            offset += page.size
            for (c in page) {
                if (c.id <= sinceId) continue
                w.beginObject()
                w.name("id").value(c.id); c.sourceId?.let { w.name("sid").value(it) }; w.name("dev").value(c.deviceId)
                w.name("raw").value(c.rawNumber); w.name("norm").value(c.normNumber); c.countryCode?.let { w.name("cc").value(it) }
                c.nameAtCall?.let { w.name("name").value(it) }; w.name("type").value(c.type); w.name("date").value(c.date)
                c.duration?.let { w.name("dur").value(it) }; c.phoneAccountId?.let { w.name("acc").value(it) }
                c.simSlot?.let { w.name("slot").value(it) }; c.simLabel?.let { w.name("sim").value(it) }
                c.operatorName?.let { w.name("op").value(it) }; c.tech?.let { w.name("tech").value(it) }
                c.presentation?.let { w.name("pres").value(it) }; w.name("src").value(c.importSource)
                if (c.suspect) w.name("sus").value(true)
                w.endObject(); n++
            }
        }
        w.endArray()
        val m = db.meta()
        w.name("names").beginArray(); m.allNames().forEach { w.beginObject().name("n").value(it.normNumber).name("name").value(it.name).name("f").value(it.firstSeen).name("l").value(it.lastSeen).endObject() }; w.endArray()
        w.name("tags").beginArray(); m.tags().forEach { w.beginObject().name("id").value(it.id).name("name").value(it.name).name("color").value(it.color.toLong()).endObject() }; w.endArray()
        // call tags refer to calls by fingerprint so they survive id changes
        val fpById = HashMap<Long, String>()
        val ct = m.allCallTags()
        ct.map { it.callId }.distinct().chunked(500).forEach { ids -> db.calls().byIds(ids).forEach { fpById[it.id] = it.fingerprint } }
        w.name("callTags").beginArray(); ct.forEach { t -> fpById[t.callId]?.let { w.beginObject().name("fp").value(it).name("tag").value(t.tagId).endObject() } }; w.endArray()
        w.name("numberTags").beginArray(); m.allNumberTags().forEach { w.beginObject().name("n").value(it.normNumber).name("tag").value(it.tagId).endObject() }; w.endArray()
        w.name("filters").beginArray(); m.filters().forEach { w.beginObject().name("name").value(it.name).name("json").value(it.json).name("t").value(it.createdAt).endObject() }; w.endArray()
        w.name("imports").beginArray(); m.imports().forEach { w.beginObject().name("t").value(it.time).name("src").value(it.source).name("file").value(it.fileName ?: "").name("found").value(it.found).name("added").value(it.added).name("dup").value(it.duplicates).name("sus").value(it.suspect).name("inv").value(it.invalid).name("status").value(it.status).endObject() }; w.endArray()
        val draftFp = HashMap<Long, String>()
        val drafts = m.drafts()
        drafts.flatMap { d -> d.selectedIds.split(",").mapNotNull { it.toLongOrNull() } }.distinct().chunked(500)
            .forEach { ids -> db.calls().byIds(ids).forEach { draftFp[it.id] = it.fingerprint } }
        w.name("drafts").beginArray(); drafts.forEach { d ->
            w.beginObject().name("n").value(d.normNumber).name("title").value(d.title).name("c").value(d.createdAt).name("u").value(d.updatedAt).name("settings").value(d.settingsJson)
            w.name("fps").beginArray(); d.selectedIds.split(",").mapNotNull { it.toLongOrNull() }.forEach { id -> draftFp[id]?.let { w.value(it) } }; w.endArray()
            w.endObject()
        }; w.endArray()
        w.name("sims").beginArray(); m.sims().forEach { w.beginObject().name("k").value(it.accountKey).name("slot").value(it.slot?.toLong() ?: -1).name("label").value(it.label).name("op").value(it.operatorName).name("f").value(it.firstSeen).name("l").value(it.lastSeen).endObject() }; w.endArray()
        w.name("devices").beginArray(); m.devices().forEach { w.beginObject().name("id").value(it.deviceId).name("label").value(it.label).name("f").value(it.firstSeen).endObject() }; w.endArray()
        val sp = Prefs.get(ctx).sp
        w.name("prefs").beginObject(); PREF_KEYS.forEach { k -> sp.all[k]?.let { v -> w.name(k).value(v.toString()) } }; w.endObject()
        w.name("count").value(n.toLong())
        w.endObject()
        w.flush(); w.close()
        return n
    }

    // ---------- read / verify / restore ----------
    /** Streams through a backup; with [apply]=false only verifies. */
    fun read(ctx: Context, input: InputStream, secret: String?, apply: Boolean, restorePrefs: Boolean = false,
             progress: (Int) -> Unit = {}): RestoreResult {
        val bin = BufferedInputStream(input, 64 * 1024)
        val h = Crypto.readHeader(bin)
        val mk = if (secret == null) load(ctx).mk else Crypto.openKey(h, secret)
        val dec = Crypto.DecIn(bin, mk, h.prefix)
        val r = JsonReader(InputStreamReader(GZIPInputStream(dec, 64 * 1024), Charsets.UTF_8))
        val db = AppDb.get(ctx); val dao = db.calls(); val m = db.meta()
        var calls = 0; var added = 0; var dup = 0; var sus = 0; var kind = "FULL"; var created = 0L; var declared = -1L
        val tagMap = HashMap<Long, Long>()
        val pendingCallTags = ArrayList<Pair<String, Long>>()
        r.beginObject()
        while (r.hasNext()) {
            when (r.nextName()) {
                "format" -> if (r.nextString() != FORMAT) throw BackupException("صيغة غير معروفة")
                "kind" -> kind = r.nextString()
                "created" -> created = r.nextLong()
                "count" -> declared = r.nextLong()
                "calls" -> {
                    r.beginArray()
                    if (apply) db.beginTransaction()
                    try {
                        while (r.hasNext()) {
                            val o = readObj(r); calls++
                            if (apply) {
                                val norm = o["norm"] as String; val date = o["date"] as Long; val type = (o["type"] as Long).toInt()
                                val dur = o["dur"] as Long?
                                val fp = Normalize.fingerprint(norm, date, type, dur)
                                if (dao.countFingerprint(fp) > 0) dup++ else {
                                    val suspect = (o["sus"] as Boolean? ?: false) || dao.countNear(norm, date - 2000, date + 2000) > 0
                                    val id = dao.insertIgnore(CallEntity(sourceId = o["sid"] as Long?, deviceId = o["dev"] as String,
                                        rawNumber = o["raw"] as String, normNumber = norm, countryCode = (o["cc"] as Long?)?.toInt(),
                                        nameAtCall = o["name"] as String?, type = type, date = date, duration = dur,
                                        phoneAccountId = o["acc"] as String?, simSlot = (o["slot"] as Long?)?.toInt(), simLabel = o["sim"] as String?,
                                        operatorName = o["op"] as String?, tech = o["tech"] as String?, presentation = (o["pres"] as Long?)?.toInt(),
                                        importSource = o["src"] as String? ?: "restore", fingerprint = fp, suspect = suspect))
                                    if (id > 0) { added++; if (suspect) sus++ } else dup++
                                }
                                if (calls % 1000 == 0) { db.setTransactionSuccessful(); db.endTransaction(); db.beginTransaction(); progress(calls) }
                            } else if (calls % 5000 == 0) progress(calls)
                        }
                        if (apply) db.setTransactionSuccessful()
                    } finally { if (apply) db.endTransaction() }
                    r.endArray()
                }
                "names" -> eachObj(r) { o -> if (apply) {
                    val n = o["n"] as String; val name = o["name"] as String; val ex = m.getName(n, name)
                    m.upsertName(NameHistory(n, name, Normalize.text(name), minOf(ex?.firstSeen ?: o["f"] as Long, o["f"] as Long), maxOf(ex?.lastSeen ?: o["l"] as Long, o["l"] as Long)))
                } }
                "tags" -> eachObj(r) { o -> if (apply) {
                    val name = o["name"] as String
                    val existing = m.tags().firstOrNull { it.name == name }
                    val id = existing?.id ?: m.insertTag(TagEntity(name = name, color = (o["color"] as Long).toInt()))
                    tagMap[o["id"] as Long] = id
                } }
                "callTags" -> eachObj(r) { o -> if (apply) pendingCallTags += (o["fp"] as String) to (o["tag"] as Long) }
                "numberTags" -> eachObj(r) { o -> if (apply) tagMap[o["tag"] as Long]?.let { m.addNumberTag(NumberTag(o["n"] as String, it)) } }
                "filters" -> eachObj(r) { o -> if (apply && m.filters().none { it.name == o["name"] }) m.insertFilter(SavedFilter(name = o["name"] as String, json = o["json"] as String, createdAt = o["t"] as Long)) }
                "imports" -> eachObj(r) { o -> if (apply && m.imports().none { it.time == o["t"] && it.source == o["src"] }) m.insertImport(ImportRecord(time = o["t"] as Long, source = o["src"] as String,
                    fileName = (o["file"] as String?)?.ifEmpty { null }, found = (o["found"] as Long).toInt(), added = (o["added"] as Long).toInt(),
                    duplicates = (o["dup"] as Long).toInt(), suspect = (o["sus"] as Long).toInt(), invalid = (o["inv"] as Long).toInt(), status = o["status"] as String, note = "restored")) }
                "drafts" -> {
                    r.beginArray()
                    while (r.hasNext()) {
                        var n = ""; var title = ""; var c = 0L; var u = 0L; var settings = "{}"; val fps = ArrayList<String>()
                        r.beginObject()
                        while (r.hasNext()) when (r.nextName()) {
                            "n" -> n = r.nextString(); "title" -> title = r.nextString(); "c" -> c = r.nextLong(); "u" -> u = r.nextLong()
                            "settings" -> settings = r.nextString()
                            "fps" -> { r.beginArray(); while (r.hasNext()) fps += r.nextString(); r.endArray() }
                            else -> r.skipValue()
                        }
                        r.endObject()
                        if (apply && m.drafts().none { it.createdAt == c && it.normNumber == n }) {
                            val ids = fps.mapNotNull { fp -> idByFp(ctx, fp) }
                            m.upsertDraft(TimeSheetDraft(normNumber = n, title = title, createdAt = c, updatedAt = u, selectedIds = ids.joinToString(","), settingsJson = settings))
                        }
                    }
                    r.endArray()
                }
                "sims" -> eachObj(r) { o -> if (apply) {
                    val k = o["k"] as String; val l = o["label"] as String; val op = o["op"] as String
                    val ex = m.sim(k, l, op); val f = o["f"] as Long; val la = o["l"] as Long
                    m.upsertSim(SimSeen(k, (o["slot"] as Long).toInt().takeIf { it >= 0 }, l, op, null, minOf(ex?.firstSeen ?: f, f), maxOf(ex?.lastSeen ?: la, la)))
                } }
                "devices" -> eachObj(r) { o -> if (apply && m.devices().none { it.deviceId == o["id"] }) m.upsertDevice(com.mycalllog.app.data.DeviceInfo(o["id"] as String, o["label"] as String, o["f"] as Long)) }
                "prefs" -> {
                    val o = readObj(r)
                    if (apply && restorePrefs) { val e = Prefs.get(ctx).sp.edit(); o.forEach { (k, v) -> if (k in PREF_KEYS && v is String) e.putString(k, v) }; e.apply() }
                }
                else -> r.skipValue()
            }
        }
        r.endObject()
        // make sure we consumed through the final authenticated chunk
        val sink = ByteArray(4096); while (dec.read(sink) >= 0) { }
        if (!dec.complete()) throw BackupException("الملف ناقص")
        if (declared >= 0 && declared != calls.toLong()) throw BackupException("عدد السجلات لا يطابق المحتوى")
        if (apply) for ((fp, t) in pendingCallTags) { val id = idByFp(ctx, fp); val tid = tagMap[t]; if (id != null && tid != null) m.addCallTag(CallTag(id, tid)) }
        return RestoreResult(calls, added, dup, sus, kind, created)
    }

    private fun idByFp(ctx: Context, fp: String): Long? =
        AppDb.get(ctx).calls().longValue(androidx.sqlite.db.SimpleSQLiteQuery("SELECT id FROM calls WHERE fingerprint = ?", arrayOf(fp)))

    private fun readObj(r: JsonReader): Map<String, Any?> {
        val m = HashMap<String, Any?>()
        r.beginObject()
        while (r.hasNext()) {
            val k = r.nextName()
            m[k] = when (r.peek()) {
                JsonToken.STRING -> r.nextString()
                JsonToken.NUMBER -> r.nextString().let { s -> s.toLongOrNull() ?: s.toDouble().toLong() }
                JsonToken.BOOLEAN -> r.nextBoolean()
                JsonToken.NULL -> { r.nextNull(); null }
                else -> { r.skipValue(); null }
            }
        }
        r.endObject()
        return m
    }

    private fun eachObj(r: JsonReader, f: (Map<String, Any?>) -> Unit) { r.beginArray(); while (r.hasNext()) f(readObj(r)); r.endArray() }

    // ---------- scheduled backup into a folder ----------
    data class Outcome(val ok: Boolean, val message: String)

    fun runToFolder(ctx: Context, forceFull: Boolean = false): Outcome {
        val p = Prefs.get(ctx)
        if (!isConfigured(ctx)) return Outcome(false, "لم يتم إعداد كلمة مرور النسخ")
        if (p.backupTree.isEmpty()) return Outcome(false, "لم يتم اختيار مجلد")
        val tree = Uri.parse(p.backupTree)
        val cr = ctx.contentResolver
        val now = System.currentTimeMillis()
        // Independent full backup weekly; incremental otherwise.
        val full = forceFull || now - p.backupFull > 7L * 24 * 3600_000 || lastMaxId(ctx) == 0L
        val kind = if (full) "FULL" else "INCR"
        val since = if (full) 0 else lastMaxId(ctx)
        val name = fileName(kind, now)
        return try {
            val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
            val tmp = DocumentsContract.createDocument(cr, parent, "application/octet-stream", "$name.tmp")
                ?: throw BackupException("تعذر إنشاء الملف في المجلد")
            val n = cr.openOutputStream(tmp, "w")!!.use { write(ctx, it, kind, since) }
            // verify by reading back
            val v = cr.openInputStream(tmp)!!.use { read(ctx, it, null, apply = false) }
            if (v.calls != n) throw BackupException("فشل التحقق بعد الكتابة")
            val final = runCatching { DocumentsContract.renameDocument(cr, tmp, name) }.getOrNull() ?: tmp
            val size = runCatching { cr.openFileDescriptor(final, "r")?.use { it.statSize } ?: 0L }.getOrDefault(0L)
            AppDb.get(ctx).meta().insertBackup(BackupRecord(time = now, fileName = name, calls = n, bytes = size, verified = true, status = "OK", kind = kind))
            p.backupLast = now; p.backupLastStatus = "OK"
            if (full) p.backupFull = now
            p.sp.edit().putLong("bk.maxId", currentMaxId(ctx)).apply()
            prune(ctx, tree)
            Outcome(true, "تم إنشاء نسخة ($n مكالمة) والتحقق منها")
        } catch (e: Exception) {
            p.backupLastStatus = "FAIL"
            AppDb.get(ctx).meta().insertBackup(BackupRecord(time = now, fileName = name, calls = 0, bytes = 0, verified = false, status = "FAIL: ${e.javaClass.simpleName}", kind = kind))
            ArchiveEngine.log(ctx, "ERROR", "BACKUP_FAIL", e.javaClass.simpleName)
            Outcome(false, e.message ?: "فشل النسخ")
        }
    }

    private fun lastMaxId(ctx: Context) = Prefs.get(ctx).sp.getLong("bk.maxId", 0)
    private fun currentMaxId(ctx: Context) =
        AppDb.get(ctx).calls().longValue(androidx.sqlite.db.SimpleSQLiteQuery("SELECT COALESCE(MAX(id),0) FROM calls")) ?: 0

    /** Keeps the newest N full backups (and increments newer than the oldest kept full). Deletes only verified-superseded files. */
    private fun prune(ctx: Context, tree: Uri) {
        val keep = Prefs.get(ctx).backupKeep.toInt()
        if (keep <= 0) return
        val cr = ctx.contentResolver
        val kids = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val files = ArrayList<Pair<String, String>>()
        cr.query(kids, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c ->
            while (c.moveToNext()) { val n = c.getString(1) ?: continue; if (n.startsWith("MyLog-") && n.endsWith(".mylog")) files += c.getString(0) to n }
        }
        val fulls = files.filter { !it.second.contains("-inc") }.sortedByDescending { it.second }
        if (fulls.size <= keep) return
        val oldestKept = fulls[keep - 1].second
        for ((id, n) in files) {
            if (n < oldestKept) runCatching { DocumentsContract.deleteDocument(cr, DocumentsContract.buildDocumentUriUsingTree(tree, id)) }
        }
    }
}

object BackupScheduler {
    private const val NAME = "backup_periodic"
    fun reschedule(ctx: Context) {
        val p = Prefs.get(ctx)
        val wm = WorkManager.getInstance(ctx)
        if (p.backupTree.isEmpty() || !BackupManager.isConfigured(ctx) || p.backupFreq == "OFF") { wm.cancelUniqueWork(NAME); return }
        val days = when (p.backupFreq) { "WEEKLY" -> 7L; "MONTHLY" -> 30L; else -> 1L }
        val cons = Constraints.Builder()
            .setRequiredNetworkType(if (p.backupWifi) NetworkType.UNMETERED else NetworkType.NOT_REQUIRED)
            .setRequiresCharging(p.backupCharging).setRequiresStorageNotLow(true).build()
        wm.enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.UPDATE,
            PeriodicWorkRequestBuilder<BackupWorker>(days, TimeUnit.DAYS).setConstraints(cons).build())
    }
}

class BackupWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val r = BackupManager.runToFolder(applicationContext)
        if (!r.ok) {
            Notifier.problem(applicationContext, "تعذر إنشاء النسخة الاحتياطية", r.message, "mylog://backup")
            return if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
        return Result.success()
    }
}
