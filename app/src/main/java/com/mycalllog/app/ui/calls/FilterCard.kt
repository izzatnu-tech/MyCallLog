package com.mycalllog.app.ui.calls

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mycalllog.app.R
import com.mycalllog.app.data.DurBucket
import com.mycalllog.app.data.Filter
import com.mycalllog.app.data.Period
import com.mycalllog.app.data.PeriodKind
import com.mycalllog.app.data.TypeGroup
import com.mycalllog.app.ui.Fmt
import com.mycalllog.app.ui.LIcon
import com.mycalllog.app.ui.home.D
import com.mycalllog.app.ui.home.glass
import com.mycalllog.app.ui.theme.Inter
import com.mycalllog.app.ui.theme.LocalMyLog
import com.mycalllog.app.ui.theme.Plex
import com.mycalllog.app.ui.typeIcon
import java.time.LocalDate
import java.time.ZoneId

private enum class FPage { MAIN, PERIOD, DURATION }

@Composable
private fun FTile(label: String, selected: Boolean, modifier: Modifier = Modifier, icon: Int? = null, tint: Color? = null, onClick: () -> Unit) {
    val c = LocalMyLog.current
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier.height(40.dp).clip(shape)
            .background(if (selected) c.gold.copy(alpha = 0.12f) else D.Fill)
            .then(if (selected) Modifier.border(1.5.dp, c.gold, shape) else Modifier)
            .clickable(onClick = onClick).padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) { LIcon(icon, tint ?: c.text, 15.dp); Spacer(Modifier.width(5.dp)) }
        Text(label, fontFamily = Plex, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium, fontSize = 13.5.sp,
            color = if (selected) c.gold else c.text, maxLines = 1)
    }
}

@Composable
private fun TileGrid(items: List<@Composable (Modifier) -> Unit>, perRow: Int = 3) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.chunked(perRow).forEach { rowItems ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rowItems.forEach { it(Modifier.weight(1f)) }
                repeat(perRow - rowItems.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun Sect(title: String) {
    val c = LocalMyLog.current
    Text(title, fontFamily = Plex, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = c.secondary, modifier = Modifier.padding(top = 14.dp, bottom = 8.dp))
}

@Composable
private fun CardBottom(onClear: () -> Unit, onOk: () -> Unit, extra: @Composable () -> Unit = {}) {
    val c = LocalMyLog.current
    Box(Modifier.fillMaxWidth().height(1.dp).background(D.Sep))
    Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(46.dp).clip(CircleShape).background(D.Fill).clickable(onClick = onOk), contentAlignment = Alignment.Center) {
            LIcon(R.drawable.ic_check, Color(0xFF111113), 24.dp, "موافق")
        }
        Spacer(Modifier.weight(1f))
        extra()
        Text("مسح الكل", fontFamily = Plex, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = c.error,
            modifier = Modifier.clip(RoundedCornerShape(20.dp)).clickable(onClick = onClear).padding(horizontal = 12.dp, vertical = 10.dp))
    }
}

