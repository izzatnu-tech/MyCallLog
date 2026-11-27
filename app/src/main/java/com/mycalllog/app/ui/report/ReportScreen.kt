package com.mycalllog.app.ui.report

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.mycalllog.app.Prefs
import com.mycalllog.app.R
import com.mycalllog.app.data.Filter
import com.mycalllog.app.export.ExportConfig
import com.mycalllog.app.export.Exporter
import com.mycalllog.app.export.Field
import com.mycalllog.app.export.Format
import com.mycalllog.app.export.Kind
import com.mycalllog.app.export.LogoOpt
import com.mycalllog.app.ui.Actions
import com.mycalllog.app.ui.AppState
import com.mycalllog.app.ui.BtnKind
import com.mycalllog.app.ui.Card
import com.mycalllog.app.ui.MyLogButton
import com.mycalllog.app.ui.MyLogFilterChip
import com.mycalllog.app.ui.MyLogProgress
import com.mycalllog.app.ui.MyLogSettingRow
import com.mycalllog.app.ui.ReportKind
import com.mycalllog.app.ui.ReportScope
import com.mycalllog.app.ui.SectionTitle
import com.mycalllog.app.ui.Segmented
import com.mycalllog.app.ui.SubScreen
import com.mycalllog.app.ui.theme.LocalMyLog
import com.mycalllog.app.ui.theme.TypeScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.coroutineContext

private val KINDS = listOf(Kind.FULL to "كامل", Kind.GROUPED to "مجمّع", Kind.STATS to "إحصائيات", Kind.COMPARE to "مقارنة")

@Composable
fun ReportScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val req = remember { AppState.pendingReport.value }
    val base: Filter = when (req.scope) {
        ReportScope.ALL -> Filter(); ReportScope.FILTER -> req.filter.copy()
        ReportScope.SELECTED -> Filter(ids = req.ids.toSet()); ReportScope.NUMBER -> Filter(numbers = setOfNotNull(req.number))
    }
    val kind0 = when (req.kind) { ReportKind.GROUPED -> Kind.GROUPED; ReportKind.STATS -> Kind.STATS; ReportKind.COMPARE -> Kind.COMPARE; else -> Kind.FULL }
    ReportBuilder("التقرير والتصدير", ExportConfig(kind = kind0, filter = base, lang = Prefs.get(ctx).reportLang.value,
        subject = req.title), scopeText = req.scope.ar + if (req.scope == ReportScope.SELECTED) " (${req.ids.size})" else "",
        allowKind = true, onBack = onBack)
}

