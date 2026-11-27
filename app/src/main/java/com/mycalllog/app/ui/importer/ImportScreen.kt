package com.mycalllog.app.ui.importer

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.mycalllog.app.archive.ArchiveEngine
import com.mycalllog.app.backup.BackupManager
import com.mycalllog.app.data.AppDb
import com.mycalllog.app.data.CallEntity
import com.mycalllog.app.data.ImportRecord
import com.mycalllog.app.data.Normalize
import com.mycalllog.app.ui.AppState
import com.mycalllog.app.ui.BtnKind
import com.mycalllog.app.ui.Card
import com.mycalllog.app.ui.Fmt
import com.mycalllog.app.ui.MyLogButton
import com.mycalllog.app.ui.SectionTitle
import com.mycalllog.app.ui.SubScreen
import com.mycalllog.app.ui.theme.LocalMyLog
import com.mycalllog.app.ui.theme.TypeScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.zip.ZipInputStream

private class Table(val headers: List<String>, val rows: List<List<String>>)

private enum class F(val ar: String) { NUMBER("الرقم"), DATE("التاريخ/الوقت"), TIME("الوقت (عمود منفصل)"), TYPE("النوع"), DURATION("المدة"), NAME("الاسم") }

private class Parsed(val number: String, val date: Long, val type: Int, val duration: Long?, val name: String?)

