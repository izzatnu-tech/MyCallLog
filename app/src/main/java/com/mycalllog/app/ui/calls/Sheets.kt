package com.mycalllog.app.ui.calls

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.mycalllog.app.R
import com.mycalllog.app.data.CallRow
import com.mycalllog.app.data.DurBucket
import com.mycalllog.app.data.Filter
import com.mycalllog.app.data.Period
import com.mycalllog.app.data.PeriodKind
import com.mycalllog.app.data.TagEntity
import com.mycalllog.app.data.TypeGroup
import com.mycalllog.app.ui.Actions
import com.mycalllog.app.ui.BtnKind
import com.mycalllog.app.ui.Divider
import com.mycalllog.app.ui.Fmt
import com.mycalllog.app.ui.LIcon
import com.mycalllog.app.ui.MyLogButton
import com.mycalllog.app.ui.MyLogFilterChip
import com.mycalllog.app.ui.SectionTitle
import com.mycalllog.app.ui.theme.Brand
import com.mycalllog.app.ui.theme.LocalMyLog
import com.mycalllog.app.ui.theme.TypeScale
import com.mycalllog.app.ui.typeIcon
import kotlinx.coroutines.launch

@Composable
fun FilterSheet(vm: CallsViewModel, onDismiss: () -> Unit) {
    val c = LocalMyLog.current
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = false)
    var f by remember { mutableStateOf(vm.filter.value) }
    var sims by remember { mutableStateOf<List<String>>(emptyList()) }
    var countries by remember { mutableStateOf<List<Int>>(emptyList()) }
    var devices by remember { mutableStateOf<List<com.mycalllog.app.data.DeviceInfo>>(emptyList()) }
    var preview by remember { mutableStateOf<Totals?>(null) }
    var showRange by remember { mutableStateOf(false) }
    var saveDialog by remember { mutableStateOf(false) }
    var minTxt by remember { mutableStateOf(f.minDur?.let { (it / 60).toString() } ?: "") }
    var maxTxt by remember { mutableStateOf(f.maxDur?.let { (it / 60).toString() } ?: "") }
    var err by remember { mutableStateOf<String?>(null) }
    val tags by vm.tags.collectAsState()
    LaunchedEffect(Unit) { sims = vm.simKeys(); countries = vm.countries(); devices = vm.devices() }
    LaunchedEffect(f) { preview = vm.preview(f.copy(query = vm.query.value)) }

    fun <T> Set<T>.tog(v: T) = if (v in this) this - v else this + v

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, containerColor = c.background, dragHandle = null,
        shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("الفلاتر", style = TypeScale.title.copy(fontSize = TypeScale.title.fontSize * 0.8f), color = c.text, modifier = Modifier.weight(1f))
                TextButton({ f = Filter(); minTxt = ""; maxTxt = "" }) { Text("إعادة ضبط", color = c.gold, style = TypeScale.button) }
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                SectionTitle("الفترة")
                FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PeriodKind.values().forEach { k ->
                        MyLogFilterChip(if (k == PeriodKind.CUSTOM && f.period.kind == k && f.period.from != null)
                            "${Fmt.date(f.period.from!!)} – ${f.period.to?.let { Fmt.date(it - 1) } ?: "…"}" else k.ar,
                            f.period.kind == k) {
                            if (k == PeriodKind.CUSTOM) showRange = true else f = f.copy(period = Period(k))
                        }
                    }
                }
                SectionTitle("النوع")
                FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TypeGroup.values().forEach { t -> MyLogFilterChip(t.ar, t in f.types, typeIcon(t), c.type(t)) { f = f.copy(types = f.types.tog(t)) } }
                }
                if (sims.isNotEmpty()) {
                    SectionTitle("الخط")
                    FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        sims.forEach { s -> MyLogFilterChip(s.toIntOrNull()?.let { "SIM $it" } ?: s, s in f.sims) { f = f.copy(sims = f.sims.tog(s)) } }
                    }
                }
                SectionTitle("المدة")
                FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DurBucket.values().forEach { d -> MyLogFilterChip(d.ar, d in f.durations) { f = f.copy(durations = f.durations.tog(d)) } }
                }
                Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(minTxt, { minTxt = it.filter(Char::isDigit) }, label = { Text("من (دقيقة)") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(8.dp))
                    OutlinedTextField(maxTxt, { maxTxt = it.filter(Char::isDigit) }, label = { Text("إلى (دقيقة)") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                }
                LaunchedEffect(minTxt, maxTxt) {
                    val mn = minTxt.toLongOrNull()?.times(60); val mx = maxTxt.toLongOrNull()?.let { it * 60 + 59 }
                    err = if (mn != null && mx != null && mn > mx) "الحد الأدنى أكبر من الأعلى" else null
                    if (err == null) f = f.copy(minDur = mn, maxDur = mx)
                }
                err?.let { Text(it, color = c.error, style = TypeScale.small, modifier = Modifier.padding(horizontal = 16.dp)) }
                SectionTitle("حالة الحفظ في جهات الاتصال")
                FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MyLogFilterChip("محفوظ", f.saved == true) { f = f.copy(saved = if (f.saved == true) null else true) }
                    MyLogFilterChip("غير محفوظ", f.saved == false) { f = f.copy(saved = if (f.saved == false) null else false) }
                }
                if (!vm.contactsAllowed()) Text("يتطلب صلاحية جهات الاتصال لمعرفة المحفوظ", style = TypeScale.small, color = c.secondary, modifier = Modifier.padding(horizontal = 16.dp))
                if (countries.isNotEmpty()) {
                    SectionTitle("مفتاح الدولة (ليس موقعاً)")
                    FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        countries.forEach { cc -> MyLogFilterChip("+$cc", cc in f.countries) { f = f.copy(countries = f.countries.tog(cc)) } }
                    }
                }
                if (devices.size > 1) {
                    SectionTitle("الجهاز")
                    FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        devices.forEach { d -> MyLogFilterChip(d.label, d.deviceId in f.devices) { f = f.copy(devices = f.devices.tog(d.deviceId)) } }
                    }
                }
                if (tags.isNotEmpty()) {
                    SectionTitle("التصنيفات")
                    FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        tags.forEach { t -> MyLogFilterChip(t.name, t.id in f.tags, R.drawable.ic_tag, Color(t.color)) { f = f.copy(tags = f.tags.tog(t.id)) } }
                    }
                }
                SectionTitle("أخرى")
                FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MyLogFilterChip("بيانات مجهولة", f.onlyUnknownData) { f = f.copy(onlyUnknownData = !f.onlyUnknownData) }
                    MyLogFilterChip("مكررات محتملة", f.onlySuspect) { f = f.copy(onlySuspect = !f.onlySuspect) }
                }
                Spacer(Modifier.height(16.dp))
            }
            Divider()
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(preview?.let { "${it.count} مكالمة" } ?: "…", style = TypeScale.label, color = c.text)
                    Text(preview?.let { Fmt.total(it.duration) } ?: "", style = TypeScale.date, color = c.secondary)
                }
                MyLogButton("حفظ", kind = BtnKind.TERTIARY, icon = R.drawable.ic_bookmark) { saveDialog = true }
                Spacer(Modifier.width(8.dp))
                MyLogButton("تطبيق", enabled = err == null) { vm.setFilter(f.copy(query = "")); onDismiss() }
            }
        }
    }
    if (showRange) {
        val rs = rememberDateRangePickerState(f.period.from, f.period.to?.let { it - 1 })
        DatePickerDialog(onDismissRequest = { showRange = false }, confirmButton = {
            TextButton({
                val a = rs.selectedStartDateMillis; val b = rs.selectedEndDateMillis
                if (a != null) {
                    // picker returns UTC midnight; convert to local day bounds
                    val tz = java.util.TimeZone.getDefault()
                    val from = a - tz.getOffset(a); val to = (b ?: a) - tz.getOffset(b ?: a) + 24L * 3600_000
                    f = f.copy(period = Period(PeriodKind.CUSTOM, from, to))
                }
                showRange = false
            }) { Text("تم", color = c.gold) }
        }, dismissButton = { TextButton({ showRange = false }) { Text("إلغاء", color = c.secondary) } }) {
            DateRangePicker(rs, Modifier.heightIn(max = 520.dp), title = null, headline = null, showModeToggle = true)
        }
    }
    if (saveDialog) NameDialog("حفظ مجموعة الفلاتر", "الاسم", onDismiss = { saveDialog = false }) { name ->
        vm.setFilter(f); vm.saveFilter(name); saveDialog = false
    }
}

