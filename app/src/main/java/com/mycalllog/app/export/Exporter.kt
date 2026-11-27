package com.mycalllog.app.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.util.JsonWriter
import androidx.core.content.res.ResourcesCompat
import androidx.sqlite.db.SimpleSQLiteQuery
import com.mycalllog.app.R
import com.mycalllog.app.archive.ArchiveEngine
import com.mycalllog.app.data.AppDb
import com.mycalllog.app.data.CallRow
import com.mycalllog.app.data.CallSort
import com.mycalllog.app.data.Filter
import com.mycalllog.app.data.GroupRow
import com.mycalllog.app.data.GroupSort
import com.mycalllog.app.data.Gran
import com.mycalllog.app.data.Period
import com.mycalllog.app.data.PeriodKind
import com.mycalllog.app.data.Sql
import com.mycalllog.app.data.StatsRepo
import com.mycalllog.app.data.Summary
import com.mycalllog.app.data.TopBy
import com.mycalllog.app.data.TypeGroup
import com.mycalllog.app.ui.Fmt
import com.mycalllog.app.ui.Names
import java.io.BufferedWriter
import java.io.File
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

enum class Field(val ar: String, val en: String) {
    NAME("الاسم", "Name"), NUMBER("الرقم", "Number"), TYPE("النوع", "Type"), DATE("التاريخ", "Date"), TIME("الوقت", "Time"),
    DURATION("المدة", "Duration"), SIM("الخط", "SIM"), OPERATOR("المشغل", "Operator"), DEVICE("الجهاز", "Device"),
    TAGS("التصنيف", "Tags"), TECH("التقنية", "Technology"), COUNTRY("مفتاح الدولة", "Country code")
}

enum class Format(val ext: String, val mime: String) {
    PDF("pdf", "application/pdf"), XLSX("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
    CSV("csv", "text/csv"), JSON("json", "application/json")
}

enum class Kind { FULL, GROUPED, STATS, COMPARE, TIMESHEET }

enum class LogoOpt { MYLOG, USER, NONE }

data class ExportConfig(
    val kind: Kind = Kind.FULL,
    val format: Format = Format.PDF,
    val filter: Filter = Filter(),
    val fields: Set<Field> = setOf(Field.NAME, Field.NUMBER, Field.TYPE, Field.DATE, Field.TIME, Field.DURATION, Field.SIM),
    val lang: String = "ar",
    val hideNames: Boolean = false,
    val hideNumbers: Boolean = false,
    val summary: Boolean = true,
    val charts: Boolean = true,
    val title: String? = null,
    val logo: LogoOpt = LogoOpt.MYLOG,
    val userLogo: Uri? = null,
    val sort: CallSort = CallSort.NEWEST,
    /** TimeSheet only: the subject name/number line. */
    val subject: String? = null,
)

class ExportLimitException(msg: String) : Exception(msg)

/**
 * Builds reports from the archive. Never modifies the source data. Runs off the main thread.
 */
class Exporter(private val ctx: Context, private val cfg: ExportConfig, private val progress: (Int, Int) -> Unit = { _, _ -> }) {
    private val db = AppDb.get(ctx)
    private val ar = cfg.lang == "ar"
    private val contacts = ArchiveEngine.hasContacts(ctx)
    private val tagNames by lazy { db.meta().tags().associate { it.id to it.name } }
    private val deviceNames by lazy { db.meta().devices().associate { it.deviceId to it.label } }

    private fun t(a: String, e: String) = if (ar) a else e
    fun label(f: Field) = if (ar) f.ar else f.en
    private fun typeLabel(type: Int) = TypeGroup.of(type).let { if (ar) it.ar else it.en }

    private fun name(r: CallRow) = if (cfg.hideNames) "•••" else Names.row(r, contacts) ?: ""
    private fun number(raw: String, norm: String): String {
        if (cfg.hideNumbers) return "•••"
        return if (norm == "unknown") t("رقم مخفي", "Private") else raw.ifBlank { norm }
    }
    private fun dur(r: CallRow): String = Fmt.callDuration(r.type, r.duration).let { if (!ar && it == Fmt.NA) "N/A" else it }