/** Floating translucent filter card (main / custom period / custom duration), per the approved design. */
@Composable
fun FilterCard(vm: CallsViewModel, onDismiss: () -> Unit) {
    val c = LocalMyLog.current
    var f by remember { mutableStateOf(vm.filter.value) }
    var page by remember { mutableStateOf(FPage.MAIN) }
    var sims by remember { mutableStateOf<List<String>>(emptyList()) }
    var countries by remember { mutableStateOf<List<Int>>(emptyList()) }
    var devices by remember { mutableStateOf<List<com.mycalllog.app.data.DeviceInfo>>(emptyList()) }
    var saveDialog by remember { mutableStateOf(false) }
    val tags by vm.tags.collectAsState()
    LaunchedEffect(Unit) { sims = vm.simKeys(); countries = vm.countries(); devices = vm.devices() }
    fun <T> Set<T>.tog(v: T) = if (v in this) this - v else this + v

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss), contentAlignment = Alignment.Center) {
            Column(
                Modifier.padding(horizontal = 30.dp).fillMaxWidth().heightIn(max = 640.dp).glass(RoundedCornerShape(28.dp), 18)
                    .background(Color(0x66FFFFFF)).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
            ) {
                when (page) {
                    FPage.MAIN -> {
                        Text("التصفية", fontFamily = Plex, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = c.text, textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(top = 16.dp))
                        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                            Sect("النوع")
                            TileGrid(TypeGroup.values().map { t -> { m: Modifier -> FTile(t.ar, t in f.types, m, typeIcon(t), c.type(t)) { f = f.copy(types = f.types.tog(t)) } } })
                            Sect("الفترة")
                            val customLabel = if (f.period.kind == PeriodKind.CUSTOM && f.period.from != null) "${Fmt.date(f.period.from!!)}" else "فترة محددة"
                            TileGrid(PeriodKind.values().map { k -> { m: Modifier ->
                                FTile(if (k == PeriodKind.CUSTOM) customLabel else k.ar, f.period.kind == k, m) {
                                    if (k == PeriodKind.CUSTOM) page = FPage.PERIOD else f = f.copy(period = if (f.period.kind == k) Period(PeriodKind.ALL) else Period(k))
                                }
                            } })
                            Sect("المدة")
                            val customDur = f.minDur != null || f.maxDur != null
                            TileGrid(DurBucket.values().map { d -> { m: Modifier -> FTile(d.ar, d in f.durations, m) { f = f.copy(durations = f.durations.tog(d)) } } } +
                                listOf { m: Modifier -> FTile("مدة محددة", customDur, m) { page = FPage.DURATION } })
                            if (sims.isNotEmpty()) {
                                Sect("الخط")
                                TileGrid(sims.map { s -> { m: Modifier -> FTile(s.toIntOrNull()?.let { "SIM $it" } ?: s, s in f.sims, m) { f = f.copy(sims = f.sims.tog(s)) } } })
                            }
                            Sect("الأرقام")
                            TileGrid(listOf(
                                { m: Modifier -> FTile("محفوظ", f.saved == true, m) { f = f.copy(saved = if (f.saved == true) null else true) } },
                                { m: Modifier -> FTile("غير محفوظ", f.saved == false, m) { f = f.copy(saved = if (f.saved == false) null else false) } },
                                { m: Modifier -> FTile("مكررات محتملة", f.onlySuspect, m) { f = f.copy(onlySuspect = !f.onlySuspect) } },
                            ) + countries.map { cc -> { m: Modifier -> FTile("+$cc", cc in f.countries, m) { f = f.copy(countries = f.countries.tog(cc)) } } })
                            if (devices.size > 1) {
                                Sect("الجهاز")
                                TileGrid(devices.map { d -> { m: Modifier -> FTile(d.label, d.deviceId in f.devices, m) { f = f.copy(devices = f.devices.tog(d.deviceId)) } } }, 2)
                            }
                            if (tags.isNotEmpty()) {
                                Sect("التصنيفات")
                                TileGrid(tags.map { t -> { m: Modifier -> FTile(t.name, t.id in f.tags, m, R.drawable.ic_tag, Color(t.color)) { f = f.copy(tags = f.tags.tog(t.id)) } } })
                            }
                            Spacer(Modifier.height(14.dp))
                        }
                        CardBottom(onClear = { f = Filter() }, onOk = { vm.setFilter(f.copy(query = "")); onDismiss() }) {
                            Text("حفظ", fontFamily = Plex, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = c.gold,
                                modifier = Modifier.clip(RoundedCornerShape(20.dp)).clickable { saveDialog = true }.padding(horizontal = 12.dp, vertical = 10.dp))
                        }
                    }
                    FPage.PERIOD -> PeriodPage(f.period, { p -> f = f.copy(period = p) }, onBack = { page = FPage.MAIN })
                    FPage.DURATION -> DurationPage(f.minDur, f.maxDur, { a, b -> f = f.copy(minDur = a, maxDur = b) }, onBack = { page = FPage.MAIN })
                }
            }
        }
    }
    if (saveDialog) NameDialog("حفظ مجموعة الفلاتر", "الاسم", onDismiss = { saveDialog = false }) { name -> vm.setFilter(f); vm.saveFilter(name); saveDialog = false }
}