@Composable
fun NameDialog(title: String, label: String, initial: String = "", onDismiss: () -> Unit, onOk: (String) -> Unit) {
    val c = LocalMyLog.current
    var t by remember { mutableStateOf(initial) }
    AlertDialog(onDismissRequest = onDismiss, containerColor = c.background, shape = RoundedCornerShape(12.dp),
        title = { Text(title, style = TypeScale.name) },
        text = { OutlinedTextField(t, { t = it }, label = { Text(label) }, singleLine = true) },
        confirmButton = { TextButton({ if (t.isNotBlank()) onOk(t.trim()) }, enabled = t.isNotBlank()) { Text("حفظ", color = c.gold) } },
        dismissButton = { TextButton(onDismiss) { Text("إلغاء", color = c.secondary) } })
}

data class ActionTarget(val call: CallRow?, val norm: String, val raw: String, val name: String?)

@Composable
fun ActionSheet(
    t: ActionTarget, onDismiss: () -> Unit, onTimeSheet: () -> Unit, onStats: () -> Unit, onTag: () -> Unit,
    onExport: () -> Unit, onSelect: (() -> Unit)?, lookup: suspend () -> String?,
) {
    val c = LocalMyLog.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = c.background, shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 8.dp)) {
            Text(t.name ?: Names2.num(t), style = TypeScale.name, color = c.text, modifier = Modifier.padding(horizontal = 16.dp))
            if (t.name != null) Text(Names2.num(t), style = TypeScale.number, color = c.secondary, modifier = Modifier.padding(horizontal = 16.dp))
            t.call?.let { Text("${TypeGroup.of(it.type).ar} · ${Fmt.dateTime(it.date)} · ${Fmt.callDuration(it.type, it.duration)}", style = TypeScale.date, color = c.secondary, modifier = Modifier.padding(horizontal = 16.dp)) }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                QuickAction(R.drawable.ic_phone, "اتصال", Modifier.weight(1f)) { Actions.dial(ctx, t.raw.ifBlank { t.norm }); onDismiss() }
                QuickAction(R.drawable.ic_message_circle, "WhatsApp", Modifier.weight(1f)) { Actions.whatsapp(ctx, t.norm); onDismiss() }
                QuickAction(R.drawable.ic_timer, "Time Sheet", Modifier.weight(1f)) { onDismiss(); onTimeSheet() }
                QuickAction(R.drawable.ic_chart_column, "إحصائيات", Modifier.weight(1f)) { onDismiss(); onStats() }
            }
            Spacer(Modifier.height(8.dp)); Divider()
            SheetItem(R.drawable.ic_user_round, if (t.name != null) "عرض/تعديل جهة الاتصال" else "إضافة إلى جهات الاتصال") {
                scope.launch { val l = lookup(); if (l != null) Actions.openContact(ctx, l, t.raw) else Actions.addContact(ctx, t.raw.ifBlank { t.norm }); onDismiss() }
            }
            SheetItem(R.drawable.ic_copy, "نسخ الرقم") { Actions.copy(ctx, "number", t.raw.ifBlank { t.norm }); onDismiss() }
            t.call?.let { call -> SheetItem(R.drawable.ic_copy, "نسخ معلومات المكالمة") { Actions.copy(ctx, "call", info(t, call)); onDismiss() } }
            SheetItem(R.drawable.ic_share_2, "مشاركة") { Actions.share(ctx, t.call?.let { info(t, it) } ?: Names2.num(t)); onDismiss() }
            SheetItem(R.drawable.ic_tag, "تصنيف") { onDismiss(); onTag() }
            SheetItem(R.drawable.ic_file_output, "تصدير مكالمات هذا الرقم") { onDismiss(); onExport() }
            if (onSelect != null) SheetItem(R.drawable.ic_list_checks, "تحديد متعدد") { onDismiss(); onSelect() }
        }
    }
}