    fun cell(r: CallRow, f: Field): String = when (f) {
        Field.NAME -> name(r)
        Field.NUMBER -> number(r.rawNumber, r.normNumber)
        Field.TYPE -> typeLabel(r.type)
        Field.DATE -> Fmt.date(r.date)
        Field.TIME -> Fmt.time(r.date).let { if (ar) it else it.replace("ص", "AM").replace("م", "PM") }
        Field.DURATION -> dur(r)
        Field.SIM -> r.simLabel ?: r.simSlot?.let { "SIM $it" } ?: ""
        Field.OPERATOR -> r.operatorName ?: ""
        Field.DEVICE -> deviceNames[r.deviceId] ?: r.deviceId
        Field.TAGS -> r.tagIds?.split(",")?.mapNotNull { it.toLongOrNull()?.let { id -> tagNames[id] } }?.joinToString("، ") ?: ""
        Field.TECH -> r.tech ?: ""
        Field.COUNTRY -> r.countryCode?.let { "+$it" } ?: ""
    }

    private val fields get() = Field.values().filter { it in cfg.fields }

    // ---------- data ----------
    fun count(): Int {
        val a = mutableListOf<Any>(); val w = cfg.filter.where(a)
        return (db.calls().longValue(SimpleSQLiteQuery("SELECT COUNT(*) ${Sql.FROM} WHERE $w", a.toTypedArray())) ?: 0).toInt()
    }

    /** Streams calls in pages to keep memory flat. */
    fun forEachCall(block: (CallRow) -> Unit) {
        val q = Sql.calls(cfg.filter, cfg.sort)
        val a = mutableListOf<Any>(); cfg.filter.where(a)
        var offset = 0; val total = count()
        while (true) {
            val page = db.calls().calls(SimpleSQLiteQuery(q.sql + " LIMIT 2000 OFFSET $offset", a.toTypedArray()))
            if (page.isEmpty()) break
            page.forEach(block)
            offset += page.size
            progress(offset, total)
            if (page.size < 2000) break
        }
    }

    fun groups(): List<GroupRow> = db.calls().groups(Sql.groups(cfg.filter, GroupSort.TOTAL))

    fun summary(f: Filter = cfg.filter): Summary = StatsRepo(ctx).summary(f)

    fun title(): String = cfg.title ?: when (cfg.kind) {
        Kind.FULL -> t("سجل المكالمات", "Call log")
        Kind.GROUPED -> t("السجل المجمّع حسب الرقم", "Calls grouped by number")
        Kind.STATS -> t("الإحصائيات", "Statistics")
        Kind.COMPARE -> t("المقارنات", "Comparison")
        Kind.TIMESHEET -> "Time Sheet"
    }

    fun periodText(): String {
        val (a, b) = cfg.filter.period.range()
        return when {
            a == null && b == null -> t("كل الفترات", "All time")
            else -> "${a?.let { Fmt.date(it) } ?: "…"} – ${b?.let { Fmt.date(it - 1) } ?: Fmt.date(System.currentTimeMillis())}"
        }
    }

    fun summaryLines(s: Summary): List<Pair<String, String>> = listOf(
        t("عدد المكالمات", "Calls") to "${s.count}",
        t("إجمالي المدة", "Total duration") to Fmt.hms(s.total),
        t("بالساعات العشرية", "Decimal hours") to Fmt.decimalHours(s.total),
        t("بالدقائق", "Minutes") to "%.1f".format(Locale.US, s.total / 60.0),
        t("متوسط المجابة", "Avg. answered") to Fmt.clock(s.avgAnswered),
        t("واردة", "Incoming") to "${s.nIn}", t("صادرة", "Outgoing") to "${s.nOut}", t("فائتة", "Missed") to "${s.nMissed}",
        t("مرفوضة", "Rejected") to "${s.nRejected}", t("محظورة", "Blocked") to "${s.nBlocked}",
        t("أرقام مختلفة", "Distinct numbers") to "${s.distinct}",
    ) + (if (s.unknownDur > 0) listOf(t("مدد غير متاحة (الإجمالي ناقص)", "Unknown durations (total incomplete)") to "${s.unknownDur}") else emptyList()) +
        (if (s.count > 0) listOf(t("أول / آخر", "First / last") to "${Fmt.dateTime(s.first)} / ${Fmt.dateTime(s.last)}") else emptyList())

