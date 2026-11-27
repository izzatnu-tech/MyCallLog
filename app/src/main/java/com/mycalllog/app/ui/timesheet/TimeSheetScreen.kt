package com.mycalllog.app.ui.timesheet

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.mycalllog.app.R
import com.mycalllog.app.data.AppDb
import com.mycalllog.app.data.CallRow
import com.mycalllog.app.data.CallSort
import com.mycalllog.app.data.Filter
import com.mycalllog.app.data.Sql
import com.mycalllog.app.data.TimeSheetDraft
import com.mycalllog.app.data.TypeGroup
import com.mycalllog.app.export.ExportConfig
import com.mycalllog.app.export.Kind
import com.mycalllog.app.ui.BtnKind
import com.mycalllog.app.ui.Card
import com.mycalllog.app.ui.Fmt
import com.mycalllog.app.ui.LIcon
import com.mycalllog.app.ui.MyLogButton
import com.mycalllog.app.ui.Segmented
import com.mycalllog.app.ui.SubScreen
import com.mycalllog.app.ui.report.ReportBuilder
import com.mycalllog.app.ui.theme.LocalMyLog
import com.mycalllog.app.ui.theme.TypeScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Time Sheet (spec 4.15): pick the calls that count, see pinned totals, save a draft, export. */
@Composable
fun TimeSheetScreen(norm: String, draft: Long, onBack: () -> Unit) {
    val c = LocalMyLog.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var rows by remember { mutableStateOf<List<CallRow>>(emptyList()) }
    var selected by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var unit by remember { mutableStateOf(0) }      // 0 HH:MM:SS, 1 decimal hours, 2 minutes
    var period by remember { mutableStateOf(0) }    // 0 all, 1 this month, 2 last month
    var exporting by remember { mutableStateOf(false) }
    var draftId by remember { mutableStateOf(draft) }
    var saved by remember { mutableStateOf(false) }

    LaunchedEffect(norm) {
        val (list, sel) = withContext(Dispatchers.IO) {
            val db = AppDb.get(ctx)
            val l = db.calls().calls(Sql.calls(Filter(numbers = setOf(norm)), CallSort.NEWEST))
            val d = if (draft > 0) db.meta().draft(draft) else null
            val ids = d?.selectedIds?.split(",")?.mapNotNull { it.toLongOrNull() }?.toSet()
            l to (ids ?: l.filter { (it.duration ?: 0) > 0 }.map { it.id }.toSet())
        }
        rows = list; selected = sel
    }

    val now = java.util.Calendar.getInstance()
    fun inPeriod(t: Long): Boolean {
        if (period == 0) return true
        val x = java.util.Calendar.getInstance().apply { timeInMillis = t }
        val m = now.clone() as java.util.Calendar
        if (period == 2) m.add(java.util.Calendar.MONTH, -1)
        return x.get(java.util.Calendar.YEAR) == m.get(java.util.Calendar.YEAR) && x.get(java.util.Calendar.MONTH) == m.get(java.util.Calendar.MONTH)
    }
    val visible = rows.filter { inPeriod(it.date) }
    val chosen = rows.filter { it.id in selected }
    val totalSec = chosen.sumOf { it.duration ?: 0L }
    val hidden = chosen.count { !inPeriod(it.date) }
    val unknownDur = chosen.count { it.duration == null }
    val title = rows.firstOrNull()?.let { it.contactName ?: it.lastName ?: it.nameAtCall } ?: norm

    fun fmtTotal(s: Long) = when (unit) {
        0 -> Fmt.hms(s)
        1 -> Fmt.decimalHours(s) + " س"
        else -> "%.1f د".format(java.util.Locale.US, s / 60.0)
    }

    if (exporting) {
        ReportBuilder(
            title = "تصدير Time Sheet",
            initial = ExportConfig(kind = Kind.TIMESHEET, filter = Filter(numbers = setOf(norm), ids = selected), subject = "$title · $norm", title = "Time Sheet"),
            scopeText = "${chosen.size} مكالمة · ${fmtTotal(totalSec)}",
            allowKind = false,
            onBack = { exporting = false },
        )
        return
    }

    SubScreen("Time Sheet · $title", onBack, scroll = false) {
        Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text("إجمالي المحدد", style = TypeScale.label, color = c.secondary)
            Text(fmtTotal(totalSec), style = TypeScale.title, color = c.gold)
            Text("${chosen.size} مكالمة محددة من ${rows.size}", style = TypeScale.body, color = c.secondary)
            if (hidden > 0) Text("تنبيه: $hidden مكالمة محددة غير ظاهرة بالفترة الحالية لكنها محسوبة بالمجموع", style = TypeScale.body, color = c.warning)
            if (unknownDur > 0) Text("$unknownDur مكالمة مدتها غير متاحة وغير محسوبة", style = TypeScale.body, color = c.warning)
        }
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Segmented(listOf("HH:MM:SS", "ساعات عشرية", "دقائق"), unit) { unit = it }
            Segmented(listOf("كل الفترات", "هذا الشهر", "الشهر الماضي"), period) { period = it }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MyLogButton("تحديد الكل", kind = BtnKind.SECONDARY, modifier = Modifier.weight(1f)) { selected = selected + visible.map { it.id } }
                MyLogButton("استبعاد الفائتة", kind = BtnKind.SECONDARY, modifier = Modifier.weight(1f)) {
                    selected = selected - visible.filter { TypeGroup.of(it.type) in setOf(TypeGroup.MISSED, TypeGroup.REJECTED, TypeGroup.BLOCKED) }.map { it.id }.toSet()
                }
                MyLogButton("إلغاء الكل", kind = BtnKind.SECONDARY, modifier = Modifier.weight(1f)) { selected = selected - visible.map { it.id }.toSet() }
            }
        }
        Spacer(Modifier.height(8.dp))
        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            items(visible, key = { it.id }) { r ->
                val on = r.id in selected
                Row(
                    Modifier.fillMaxWidth().clickable { selected = if (on) selected - r.id else selected + r.id }.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LIcon(if (on) R.drawable.ic_square_check_big else R.drawable.ic_square, if (on) c.gold else c.secondary, 22.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(Fmt.dateTime(r.date), style = TypeScale.body, color = c.text)
                        Text(TypeGroup.of(r.type).ar, style = TypeScale.label, color = c.secondary)
                    }
                    Text(Fmt.callDuration(r.type, r.duration), style = TypeScale.body, color = c.text)
                }
            }
        }
        Row(Modifier.fillMaxWidth().background(c.surface).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MyLogButton(if (saved) "تم الحفظ" else "حفظ كمسودة", kind = BtnKind.SECONDARY, modifier = Modifier.weight(1f)) {
                scope.launch(Dispatchers.IO) {
                    val t = System.currentTimeMillis()
                    val m = AppDb.get(ctx).meta()
                    val old = if (draftId > 0) m.draft(draftId) else null
                    draftId = m.upsertDraft(TimeSheetDraft(
                        id = old?.id ?: 0, normNumber = norm, title = title, createdAt = old?.createdAt ?: t, updatedAt = t,
                        selectedIds = selected.joinToString(","), settingsJson = "{\"unit\":$unit}",
                    )).let { if (it > 0) it else draftId }
                    saved = true
                }
            }
            MyLogButton("تصدير", enabled = chosen.isNotEmpty(), modifier = Modifier.weight(1f)) { exporting = true }
        }
    }
}