private val MONTHS = listOf("يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو", "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر")
private val DAYS = listOf("أحد", "إثنين", "ثلاثاء", "أربعاء", "خميس", "جمعة", "سبت")

private fun LocalDate.toMillis() = atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
private fun Long.toLocalDate() = java.time.Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()).toLocalDate()
private fun LocalDate.fmt() = "%02d/%02d/%04d".format(dayOfMonth, monthValue, year)

@Composable
private fun PeriodPage(period: Period, onChange: (Period) -> Unit, onBack: () -> Unit) {
    val c = LocalMyLog.current
    var from by remember { mutableStateOf(period.from?.takeIf { period.kind == PeriodKind.CUSTOM }?.toLocalDate()) }
    var to by remember { mutableStateOf(period.to?.takeIf { period.kind == PeriodKind.CUSTOM }?.let { (it - 1).toLocalDate() }) }
    var month by remember { mutableStateOf((from ?: LocalDate.now()).withDayOfMonth(1)) }
    fun commit() { onChange(from?.let { Period(PeriodKind.CUSTOM, it.toMillis(), (to ?: it).plusDays(1).toMillis()) } ?: Period(PeriodKind.ALL)) }

    Text("فترة محددة", fontFamily = Plex, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = c.text, textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(top = 16.dp))
    Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DateField("من", from?.fmt() ?: "--/--/----", to == null || from == null, Modifier.weight(1f))
            DateField("إلى", to?.fmt() ?: "--/--/----", from != null && to == null && false, Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(30.dp).clip(CircleShape).background(D.Fill).clickable { month = month.minusMonths(1) }, contentAlignment = Alignment.Center) { LIcon(R.drawable.ic_chevron_right, c.text, 16.dp) }
            Text("${MONTHS[month.monthValue - 1]} ${month.year}", fontFamily = Plex, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = c.text,
                textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            Box(Modifier.size(30.dp).clip(CircleShape).background(D.Fill).clickable { month = month.plusMonths(1) }, contentAlignment = Alignment.Center) { LIcon(R.drawable.ic_chevron_left, c.text, 16.dp) }
        }
        Row { DAYS.forEach { Text(it, fontFamily = Plex, fontSize = 12.sp, color = c.secondary, textAlign = TextAlign.Center, maxLines = 1, modifier = Modifier.weight(1f).height(30.dp).padding(top = 6.dp)) } }
        val offset = month.dayOfWeek.value % 7   // Sunday = 0
        val total = offset + month.lengthOfMonth()
        for (w in 0 until (total + 6) / 7) {
            Row {
                for (d in 0 until 7) {
                    val n = w * 7 + d - offset + 1
                    if (n < 1 || n > month.lengthOfMonth()) { Spacer(Modifier.weight(1f).height(38.dp)); continue }
                    val date = month.withDayOfMonth(n)
                    val isEdge = date == from || date == to
                    val inRange = from != null && to != null && date > from && date < to
                    Box(Modifier.weight(1f).height(38.dp).background(if (inRange) c.gold.copy(alpha = 0.15f) else Color.Transparent)
                        .clickable {
                            if (from == null || to != null) { from = date; to = null }
                            else if (date < from) { to = from; from = date } else to = date
                            commit()
                        }, contentAlignment = Alignment.Center) {
                        Box(Modifier.size(38.dp).clip(CircleShape).background(if (isEdge) c.gold else Color.Transparent), contentAlignment = Alignment.Center) {
                            Text("$n", fontFamily = Inter, fontWeight = if (isEdge) FontWeight.Bold else FontWeight.Normal, fontSize = 15.sp, color = if (isEdge) Color.White else c.text)
                        }
                    }
                }
            }
        }
    }
    CardBottom(onClear = { from = null; to = null; onChange(Period(PeriodKind.ALL)) }, onOk = { commit(); onBack() })
}