    // ---------- writers ----------
    fun write(out: OutputStream) {
        when (cfg.format) {
            Format.CSV -> csv(out); Format.JSON -> json(out); Format.XLSX -> xlsx(out); Format.PDF -> pdf(out)
        }
    }

    private fun q(s: String) = "\"" + s.replace("\"", "\"\"") + "\""

    private fun csv(out: OutputStream) {
        val w = BufferedWriter(OutputStreamWriter(out, Charsets.UTF_8))
        w.write("﻿")
        when (cfg.kind) {
            Kind.GROUPED -> {
                w.write(listOf(t("الاسم", "Name"), t("الرقم", "Number"), t("العدد", "Count"), t("المدة", "Duration"), t("بالثواني", "Seconds"),
                    t("واردة", "In"), t("صادرة", "Out"), t("فائتة", "Missed"), t("آخر مكالمة", "Last call")).joinToString(",") { q(it) } + "\n")
                groups().forEach { g ->
                    w.write(listOf(if (cfg.hideNames) "•••" else Names.group(g, contacts) ?: "", number(g.rawNumber, g.normNumber), "${g.cnt}", Fmt.hms(g.total), "${g.total}",
                        "${g.nIn}", "${g.nOut}", "${g.nMissed}", Fmt.dateTime(g.lastDate)).joinToString(",") { q(it) } + "\n")
                }
            }
            Kind.STATS, Kind.COMPARE -> summaryLines(summary()).forEach { (k, v) -> w.write(q(k) + "," + q(v) + "\n") }
            else -> {
                w.write((fields.map { label(it) } + t("المدة بالثواني", "Duration (s)")).joinToString(",") { q(it) } + "\n")
                forEachCall { r -> w.write((fields.map { cell(r, it) } + (r.duration?.toString() ?: "")).joinToString(",") { q(it) } + "\n") }
                if (cfg.summary && cfg.kind == Kind.TIMESHEET) { w.write("\n"); summaryLines(summary()).forEach { (k, v) -> w.write(q(k) + "," + q(v) + "\n") } }
            }
        }
        w.flush()
    }

    private fun json(out: OutputStream) {
        val w = JsonWriter(OutputStreamWriter(out, Charsets.UTF_8)); w.setIndent(" ")
        w.beginObject()
        w.name("app").value("MyLog"); w.name("title").value(title()); w.name("period").value(periodText())
        w.name("generated").value(Fmt.dateTime(System.currentTimeMillis()))
        if (cfg.summary || cfg.kind == Kind.STATS) { w.name("summary").beginObject(); summaryLines(summary()).forEach { (k, v) -> w.name(k).value(v) }; w.endObject() }
        when (cfg.kind) {
            Kind.GROUPED -> { w.name("numbers").beginArray(); groups().forEach { g ->
                w.beginObject().name("name").value(if (cfg.hideNames) "•••" else Names.group(g, contacts)).name("number").value(number(g.rawNumber, g.normNumber))
                    .name("count").value(g.cnt.toLong()).name("durationSeconds").value(g.total).name("incoming").value(g.nIn.toLong()).name("outgoing").value(g.nOut.toLong())
                    .name("missed").value(g.nMissed.toLong()).name("lastCall").value(Fmt.dateTime(g.lastDate)).endObject()
            }; w.endArray() }
            Kind.STATS, Kind.COMPARE -> {}
            else -> {
                w.name("calls").beginArray()
                forEachCall { r ->
                    w.beginObject(); fields.forEach { f -> w.name(f.en.lowercase(Locale.US).replace(' ', '_')).value(cell(r, f)) }
                    w.name("duration_seconds"); if (r.duration == null) w.nullValue() else w.value(r.duration)
                    w.name("timestamp").value(r.date); w.endObject()
                }
                w.endArray()
            }
        }
        w.endObject(); w.flush()
    }