@Composable
fun ImportScreen(onBack: () -> Unit, onHistory: () -> Unit) {
    val c = LocalMyLog.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var uri by remember { mutableStateOf<Uri?>(null) }
    var fileName by remember { mutableStateOf("") }
    var table by remember { mutableStateOf<Table?>(null) }
    var kind by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var map by remember { mutableStateOf<Map<F, Int>>(emptyMap()) }
    var durUnit by remember { mutableStateOf(0) } // 0 sec, 1 min, 2 hh:mm:ss
    var progress by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    var summary by remember { mutableStateOf<String?>(null) }
    var askPass by remember { mutableStateOf(false) }
    var pass by remember { mutableStateOf("") }

    fun load(u: Uri) {
        uri = u; table = null; error = null; summary = null; map = emptyMap()
        fileName = runCatching {
            ctx.contentResolver.query(u, null, null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(c.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME)) else null }
        }.getOrNull() ?: "file"
        val lower = fileName.lowercase()
        if (lower.endsWith(".mylog")) { kind = "mylog"; askPass = true; return }
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val bytes = ctx.contentResolver.openInputStream(u)!!.use { it.readBytes() }
                    when {
                        lower.endsWith(".xlsx") -> { kind = "XLSX"; Reader.xlsx(bytes) }
                        lower.endsWith(".json") -> { kind = "JSON"; Reader.json(bytes) }
                        lower.endsWith(".xml") -> { kind = "XML"; Reader.xml(bytes) }
                        else -> { kind = "CSV"; Reader.csv(bytes) }
                    }
                }
            }.onSuccess { t -> table = t; map = Reader.guess(t.headers) }
                .onFailure { error = "تعذر قراءة الملف: ${it.message ?: "صيغة غير مدعومة"}" }
        }
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> if (u != null) load(u) }
    LaunchedEffect(Unit) { AppState.pendingImport.value?.let { AppState.pendingImport.value = null; load(it) } }

    val t = table
    val preview = remember(t, map, durUnit) {
        if (t == null) emptyList() else t.rows.take(5).map { Reader.parse(it, map, durUnit) }
    }

    SubScreen("استيراد مكالمات", onBack, actions = { MyLogButton("السجل", kind = BtnKind.TERTIARY, onClick = onHistory) }) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("الاستيراد بيضيف بس، وما بيعدّل ولا بيحذف أي مكالمة موجودة. المكرر بيتخطى، والمشكوك فيه بيتحفظ ومعلّم للمراجعة.", style = TypeScale.body, color = c.secondary)
            Text("الصيغ: CSV · XLSX · JSON · XML (SMS Backup & Restore) · نسخة .mylog", style = TypeScale.label, color = c.secondary)
            MyLogButton("اختيار ملف", modifier = Modifier.fillMaxWidth()) { pick.launch(arrayOf("*/*")) }
            error?.let { Text(it, style = TypeScale.body, color = c.error) }

            if (t != null) {
                Card(Modifier.fillMaxWidth()) {
                    Text("$fileName · $kind · ${t.rows.size} صف", style = TypeScale.label, color = c.text)
                    Spacer(Modifier.height(8.dp))
                    SectionTitle("ربط الأعمدة")
                    F.values().forEach { f ->
                        var open by remember { mutableStateOf(false) }
                        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            Text(f.ar, style = TypeScale.body, color = c.text, modifier = Modifier.weight(1f))
                            Column {
                                MyLogButton(map[f]?.let { t.headers.getOrNull(it) } ?: "— غير مستخدم —", kind = BtnKind.SECONDARY) { open = true }
                                DropdownMenu(open, { open = false }) {
                                    DropdownMenuItem(text = { Text("— غير مستخدم —") }, onClick = { map = map - f; open = false })
                                    t.headers.forEachIndexed { i, h -> DropdownMenuItem(text = { Text(h) }, onClick = { map = map + (f to i); open = false }) }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("وحدة المدة", style = TypeScale.label, color = c.secondary)
                    com.mycalllog.app.ui.Segmented(listOf("ثواني", "دقائق", "HH:MM:SS"), durUnit) { durUnit = it }
                }
                Card(Modifier.fillMaxWidth()) {
                    SectionTitle("معاينة (راجع التاريخ والمدة قبل الاستيراد)")
                    Text("التواقيت بتُفسَّر حسب توقيت جهازك: ${java.util.TimeZone.getDefault().id}", style = TypeScale.label, color = c.secondary)
                    preview.forEachIndexed { i, p ->
                        Text(
                            if (p == null) "صف ${i + 1}: غير صالح (يُعزل)" else "${p.number} · ${Fmt.dateTime(p.date)} · نوع ${p.type} · ${p.duration?.let { Fmt.clock(it) } ?: "—"}",
                            style = TypeScale.body, color = if (p == null) c.error else c.text, modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
                val ready = map.containsKey(F.NUMBER) && (map.containsKey(F.DATE))
                if (!ready) Text("اربط عمودي الرقم والتاريخ على الأقل.", style = TypeScale.label, color = c.warning)
                MyLogButton("بدء الاستيراد", enabled = ready && job?.isActive != true, modifier = Modifier.fillMaxWidth()) {
                    summary = null
                    job = scope.launch(Dispatchers.IO) {
                        val res = runImport(ctx, t, map, durUnit, "import:" + kind.lowercase(), fileName) { a, b -> progress = a to b }
                        progress = null
                        summary = res
                    }
                }
            }
            progress?.let { (a, b) ->
                Text("$a / $b", style = TypeScale.body, color = c.text)
                MyLogButton("إيقاف", kind = BtnKind.SECONDARY) { job?.cancel() }
            }
            summary?.let { Card(Modifier.fillMaxWidth()) { Text(it, style = TypeScale.body, color = c.text) } }
        }
    }

    if (askPass) AlertDialog(
        onDismissRequest = { askPass = false },
        title = { Text("كلمة سر النسخة أو مفتاح الاسترجاع") },
        text = { OutlinedTextField(pass, { pass = it }, visualTransformation = PasswordVisualTransformation(), singleLine = true) },
        confirmButton = {
            TextButton(onClick = {
                askPass = false
                val u = uri; val p = pass; pass = ""
                if (u != null) scope.launch(Dispatchers.IO) {
                    summary = runCatching {
                        val r = ctx.contentResolver.openInputStream(u)!!.use { BackupManager.read(ctx, it, p, apply = true) }
                        val rec = ImportRecord(time = System.currentTimeMillis(), source = "mylog", fileName = fileName, found = r.calls, added = r.added,
                            duplicates = r.duplicates, suspect = r.suspect, invalid = 0, status = "done", note = null)
                        AppDb.get(ctx).meta().insertImport(rec)
                        "تم: ${r.calls} مكالمة بالنسخة، أضيف ${r.added}، مكرر ${r.duplicates}، مشكوك فيه ${r.suspect}"
                    }.getOrElse { "فشل الاسترجاع: ${it.message ?: "كلمة السر غير صحيحة أو الملف تالف"}" }
                }
            }) { Text("متابعة") }
        },
        dismissButton = { TextButton(onClick = { askPass = false }) { Text("إلغاء") } },
    )
}

private suspend fun runImport(ctx: android.content.Context, t: Table, map: Map<F, Int>, durUnit: Int, source: String, fileName: String,
                              progress: (Int, Int) -> Unit): String {
    val db = AppDb.get(ctx); val dao = db.calls(); val meta = db.meta()
    val region = ArchiveEngine.region(ctx)
    var added = 0; var dup = 0; var sus = 0; var invalid = 0; var done = 0
    val total = t.rows.size
    val recId = meta.insertImport(ImportRecord(time = System.currentTimeMillis(), source = source, fileName = fileName, found = total,
        added = 0, duplicates = 0, suspect = 0, invalid = 0, status = "running", note = null))
    var cancelled = false
    db.beginTransaction()
    try {
        for (row in t.rows) {
            if (!kotlin.coroutines.coroutineContext.isActive) { cancelled = true; break }
            val p = Reader.parse(row, map, durUnit)
            if (p == null) { invalid++ } else {
                val n = Normalize.number(p.number, region)
                val fp = Normalize.fingerprint(n.norm, p.date, p.type, p.duration)
                if (dao.countFingerprint(fp) > 0) dup++ else {
                    val suspect = dao.countNear(n.norm, p.date - 2000, p.date + 2000) > 0
                    val id = dao.insertIgnore(CallEntity(
                        sourceId = null, deviceId = "import", rawNumber = p.number, normNumber = n.norm, countryCode = n.countryCode,
                        nameAtCall = p.name, type = p.type, date = p.date, duration = p.duration, phoneAccountId = null, simSlot = null,
                        simLabel = null, operatorName = null, tech = null, presentation = null, importSource = source, fingerprint = fp, suspect = suspect))
                    if (id > 0) { added++; if (suspect) sus++ } else dup++
                    if (p.name != null) ArchiveEngine.recordName(meta, n.norm, p.name, p.date)
                }
            }
            done++
            if (done % 200 == 0) { db.setTransactionSuccessful(); db.endTransaction(); db.beginTransaction(); progress(done, total) }
        }
        db.setTransactionSuccessful()
    } finally { db.endTransaction() }
    val status = if (cancelled) "stopped" else "done"
    meta.upsertImport(ImportRecord(id = recId, time = System.currentTimeMillis(), source = source, fileName = fileName, found = total,
        added = added, duplicates = dup, suspect = sus, invalid = invalid, status = status,
        note = if (cancelled) "أُوقف يدوياً بعد $done صف. أعد الاستيراد لإكمال الباقي: المكرر يتخطى تلقائياً." else null))
    return (if (cancelled) "أُوقف بعد $done من $total. " else "اكتمل. ") +
        "أضيف $added · مكرر $dup · مشكوك فيه $sus (محفوظ ومعلّم) · غير صالح $invalid (معزول وغير مستورد)."
}

private object Reader {
    fun csv(bytes: ByteArray): Table {
        var s = String(bytes, Charsets.UTF_8).removePrefix("﻿")
        val first = s.lineSequence().firstOrNull() ?: ""
        val d = listOf(',', ';', '\t').maxByOrNull { ch -> first.count { it == ch } } ?: ','
        val rows = ArrayList<List<String>>()
        var cur = ArrayList<String>(); val sb = StringBuilder(); var q = false; var i = 0
        while (i < s.length) {
            val ch = s[i]
            when {
                q && ch == '"' && i + 1 < s.length && s[i + 1] == '"' -> { sb.append('"'); i++ }
                ch == '"' -> q = !q
                !q && ch == d -> { cur.add(sb.toString()); sb.setLength(0) }
                !q && (ch == '\n' || ch == '\r') -> {
                    if (ch == '\r' && i + 1 < s.length && s[i + 1] == '\n') i++
                    cur.add(sb.toString()); sb.setLength(0)
                    if (cur.any { it.isNotBlank() }) rows.add(cur); cur = ArrayList()
                }
                else -> sb.append(ch)
            }
            i++
        }
        if (sb.isNotEmpty() || cur.isNotEmpty()) { cur.add(sb.toString()); if (cur.any { it.isNotBlank() }) rows.add(cur) }
        if (rows.isEmpty()) throw IllegalArgumentException("الملف فارغ")
        return Table(rows[0].map { it.trim() }, rows.drop(1))
    }

    fun json(bytes: ByteArray): Table {
        val txt = String(bytes, Charsets.UTF_8).trim()
        val arr: JSONArray = if (txt.startsWith("[")) JSONArray(txt) else {
            val o = JSONObject(txt)
            o.optJSONArray("calls") ?: o.optJSONArray("data") ?: throw IllegalArgumentException("ما لقيت مصفوفة مكالمات")
        }
        val heads = LinkedHashSet<String>()
        for (i in 0 until arr.length()) arr.optJSONObject(i)?.keys()?.forEach { heads.add(it) }
        val h = heads.toList()
        val rows = (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }.map { o -> h.map { k -> if (o.isNull(k)) "" else o.get(k).toString() } }
        return Table(h, rows)
    }

    fun xml(bytes: ByteArray): Table {
        val p = android.util.Xml.newPullParser()
        p.setInput(ByteArrayInputStream(bytes), "UTF-8")
        val heads = listOf("number", "date", "type", "duration", "contact_name")
        val rows = ArrayList<List<String>>()
        var ev = p.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            if (ev == XmlPullParser.START_TAG && p.name == "call") rows.add(heads.map { p.getAttributeValue(null, it) ?: "" })
            ev = p.next()
        }
        if (rows.isEmpty()) throw IllegalArgumentException("ما لقيت مكالمات بالملف")
        return Table(heads, rows)
    }

    fun xlsx(bytes: ByteArray): Table {
        val shared = ArrayList<String>(); var sheet: ByteArray? = null; var sheetName = ""
        ZipInputStream(ByteArrayInputStream(bytes)).use { z ->
            var e = z.nextEntry
            while (e != null) {
                if (e.name == "xl/sharedStrings.xml") {
                    val p = android.util.Xml.newPullParser(); p.setInput(ByteArrayInputStream(z.readBytes()), "UTF-8")
                    var inT = false; val sb = StringBuilder(); var ev = p.eventType
                    while (ev != XmlPullParser.END_DOCUMENT) {
                        if (ev == XmlPullParser.START_TAG && p.name == "si") sb.setLength(0)
                        if (ev == XmlPullParser.START_TAG && p.name == "t") inT = true
                        if (ev == XmlPullParser.TEXT && inT) sb.append(p.text)
                        if (ev == XmlPullParser.END_TAG && p.name == "t") inT = false
                        if (ev == XmlPullParser.END_TAG && p.name == "si") shared.add(sb.toString())
                        ev = p.next()
                    }
                } else if (e.name.startsWith("xl/worksheets/sheet") && e.name.endsWith(".xml") && (sheet == null || e.name < sheetName)) {
                    sheet = z.readBytes(); sheetName = e.name
                }
                e = z.nextEntry
            }
        }
        val sh = sheet ?: throw IllegalArgumentException("ما لقيت ورقة بيانات")
        val p = android.util.Xml.newPullParser(); p.setInput(ByteArrayInputStream(sh), "UTF-8")
        val rows = ArrayList<List<String>>(); var cur = ArrayList<String>()
        var type = ""; var col = 0; var inV = false; var inT = false; val sb = StringBuilder(); var ev = p.eventType
        fun colIdx(ref: String): Int { var n = 0; for (ch in ref) { if (ch in 'A'..'Z') n = n * 26 + (ch - 'A' + 1) else break }; return n - 1 }
        while (ev != XmlPullParser.END_DOCUMENT) {
            when (ev) {
                XmlPullParser.START_TAG -> when (p.name) {
                    "row" -> cur = ArrayList()
                    "c" -> { type = p.getAttributeValue(null, "t") ?: ""; col = colIdx(p.getAttributeValue(null, "r") ?: ""); sb.setLength(0) }
                    "v" -> inV = true
                    "t" -> inT = true
                }
                XmlPullParser.TEXT -> if (inV || inT) sb.append(p.text)
                XmlPullParser.END_TAG -> when (p.name) {
                    "v" -> inV = false
                    "t" -> inT = false
                    "c" -> {
                        val raw = sb.toString()
                        val v = if (type == "s") shared.getOrNull(raw.toIntOrNull() ?: -1) ?: "" else raw
                        while (cur.size < col) cur.add("")
                        cur.add(v)
                    }
                    "row" -> rows.add(cur)
                }
            }
            ev = p.next()
        }
        if (rows.isEmpty()) throw IllegalArgumentException("الورقة فارغة")
        return Table(rows[0].map { it.trim() }, rows.drop(1).filter { r -> r.any { it.isNotBlank() } })
    }

    private val keys = mapOf(
        F.NUMBER to listOf("number", "phone", "رقم", "الرقم", "tel", "address"),
        F.DATE to listOf("date", "datetime", "time", "تاريخ", "التاريخ", "timestamp"),
        F.TYPE to listOf("type", "نوع", "النوع", "direction"),
        F.DURATION to listOf("duration", "مدة", "المدة", "seconds"),
        F.NAME to listOf("name", "contact", "الاسم", "اسم"),
    )

    fun guess(h: List<String>): Map<F, Int> {
        val out = HashMap<F, Int>()
        for ((f, ks) in keys) {
            val i = h.indexOfFirst { x -> ks.any { x.lowercase().contains(it) } }
            if (i >= 0 && out.values.none { it == i }) out[f] = i
        }
        return out
    }

    private val pats = listOf("yyyy-MM-dd HH:mm:ss", "yyyy/MM/dd HH:mm:ss", "yyyy-MM-dd'T'HH:mm:ss", "yyyy-MM-dd HH:mm", "yyyy/MM/dd HH:mm",
        "dd/MM/yyyy HH:mm:ss", "dd-MM-yyyy HH:mm:ss", "dd/MM/yyyy HH:mm", "dd-MM-yyyy HH:mm", "yyyy-MM-dd", "yyyy/MM/dd", "dd/MM/yyyy")

    private fun date(raw: String, time: String?): Long? {
        val s0 = Normalize.asciiDigits(raw).trim()
        if (s0.isEmpty()) return null
        s0.toDoubleOrNull()?.let { v ->
            return when {
                v > 1e11 -> v.toLong()
                v > 1e8 -> (v * 1000).toLong()
                v in 20000.0..80000.0 -> { // Excel serial date, local time
                    val ms = ((v - 25569.0) * 86400000.0).toLong()
                    ms - java.util.TimeZone.getDefault().getOffset(ms)
                }
                else -> null
            }
        }
        var s = s0.replace(Regex("\\s+(ص|م|AM|PM|am|pm)$"), "")
        val pm = Regex("(م|PM|pm)$").containsMatchIn(s0)
        if (time != null && time.isNotBlank()) s += " " + Normalize.asciiDigits(time).trim()
        for (p in pats) {
            val f = SimpleDateFormat(p, Locale.US).apply { isLenient = false }
            val d = runCatching { f.parse(s) }.getOrNull() ?: continue
            var t = d.time
            if (pm && Calendar.getInstance().apply { timeInMillis = t }.get(Calendar.HOUR_OF_DAY) < 12) t += 12 * 3600_000L
            return t
        }
        return null
    }

    private fun type(raw: String): Int? {
        val s = Normalize.asciiDigits(raw).trim().lowercase()
        s.toIntOrNull()?.let { return if (it in 1..8) it else null }
        return when {
            s.isEmpty() -> null
            "miss" in s || "فائت" in s -> 3
            "reject" in s || "رفض" in s || "مرفوض" in s -> 5
            "block" in s || "حظر" in s || "محظور" in s -> 6
            "out" in s || "صادر" in s -> 2
            "in" in s || "وارد" in s -> 1
            else -> null
        }
    }

    private fun duration(raw: String, unit: Int): Long? {
        val s = Normalize.asciiDigits(raw).trim()
        if (s.isEmpty()) return null
        if (s.contains(":")) {
            val parts = s.split(":").map { it.toLongOrNull() ?: return null }
            return when (parts.size) { 3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]; 2 -> parts[0] * 60 + parts[1]; else -> null }
        }
        val v = s.toDoubleOrNull() ?: return null
        if (v < 0) return null
        return when (unit) { 1 -> Math.round(v * 60); 2 -> null; else -> Math.round(v) }
    }

    /** null = invalid row (isolated, never imported). */
    fun parse(row: List<String>, map: Map<F, Int>, unit: Int): com.mycalllog.app.ui.importer.Parsed? {
        fun g(f: F) = map[f]?.let { row.getOrNull(it) } ?: ""
        val num = g(F.NUMBER).trim()
        val d = date(g(F.DATE), if (map.containsKey(F.TIME)) g(F.TIME) else null) ?: return null
        if (num.isEmpty() || d <= 0) return null
        val t = if (map.containsKey(F.TYPE)) (type(g(F.TYPE)) ?: return null) else 1
        val dur = if (map.containsKey(F.DURATION)) duration(g(F.DURATION), unit) else null
        if (map.containsKey(F.DURATION) && g(F.DURATION).isNotBlank() && dur == null) return null
        return Parsed(num, d, t, dur, g(F.NAME).trim().takeIf { it.isNotEmpty() })
    }
}