object Names2 { fun num(t: ActionTarget) = com.mycalllog.app.ui.Names.number(t.raw, t.norm) }

private fun info(t: ActionTarget, c: CallRow) =
    listOfNotNull(t.name, Names2.num(t), TypeGroup.of(c.type).ar, Fmt.dateTime(c.date), "المدة: " + Fmt.callDuration(c.type, c.duration),
        c.simLabel ?: c.simSlot?.let { "SIM $it" }).joinToString("\n")

@Composable
fun QuickAction(icon: Int, label: String, modifier: Modifier, onClick: () -> Unit) {
    val c = LocalMyLog.current
    Column(modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick).padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(c.surface), contentAlignment = Alignment.Center) { LIcon(icon, c.gold, 20.dp) }
        Spacer(Modifier.height(4.dp))
        Text(label, style = TypeScale.small, color = c.text, maxLines = 1)
    }
}

@Composable
fun SheetItem(icon: Int, label: String, onClick: () -> Unit) {
    val c = LocalMyLog.current
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(onClick = onClick).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        LIcon(icon, c.secondary, 20.dp); Spacer(Modifier.width(16.dp)); Text(label, style = TypeScale.body, color = c.text)
    }
}

val TagColors = listOf(0xFFB58B3A, 0xFF3568B8, 0xFF23865D, 0xFFD14343, 0xFF8E5BB5, 0xFFC07826, 0xFF2B9BA8, 0xFF777B82).map { it.toInt() }