    // Minimal OOXML writer (inline strings), streamed.
    private fun xlsx(out: OutputStream) {
        val n = if (cfg.kind == Kind.FULL || cfg.kind == Kind.TIMESHEET) count() else 0
        if (n > 1_048_000) throw ExportLimitException(t("عدد الصفوف يتجاوز حد Excel (1,048,576). قسّم بالفترة أو استخدم CSV.", "Too many rows for Excel; split by period or use CSV."))
        val z = ZipOutputStream(out)
        val sheets = mutableListOf<String>()
        fun put(name: String, body: String) { z.putNextEntry(ZipEntry(name)); z.write(body.toByteArray(Charsets.UTF_8)); z.closeEntry() }
        fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").filter { it == '\t' || it == '\n' || it >= ' ' }
        fun colName(i: Int): String { var x = i; var s = ""; do { s = ('A' + x % 26) + s; x = x / 26 - 1 } while (x >= 0); return s }
        fun sheet(name: String, rtl: Boolean, rows: (writeRow: (List<Any?>) -> Unit) -> Unit) {
            sheets += name
            z.putNextEntry(ZipEntry("xl/worksheets/sheet${sheets.size}.xml"))
            val w = BufferedWriter(OutputStreamWriter(z, Charsets.UTF_8))
            w.write("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?><worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetViews><sheetView workbookViewId="0"${if (rtl) " rightToLeft=\"1\"" else ""}/></sheetViews><sheetData>""")
            var r = 0
            rows { cells ->
                r++
                w.write("<row r=\"$r\">")
                cells.forEachIndexed { i, v ->
                    val ref = colName(i) + r
                    when (v) {
                        null -> {}
                        is Number -> w.write("<c r=\"$ref\"${if (r == 1) " s=\"1\"" else ""}><v>$v</v></c>")
                        else -> w.write("<c r=\"$ref\" t=\"inlineStr\"${if (r == 1) " s=\"1\"" else ""}><is><t xml:space=\"preserve\">${esc(v.toString())}</t></is></c>")
                    }
                }
                w.write("</row>")
            }
            w.write("</sheetData></worksheet>"); w.flush()
            z.closeEntry()
        }
        when (cfg.kind) {
            Kind.GROUPED -> sheet(t("الأرقام", "Numbers"), ar) { row ->
                row(listOf(t("الاسم", "Name"), t("الرقم", "Number"), t("العدد", "Count"), t("المدة", "Duration"), t("بالثواني", "Seconds"), t("واردة", "In"), t("صادرة", "Out"), t("فائتة", "Missed"), t("آخر مكالمة", "Last call")))
                groups().forEach { g -> row(listOf(if (cfg.hideNames) "•••" else Names.group(g, contacts) ?: "", number(g.rawNumber, g.normNumber), g.cnt, Fmt.hms(g.total), g.total, g.nIn, g.nOut, g.nMissed, Fmt.dateTime(g.lastDate))) }
            }
            Kind.STATS, Kind.COMPARE -> {}
            else -> sheet(t("المكالمات", "Calls"), ar) { row ->
                row(fields.map { label(it) } + t("المدة بالثواني", "Duration (s)"))
                forEachCall { r -> row(fields.map { cell(r, it) } + listOf(r.duration)) }
            }
        }
        if (cfg.summary || cfg.kind == Kind.STATS || cfg.kind == Kind.COMPARE) sheet(t("الملخص", "Summary"), ar) { row ->
            row(listOf(title(), periodText()))
            summaryLines(summary()).forEach { (k, v) -> row(listOf(k, v)) }
            if (cfg.kind == Kind.STATS) {
                row(emptyList()); row(listOf(t("الشهر", "Month"), t("العدد", "Count"), t("المدة بالثواني", "Seconds")))
                StatsRepo(ctx).series(cfg.filter, Gran.MONTH).forEach { b -> row(listOf(b.key, b.count, b.duration)) }
                row(emptyList()); row(listOf(t("الأكثر تواصلاً", "Top numbers"), t("العدد", "Count"), t("المدة بالثواني", "Seconds")))
                StatsRepo(ctx).top(cfg.filter, TopBy.DURATION, 20).forEach { s -> row(listOf(if (cfg.hideNames) number(s.raw, s.norm) else Names.current(s.name, s.lastName, contacts) ?: number(s.raw, s.norm), s.count, s.duration)) }
            }
            if (cfg.kind == Kind.COMPARE) compareRows().forEach { row(it) }
        }
        put("[Content_Types].xml", """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/><Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>""" +
            sheets.indices.joinToString("") { """<Override PartName="/xl/worksheets/sheet${it + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>""" } + "</Types>")
        put("_rels/.rels", """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/></Relationships>""")
        put("xl/workbook.xml", """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets>""" +
            sheets.mapIndexed { i, s -> """<sheet name="${esc(s).take(31)}" sheetId="${i + 1}" r:id="rId${i + 1}"/>""" }.joinToString("") + "</sheets></workbook>")
        put("xl/_rels/workbook.xml.rels", """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
            sheets.indices.joinToString("") { """<Relationship Id="rId${it + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet${it + 1}.xml"/>""" } +
            """<Relationship Id="rId${sheets.size + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/></Relationships>""")
        put("xl/styles.xml", """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><fonts count="2"><font><sz val="11"/><name val="Calibri"/></font><font><b/><sz val="11"/><name val="Calibri"/></font></fonts><fills count="2"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill></fills><borders count="1"><border/></borders><cellStyleXfs count="1"><xf/></cellStyleXfs><cellXfs count="2"><xf fontId="0"/><xf fontId="1" applyFont="1"/></cellXfs></styleSheet>""")
        z.finish()
    }