/** Shared report setup + preview + export (also used by Time Sheet). */
@Composable
fun ReportBuilder(title: String, initial: ExportConfig, scopeText: String, allowKind: Boolean, onBack: () -> Unit) {
    val c = LocalMyLog.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var cfg by remember { mutableStateOf(initial) }
    var progress by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    var result by remember { mutableStateOf<File?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var preview by remember { mutableStateOf<List<Bitmap>>(emptyList()) }
    var titleText by remember { mutableStateOf(initial.title ?: "") }
    val pickLogo = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) { runCatching { ctx.contentResolver.takePersistableUriPermission(u, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }; cfg = cfg.copy(logo = LogoOpt.USER, userLogo = u) }
    }
    val saveAs = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(cfg.format.mime)) { u ->
        val f = result
        if (u != null && f != null) scope.launch(Dispatchers.IO) {
            runCatching { ctx.contentResolver.openOutputStream(u)!!.use { o -> f.inputStream().use { it.copyTo(o) } } }
                .onSuccess { withContext(Dispatchers.Main) { Actions.toast(ctx, "تم الحفظ") } }
                .onFailure { withContext(Dispatchers.Main) { Actions.toast(ctx, "تعذر الحفظ") } }
        }
    }

    fun run(previewOnly: Boolean) {
        error = null; result = null; preview = emptyList()
        val conf = cfg.copy(title = titleText.ifBlank { null }, format = if (previewOnly) Format.PDF else cfg.format)
        job = scope.launch {
            progress = 0 to 0
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val ctxJob = coroutineContext
                    val file = File(Exporter.exportDir(ctx), if (previewOnly) "preview.pdf" else Exporter.fileName(conf))
                    file.outputStream().use { out ->
                        Exporter(ctx, conf) { a, b -> ctxJob.ensureActive(); progress = a to b }.write(out)
                    }
                    file
                }
            }
            progress = null
            res.onSuccess { f ->
                if (previewOnly) preview = withContext(Dispatchers.IO) { render(f, 3) } else result = f
            }.onFailure { e -> if (e !is kotlinx.coroutines.CancellationException) error = e.message ?: "فشل التصدير" }
        }
    }

    SubScreen(title, onBack) {
        Text("النطاق: $scopeText", style = TypeScale.small, color = c.secondary, modifier = Modifier.padding(horizontal = 16.dp))
        if (allowKind) {
            SectionTitle("نوع التقرير")
            Segmented(KINDS.map { it.second }, KINDS.indexOfFirst { it.first == cfg.kind }.coerceAtLeast(0), Modifier.fillMaxWidth().padding(horizontal = 16.dp)) { cfg = cfg.copy(kind = KINDS[it].first) }
        }
        SectionTitle("الصيغة")
        FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Format.values().forEach { f -> MyLogFilterChip(f.name, cfg.format == f) { cfg = cfg.copy(format = f) } }
        }
        if (cfg.kind == Kind.FULL || cfg.kind == Kind.TIMESHEET) {
            SectionTitle("الحقول")
            FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Field.values().forEach { f -> MyLogFilterChip(f.ar, f in cfg.fields) { cfg = cfg.copy(fields = if (f in cfg.fields) cfg.fields - f else cfg.fields + f) } }
            }
        }
        SectionTitle("اللغة")
        Segmented(listOf("العربية", "English"), if (cfg.lang == "en") 1 else 0, Modifier.fillMaxWidth().padding(horizontal = 16.dp)) { cfg = cfg.copy(lang = if (it == 1) "en" else "ar") }
        if (cfg.format == Format.PDF) {
            SectionTitle("العنوان والشعار")
            OutlinedTextField(titleText, { titleText = it }, label = { Text("عنوان اختياري") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp))
            FlowRow(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MyLogFilterChip("شعار MyLog", cfg.logo == LogoOpt.MYLOG) { cfg = cfg.copy(logo = LogoOpt.MYLOG) }
                MyLogFilterChip(if (cfg.userLogo != null) "شعاري ✓" else "شعاري…", cfg.logo == LogoOpt.USER, R.drawable.ic_image) { pickLogo.launch(arrayOf("image/*")) }
                MyLogFilterChip("بلا شعار", cfg.logo == LogoOpt.NONE) { cfg = cfg.copy(logo = LogoOpt.NONE) }
            }
        }
        SectionTitle("الخصوصية والمحتوى")
        MyLogSettingRow("إخفاء الأسماء", null, checked = cfg.hideNames, onCheckedChange = { cfg = cfg.copy(hideNames = it) })
        MyLogSettingRow("إخفاء الأرقام", null, checked = cfg.hideNumbers, onCheckedChange = { cfg = cfg.copy(hideNumbers = it) })
        MyLogSettingRow("تضمين الملخص", null, checked = cfg.summary, onCheckedChange = { cfg = cfg.copy(summary = it) })
        if (cfg.kind == Kind.STATS && cfg.format == Format.PDF) MyLogSettingRow("تضمين الرسوم", null, checked = cfg.charts, onCheckedChange = { cfg = cfg.copy(charts = it) })
        if (cfg.format == Format.XLSX) Text("Excel: جدول البيانات وورقة ملخص (الرسوم في PDF فقط). الحد ~1,048,576 صفاً.", style = TypeScale.small, color = c.secondary, modifier = Modifier.padding(horizontal = 16.dp))
        Text("التصدير ليس نسخة احتياطية ولا يمكن استعادته كأرشيف.", style = TypeScale.small, color = c.secondary, modifier = Modifier.padding(16.dp))

        val p = progress
        if (p != null) {
            MyLogProgress(if (p.second > 0) p.first.toFloat() / p.second else null, if (p.second > 0) "${p.first} / ${p.second}" else "جارٍ التحضير…")
            MyLogButton("إلغاء", Modifier.padding(horizontal = 16.dp), BtnKind.TERTIARY) { job?.cancel(); progress = null }
        } else Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (cfg.format == Format.PDF || true) MyLogButton("معاينة A4", Modifier.weight(1f), BtnKind.SECONDARY, icon = R.drawable.ic_eye) { run(true) }
            MyLogButton("تصدير", Modifier.weight(1f), icon = R.drawable.ic_file_output) { run(false) }
        }
        error?.let { Text(it, style = TypeScale.body, color = c.error, modifier = Modifier.padding(16.dp)) }
        result?.let { f ->
            Card(Modifier.padding(16.dp)) {
                Text("جاهز: ${f.name} (${f.length() / 1024} KB)", style = TypeScale.body, color = c.text)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MyLogButton("مشاركة", Modifier.weight(1f), icon = R.drawable.ic_share_2) {
                        Actions.shareFile(ctx, FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f), cfg.format.mime)
                    }
                    MyLogButton("حفظ في…", Modifier.weight(1f), BtnKind.SECONDARY, icon = R.drawable.ic_download) { saveAs.launch(f.name) }
                }
            }
        }
        preview.forEach { b ->
            Image(b.asImageBitmap(), "معاينة", Modifier.fillMaxWidth().padding(16.dp).aspectRatio(b.width.toFloat() / b.height)
                .border(1.dp, c.border).background(Color.White))
        }
        Spacer(Modifier.height(24.dp))
    }
}

fun render(f: File, pages: Int): List<Bitmap> {
    val out = ArrayList<Bitmap>()
    ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
        PdfRenderer(pfd).use { r ->
            for (i in 0 until minOf(pages, r.pageCount)) {
                r.openPage(i).use { pg ->
                    val b = Bitmap.createBitmap(pg.width * 2, pg.height * 2, Bitmap.Config.ARGB_8888)
                    b.eraseColor(android.graphics.Color.WHITE)
                    pg.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    out += b
                }
            }
        }
    }
    return out
}