/** Tag a number (all its calls) or specific calls. */
@Composable
fun TagDialog(vm: CallsViewModel, title: String, current: Set<Long>, onToggle: (Long, Boolean) -> Unit, onDismiss: () -> Unit) {
    val c = LocalMyLog.current
    val tags by vm.tags.collectAsState()
    var sel by remember { mutableStateOf(current) }
    var newName by remember { mutableStateOf("") }
    var newColor by remember { mutableStateOf(TagColors[0]) }
    AlertDialog(onDismissRequest = onDismiss, containerColor = c.background, shape = RoundedCornerShape(12.dp),
        title = { Text(title, style = TypeScale.name) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    tags.forEach { t ->
                        MyLogFilterChip(t.name, t.id in sel, R.drawable.ic_tag, Color(t.color)) {
                            val add = t.id !in sel; sel = if (add) sel + t.id else sel - t.id; onToggle(t.id, add)
                        }
                    }
                }
                if (tags.isEmpty()) Text("لا توجد تصنيفات بعد", style = TypeScale.small, color = c.secondary)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(newName, { newName = it }, label = { Text("تصنيف جديد") }, singleLine = true)
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TagColors.forEach { col ->
                        Box(Modifier.size(28.dp).clip(CircleShape).background(Color(col))
                            .then(if (col == newColor) Modifier.border(2.dp, c.text, CircleShape) else Modifier).clickable { newColor = col })
                    }
                }
            }
        },
        confirmButton = {
            TextButton({
                if (newName.isNotBlank()) vm.createTag(newName, newColor) { id -> sel = sel + id; onToggle(id, true); newName = "" } else onDismiss()
            }) { Text(if (newName.isNotBlank()) "إضافة" else "تم", color = c.gold) }
        })
}