    fun compareRows(): List<List<Any?>> {
        val (from, to) = cfg.filter.period.range()
        if (from == null) return listOf(listOf(t("المقارنة تتطلب فترة محددة", "Comparison requires a period")))
        val end = to ?: System.currentTimeMillis(); val len = end - from
        val a = summary(cfg.filter); val b = summary(cfg.filter.copy(period = Period(PeriodKind.CUSTOM, from - len, from)))
        return listOf(
            emptyList(),
            listOf("", t("الحالية", "Current"), t("السابقة", "Previous")),
            listOf(t("المكالمات", "Calls"), a.count, b.count),
            listOf(t("المدة (ث)", "Duration (s)"), a.total, b.total),
            listOf(t("الفائتة", "Missed"), a.nMissed, b.nMissed),
            listOf(t("صادرة", "Outgoing"), a.nOut, b.nOut),
            listOf(t("واردة", "Incoming"), a.nIn, b.nIn),
            listOf(t("أرقام مختلفة", "Distinct"), a.distinct, b.distinct),
        )
    }

    // ---------- PDF (A4, RTL/LTR, multi-page) ----------
    private fun pdf(out: OutputStream) {
        val doc = PdfDocument()
        val W = 595; val H = 842; val M = 36f
        val plex = ResourcesCompat.getFont(ctx, R.font.plex_regular)
        val plexB = ResourcesCompat.getFont(ctx, R.font.plex_semibold)
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = plex; textSize = 8.5f; color = Color.parseColor("#191B1E") }
        val tpB = TextPaint(tp).apply { typeface = plexB }
        val tpSec = TextPaint(tp).apply { color = Color.parseColor("#656970") }
        val gold = Color.parseColor("#B58B3A")
        val line = Paint().apply { color = Color.parseColor("#E5E5E7"); strokeWidth = 0.6f }
        var pageNo = 0
        var page: PdfDocument.Page? = null
        var cv: Canvas? = null
        var y = 0f
        val logo: Bitmap? = when (cfg.logo) {
            LogoOpt.MYLOG -> BitmapFactory.decodeResource(ctx.resources, R.drawable.logo_full)
            LogoOpt.USER -> cfg.userLogo?.let { u -> runCatching { ctx.contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it) } }.getOrNull() }
            LogoOpt.NONE -> null
        }
        val align = if (ar) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL

        fun text(s: String, x: Float, yy: Float, w: Float, p: TextPaint, al: Layout.Alignment = align, maxLines: Int = 1): Float {
            val l = StaticLayout.Builder.obtain(s, 0, s.length, p, w.toInt().coerceAtLeast(1)).setAlignment(al)
                .setTextDirection(if (ar) android.text.TextDirectionHeuristics.RTL else android.text.TextDirectionHeuristics.LTR)
                .setMaxLines(maxLines).setEllipsize(TextUtils.TruncateAt.END).build()
            cv!!.save(); cv!!.translate(x, yy); l.draw(cv!!); cv!!.restore()
            return l.height.toFloat()
        }
        fun finishPage() {
            page?.let { pg ->
                text(t("صفحة", "Page") + " $pageNo · MyLog · " + Fmt.dateTime(System.currentTimeMillis()), M, H - 24f, W - 2 * M, tpSec, Layout.Alignment.ALIGN_CENTER)
                doc.finishPage(pg)
            }
        }
        fun newPage() {
            finishPage()
            pageNo++
            page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, pageNo).create()); cv = page!!.canvas
            cv!!.drawColor(Color.WHITE)
            y = M
            if (pageNo == 1) {
                logo?.let { b ->
                    val h = 46f; val w = h * b.width / b.height
                    val x = if (ar) M else W - M - w
                    cv!!.drawBitmap(b, null, RectF(x, y, x + w, y + h), Paint(Paint.FILTER_BITMAP_FLAG))
                }
                val tw = W - 2 * M - 70
                val tx = if (ar) M + 70 else M
                text(title(), tx, y, tw, TextPaint(tpB).apply { textSize = 16f })
                text((cfg.subject?.let { "$it · " } ?: "") + periodText(), tx, y + 22, tw, tpSec)
                y += 58f
                cv!!.drawLine(M, y, W - M, y, Paint().apply { color = gold; strokeWidth = 1.2f }); y += 10f
            }
        }
        fun ensure(h: Float) { if (page == null || y + h > H - 44) newPage() }

        newPage()
        if (cfg.summary || cfg.kind == Kind.STATS || cfg.kind == Kind.COMPARE || cfg.kind == Kind.TIMESHEET) {
            val lines = summaryLines(summary())
            val colW = (W - 2 * M) / 2
            lines.chunked(2).forEach { pair ->
                ensure(16f)
                pair.forEachIndexed { i, (k, v) ->
                    val x = if (ar) W - M - (i + 1) * colW else M + i * colW
                    text("$k: $v", x, y, colW - 6, if (i == 0 && pair.size == 1) tpB else tp)
                }
                y += 14f
            }
            y += 8f
        }
        if (cfg.kind == Kind.STATS && cfg.charts) {
            val series = StatsRepo(ctx).series(cfg.filter, Gran.MONTH).takeLast(24)
            if (series.isNotEmpty()) {
                ensure(140f)
                text(t("المكالمات شهرياً", "Calls per month"), M, y, W - 2 * M, tpB); y += 16f
                val ch = 100f; val cw = W - 2 * M; val max = series.maxOf { it.count }.coerceAtLeast(1)
                val bw = cw / series.size
                series.forEachIndexed { i, b ->
                    val h = ch * b.count / max
                    val x = if (ar) W - M - (i + 1) * bw else M + i * bw
                    cv!!.drawRect(x + 1, y + ch - h, x + bw - 1, y + ch, Paint().apply { color = gold })
                }
                y += ch + 4
                text("${series.first().key}  …  ${series.last().key}", M, y, W - 2 * M, tpSec, Layout.Alignment.ALIGN_CENTER); y += 16f
            }
            val types = summary()
            ensure(90f)
            text(t("توزيع الأنواع", "Types"), M, y, W - 2 * M, tpB); y += 16f
            val pairs = listOf(TypeGroup.IN to types.nIn, TypeGroup.OUT to types.nOut, TypeGroup.MISSED to types.nMissed, TypeGroup.REJECTED to types.nRejected, TypeGroup.BLOCKED to types.nBlocked)
            val tot = pairs.sumOf { it.second }.coerceAtLeast(1)
            val colors = mapOf(TypeGroup.IN to "#23865D", TypeGroup.OUT to "#3568B8", TypeGroup.MISSED to "#D14343", TypeGroup.REJECTED to "#C07826", TypeGroup.BLOCKED to "#777B82")
            pairs.forEach { (g, n) ->
                ensure(14f)
                val bw = (W - 2 * M - 140) * n / tot
                text("${if (ar) g.ar else g.en}  $n", if (ar) W - M - 120 else M, y, 120f, tp)
                val x0 = if (ar) W - M - 130 - bw else M + 130
                cv!!.drawRect(x0, y + 3, x0 + bw, y + 10, Paint().apply { color = Color.parseColor(colors[g]) })
                y += 14f
            }
            y += 8f
            ensure(30f); text(t("الأكثر تواصلاً", "Top numbers"), M, y, W - 2 * M, tpB); y += 16f
            StatsRepo(ctx).top(cfg.filter, TopBy.DURATION, 15).forEach { s ->
                ensure(13f)
                val nm = if (cfg.hideNames) number(s.raw, s.norm) else Names.current(s.name, s.lastName, contacts) ?: number(s.raw, s.norm)
                text("$nm — ${s.count} · ${Fmt.hms(s.duration)}", M, y, W - 2 * M, tp); y += 13f
            }
        }
        if (cfg.kind == Kind.COMPARE) {
            compareRows().forEach { r -> ensure(14f); text(r.joinToString("    ") { it?.toString() ?: "" }, M, y, W - 2 * M, if (r.size == 3 && r[0] == "") tpB else tp); y += 14f }
        }
        // table
        if (cfg.kind == Kind.FULL || cfg.kind == Kind.TIMESHEET || cfg.kind == Kind.GROUPED) {
            val cols: List<String>; val weights: List<Float>
            if (cfg.kind == Kind.GROUPED) {
                cols = listOf(t("الاسم", "Name"), t("الرقم", "Number"), t("العدد", "Count"), t("المدة", "Duration"), t("آخر مكالمة", "Last call"))
                weights = listOf(2.2f, 2f, 0.8f, 1.2f, 1.8f)
            } else {
                cols = fields.map { label(it) }
                weights = fields.map { when (it) { Field.NAME -> 2f; Field.NUMBER -> 1.8f; Field.DATE -> 1.3f; Field.TIME -> 1f; Field.DURATION -> 1f; Field.TAGS -> 1.5f; else -> 1f } }
            }
            val totalW = W - 2 * M; val sw = weights.sum()
            val widths = weights.map { totalW * it / sw }
            fun row(cells: List<String>, header: Boolean) {
                ensure(14f)
                if (header || y == M) { /* header repeated on new pages below */ }
                var x = if (ar) W - M else M
                cells.forEachIndexed { i, s ->
                    val w = widths[i]
                    val cx = if (ar) x - w else x
                    text(s, cx + 2, y, w - 4, if (header) tpB else tp)
                    x = if (ar) x - w else x + w
                }
                y += 13f
                cv!!.drawLine(M, y - 1, W - M, y - 1, line)
            }
            row(cols, true)
            var lastPage = pageNo
            fun body(cells: List<String>) { ensure(14f); if (pageNo != lastPage) { lastPage = pageNo; row(cols, true) }; row(cells, false) }
            if (cfg.kind == Kind.GROUPED) groups().forEach { g ->
                body(listOf(if (cfg.hideNames) "•••" else Names.group(g, contacts) ?: "", number(g.rawNumber, g.normNumber), "${g.cnt}", Fmt.hms(g.total), Fmt.dateTime(g.lastDate)))
            } else forEachCall { r -> body(fields.map { cell(r, it) }) }
        }
        finishPage()
        doc.writeTo(out); doc.close()
    }

    companion object {
        fun exportDir(ctx: Context) = File(ctx.cacheDir, "exports").apply { mkdirs() }
        fun fileName(cfg: ExportConfig) = "MyLog-" + cfg.kind.name.lowercase(Locale.US) + "-" +
            java.text.SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(java.util.Date()) + "." + cfg.format.ext
    }
}