@Composable
private fun DateField(label: String, value: String, active: Boolean, modifier: Modifier) {
    val c = LocalMyLog.current
    val shape = RoundedCornerShape(16.dp)
    Column(modifier.clip(shape).background(if (active) c.gold.copy(alpha = 0.10f) else D.Fill).then(if (active) Modifier.border(1.5.dp, c.gold, shape) else Modifier).padding(horizontal = 14.dp, vertical = 9.dp)) {
        Text(label, fontFamily = Plex, fontSize = 11.5.sp, color = c.secondary)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Text(value, fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = c.text, modifier = Modifier.padding(top = 1.dp))
        }
    }
}

@Composable
private fun DurationPage(minDur: Long?, maxDur: Long?, onChange: (Long?, Long?) -> Unit, onBack: () -> Unit) {
    val c = LocalMyLog.current
    var mn by remember { mutableStateOf(minDur ?: 0L) }
    var mx by remember { mutableStateOf(maxDur ?: 0L) }
    fun commit() = onChange(mn.takeIf { it > 0 }, mx.takeIf { it > 0 })
    Text("مدة محددة", fontFamily = Plex, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = c.text, textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 4.dp))
    Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        HmsGroup("من (الحد الأدنى)", mn) { mn = it; commit() }
        HmsGroup("إلى (الحد الأقصى)", mx) { mx = it; commit() }
    }
    Spacer(Modifier.height(8.dp))
    CardBottom(onClear = { mn = 0; mx = 0; onChange(null, null) }, onOk = { commit(); onBack() })
}

@Composable
private fun HmsGroup(title: String, total: Long, onChange: (Long) -> Unit) {
    val c = LocalMyLog.current
    val h = total / 3600; val m = (total % 3600) / 60; val s = total % 60
    Column {
        Text(title, fontFamily = Plex, fontWeight = FontWeight.Medium, fontSize = 13.sp, color = c.secondary, modifier = Modifier.padding(bottom = 8.dp))
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                HmsBox(h, "ساعة", 99, Modifier.weight(1f)) { onChange(it * 3600 + m * 60 + s) }
                Text(":", fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = c.secondary, modifier = Modifier.padding(top = 14.dp))
                HmsBox(m, "دقيقة", 59, Modifier.weight(1f)) { onChange(h * 3600 + it * 60 + s) }
                Text(":", fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = c.secondary, modifier = Modifier.padding(top = 14.dp))
                HmsBox(s, "ثانية", 59, Modifier.weight(1f)) { onChange(h * 3600 + m * 60 + it) }
            }
        }
    }
}

@Composable
private fun HmsBox(value: Long, label: String, max: Int, modifier: Modifier, onChange: (Long) -> Unit) {
    val c = LocalMyLog.current
    var txt by remember(value) { mutableStateOf("%02d".format(value)) }
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(16.dp)
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().height(58.dp).clip(shape).background(if (focused) c.gold.copy(alpha = 0.10f) else D.Fill)
            .then(if (focused) Modifier.border(1.5.dp, c.gold, shape) else Modifier), contentAlignment = Alignment.Center) {
            BasicTextField(txt, { v ->
                val d = v.filter(Char::isDigit).takeLast(2)
                txt = d
                onChange((d.toIntOrNull() ?: 0).coerceAtMost(max).toLong())
            }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                textStyle = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 26.sp, color = c.text, textAlign = TextAlign.Center),
                cursorBrush = SolidColor(c.gold),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp).androidxFocus { focused = it })
        }
        Text(label, fontFamily = Plex, fontSize = 11.5.sp, color = c.secondary, modifier = Modifier.padding(top = 5.dp))
    }
}

private fun Modifier.androidxFocus(on: (Boolean) -> Unit) = this.then(Modifier.onFocusChanged { on(it.isFocused) })
