package com.mycalllog.app.ui.settings

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.biometric.BiometricManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.mycalllog.app.BuildConfig
import com.mycalllog.app.Density
import com.mycalllog.app.FontScale
import com.mycalllog.app.Prefs
import com.mycalllog.app.R
import com.mycalllog.app.SwipeAction
import com.mycalllog.app.ThemeMode
import com.mycalllog.app.archive.Archive
import com.mycalllog.app.archive.Health
import com.mycalllog.app.archive.HealthReport
import com.mycalllog.app.archive.HealthState
import com.mycalllog.app.data.AppDb
import com.mycalllog.app.data.Filter
import com.mycalllog.app.data.TagEntity
import com.mycalllog.app.ui.Actions
import com.mycalllog.app.ui.BtnKind
import com.mycalllog.app.ui.Card
import com.mycalllog.app.ui.Divider
import com.mycalllog.app.ui.Fmt
import com.mycalllog.app.ui.IconBtn
import com.mycalllog.app.ui.LIcon
import com.mycalllog.app.ui.MyLogButton
import com.mycalllog.app.ui.MyLogEmptyState
import com.mycalllog.app.ui.MyLogFilterChip
import com.mycalllog.app.ui.MyLogProgress
import com.mycalllog.app.ui.MyLogSearchBar
import com.mycalllog.app.ui.MyLogSettingRow
import com.mycalllog.app.ui.MyLogStatusIndicator
import com.mycalllog.app.ui.RootHeader
import com.mycalllog.app.ui.Routes
import com.mycalllog.app.ui.SectionTitle
import com.mycalllog.app.ui.Segmented
import com.mycalllog.app.ui.SubScreen
import com.mycalllog.app.ui.calls.NameDialog
import com.mycalllog.app.ui.calls.TagColors
import com.mycalllog.app.ui.calls.swipeIcon
import com.mycalllog.app.ui.theme.LocalMyLog
import com.mycalllog.app.ui.theme.TypeScale
import com.mycalllog.app.widget.CounterWidget
import com.mycalllog.app.widget.HealthWidget
import com.mycalllog.app.widget.QuickWidget
import com.mycalllog.app.widget.RecentWidget
import com.mycalllog.app.widget.TodayWidget
import com.mycalllog.app.widget.Widgets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class Entry(val title: String, val sub: String, val icon: Int, val route: String, val keywords: String = "")

@Composable
fun SettingsScreen(nav: NavHostController, health: HealthState) {
    val c = LocalMyLog.current
    val p = Prefs.get(LocalContext.current)
    var q by remember { mutableStateOf("") }
    var reset by remember { mutableStateOf(false) }
    val entries = listOf(
        Entry("المظهر والخط وكثافة العرض", "فاتح، داكن، AMOLED، حجم الخط", R.drawable.ic_palette, Routes.APPEARANCE, "ثيم theme dark لون"),
        Entry("الإجراءات السريعة والسحب والاهتزاز", "سحب يميناً ويساراً، الاهتزاز", R.drawable.ic_vibrate, Routes.ACTIONS, "swipe haptic"),
        Entry("تخصيص لوحة المعلومات", "البطاقات وترتيبها والفترة الافتراضية", R.drawable.ic_layout_dashboard, Routes.DASH_CFG, "dashboard"),
        Entry("التصنيفات", "إنشاء وتعديل وألوان", R.drawable.ic_tags, Routes.TAGS, "tags وسوم"),
        Entry("الفلاتر المحفوظة", "تطبيق وإعادة تسمية وحذف", R.drawable.ic_bookmark, Routes.FILTERS, "filters"),
        Entry("مسودات Time Sheet", "المسودات المحفوظة", R.drawable.ic_timer, Routes.DRAFTS, "timesheet"),
        Entry("الاستيراد وسجله", "CSV، XLSX، JSON، XML، أرشيف MyLog", R.drawable.ic_file_input, Routes.IMPORT, "import"),
        Entry("النسخ الاحتياطي والاستعادة", "مشفّر، مجدول، دمج عند الاستعادة", R.drawable.ic_database_backup, Routes.BACKUP, "backup restore"),
        Entry("مركز الصحة", "حالة المحرك والصلاحيات والفحوص", R.drawable.ic_shield_check, Routes.HEALTH, "health صحة"),
        Entry("الأمان والخصوصية", "قفل التطبيق، لقطات الشاشة", R.drawable.ic_lock, Routes.SECURITY, "lock security"),
        Entry("الويدجت", "أشكال الويدجت والخصوصية", R.drawable.ic_layers, Routes.WIDGETS, "widget"),
        Entry("اللغة والتفضيلات", "لغة التقارير", R.drawable.ic_languages, Routes.PREFS_LANG, "language english"),
        Entry("حول التطبيق", "الإصدار والتراخيص", R.drawable.ic_info, Routes.ABOUT, "about"),
    )
    val shown = if (q.isBlank()) entries else entries.filter { (it.title + it.sub + it.keywords).contains(q.trim(), true) }
    Column(Modifier.fillMaxSize()) {
        RootHeader("الإعدادات") { MyLogStatusIndicator(health) { nav.navigate(Routes.HEALTH) } }
        MyLogSearchBar(q, { q = it }, "ابحث في الإعدادات", Modifier.fillMaxWidth().padding(horizontal = 16.dp))
        Spacer(Modifier.height(8.dp))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            shown.forEach { e -> MyLogSettingRow(e.title, e.sub, e.icon) { nav.navigate(e.route) } }
            if (q.isBlank()) {
                Divider()
                MyLogSettingRow("إعادة ضبط التخصيص", "لا يحذف أي مكالمة", R.drawable.ic_rotate_ccw) { reset = true }
            }
        }
    }
    if (reset) AlertDialog(onDismissRequest = { reset = false }, containerColor = c.background,
        title = { Text("إعادة ضبط التخصيص؟", style = TypeScale.name) },
        text = { Text("يعيد المظهر والإجراءات ولوحة المعلومات للوضع الافتراضي. لا يمس الأرشيف أو التصنيفات أو الفلاتر المحفوظة.", style = TypeScale.body) },
        confirmButton = { TextButton({ p.resetCustomization(); reset = false }) { Text("إعادة ضبط", color = c.gold) } },
        dismissButton = { TextButton({ reset = false }) { Text("إلغاء", color = c.secondary) } })
}

@Composable
fun <E : Enum<E>> Options(title: String, values: List<E>, current: E, label: (E) -> String, onPick: (E) -> Unit) {
    SectionTitle(title)
    FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        values.forEach { v -> MyLogFilterChip(label(v), v == current) { onPick(v) } }
    }
}

@Composable
fun AppearanceScreen(onBack: () -> Unit) {
    val p = Prefs.get(LocalContext.current)
    val theme by p.theme.collectAsState(); val fs by p.fontScale.collectAsState(); val d by p.density.collectAsState()
    val rm by p.reduceMotion.collectAsState()
    SubScreen("المظهر", onBack) {
        Options("المظهر", ThemeMode.values().toList(), theme, { it.ar }) { p.set(p.theme, "theme", it) }
        Options("حجم الخط", FontScale.values().toList(), fs, { it.ar }) { p.set(p.fontScale, "fontScale", it) }
        Options("كثافة العرض", Density.values().toList(), d, { it.ar }) { p.set(p.density, "density", it) }
        Text("جميع الحقول الأساسية تظهر في كل الكثافات؛ يتغير الارتفاع وحجم الصورة فقط.", style = TypeScale.small,
            color = LocalMyLog.current.secondary, modifier = Modifier.padding(16.dp))
        MyLogSettingRow("تقليل الحركة", "إيقاف الحركات الانتقالية", checked = rm, onCheckedChange = { p.setBool(p.reduceMotion, "reduceMotion", it) })
    }
}

@Composable
fun ActionsSettingsScreen(onBack: () -> Unit) {
    val p = Prefs.get(LocalContext.current)
    val r by p.swipeRight.collectAsState(); val l by p.swipeLeft.collectAsState(); val h by p.haptics.collectAsState()
    SubScreen("الإجراءات السريعة", onBack) {
        Options("السحب يميناً", SwipeAction.values().toList(), r, { it.ar }) { p.set(p.swipeRight, "swipeRight", it) }
        Options("السحب يساراً", SwipeAction.values().toList(), l, { it.ar }) { p.set(p.swipeLeft, "swipeLeft", it) }
        Spacer(Modifier.height(8.dp))
        MyLogSettingRow("الاهتزاز", "للضغط المطول والتحديد وعتبة السحب. لا اهتزاز للأرشفة.", R.drawable.ic_vibrate, checked = h,
            onCheckedChange = { p.setBool(p.haptics, "haptics", it) })
        Text("الضغط المطول على أي مكالمة أو رقم يفتح: اتصال، WhatsApp، Time Sheet، إحصائيات الرقم، ثم بقية الإجراءات. لا يوجد حذف.",
            style = TypeScale.small, color = LocalMyLog.current.secondary, modifier = Modifier.padding(16.dp))
    }
}

val DASH_CARDS = linkedMapOf("HEALTH" to "صحة الأرشفة", "KPI" to "المؤشرات", "TYPES" to "توزيع الأنواع", "ACTIVITY" to "رسم النشاط",
    "RECENT" to "آخر خمس مكالمات", "TOP" to "الأكثر تواصلاً")

@Composable
fun DashboardConfigScreen(onBack: () -> Unit) {
    val c = LocalMyLog.current
    val p = Prefs.get(LocalContext.current)
    val cards by p.dashCards.collectAsState(); val period by p.dashPeriod.collectAsState()
    val enabled = cards.split(",").filter { it in DASH_CARDS }
    val order = enabled + DASH_CARDS.keys.filter { it !in enabled }
    fun save(l: List<String>) = p.setStr(p.dashCards, "dashCards", l.joinToString(","))
    SubScreen("تخصيص لوحة المعلومات", onBack) {
        SectionTitle("الفترة الافتراضية")
        Segmented(listOf("اليوم", "الأسبوع", "الشهر", "الكل"), listOf("TODAY", "WEEK", "MONTH", "ALL").indexOf(period).coerceAtLeast(0),
            Modifier.fillMaxWidth().padding(horizontal = 16.dp)) { p.setStr(p.dashPeriod, "dashPeriod", listOf("TODAY", "WEEK", "MONTH", "ALL")[it]) }
        SectionTitle("البطاقات وترتيبها")
        order.forEachIndexed { i, k ->
            val on = k in enabled
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(DASH_CARDS[k]!!, style = TypeScale.body, color = if (on) c.text else c.secondary, modifier = Modifier.weight(1f))
                if (on) {
                    IconBtn(R.drawable.ic_chevron_up, "أعلى", c.secondary, 20.dp) { val i2 = enabled.indexOf(k); if (i2 > 0) save(enabled.toMutableList().apply { add(i2 - 1, removeAt(i2)) }) }
                    IconBtn(R.drawable.ic_chevron_down, "أسفل", c.secondary, 20.dp) { val i2 = enabled.indexOf(k); if (i2 < enabled.size - 1) save(enabled.toMutableList().apply { add(i2 + 1, removeAt(i2)) }) }
                }
                androidx.compose.material3.Switch(on, { v -> save(if (v) enabled + k else enabled - k) },
                    colors = androidx.compose.material3.SwitchDefaults.colors(checkedTrackColor = c.gold))
            }
        }
        Spacer(Modifier.height(16.dp))
        MyLogButton("إعادة الضبط", Modifier.padding(horizontal = 16.dp), BtnKind.SECONDARY) { p.setStr(p.dashCards, "dashCards", Prefs.DEFAULT_CARDS); p.setStr(p.dashPeriod, "dashPeriod", "TODAY") }
    }
}

@Composable
fun TagsScreen(onBack: () -> Unit) {
    val c = LocalMyLog.current
    val ctx = LocalContext.current
    val db = remember { AppDb.get(ctx) }
    val tags by db.meta().tagsFlow().collectAsState(emptyList())
    val scope = rememberCoroutineScope()
    var edit by remember { mutableStateOf<TagEntity?>(null) }
    var create by remember { mutableStateOf(false) }
    var del by remember { mutableStateOf<TagEntity?>(null) }
    SubScreen("التصنيفات", onBack, actions = { IconBtn(R.drawable.ic_plus, "تصنيف جديد", c.gold) { create = true } }) {
        if (tags.isEmpty()) MyLogEmptyState(R.drawable.ic_tags, "لا توجد تصنيفات", "التصنيفات اختيارية: أنشئها هنا أو من الضغط المطول على مكالمة.")
        tags.forEach { t ->
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { edit = t }.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(14.dp).clip(CircleShape).background(Color(t.color)))
                Spacer(Modifier.width(12.dp))
                Text(t.name, style = TypeScale.body, color = c.text, modifier = Modifier.weight(1f))
                IconBtn(R.drawable.ic_trash_2, "إزالة التصنيف", c.secondary, 20.dp) { del = t }
            }
        }
    }
    if (create) NameDialog("تصنيف جديد", "الاسم", onDismiss = { create = false }) { n ->
        scope.launch(Dispatchers.IO) { db.meta().insertTag(TagEntity(name = n, color = TagColors[tags.size % TagColors.size])) }; create = false
    }
    edit?.let { t ->
        var name by remember(t) { mutableStateOf(t.name) }
        var color by remember(t) { mutableStateOf(t.color) }
        AlertDialog(onDismissRequest = { edit = null }, containerColor = c.background, title = { Text("تعديل التصنيف", style = TypeScale.name) },
            text = {
                Column {
                    androidx.compose.material3.OutlinedTextField(name, { name = it }, singleLine = true, label = { Text("الاسم") })
                    Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TagColors.forEach { col ->
                            Box(Modifier.size(28.dp).clip(CircleShape).background(Color(col)).then(if (col == color) Modifier.border(2.dp, c.text, CircleShape) else Modifier).clickable { color = col })
                        }
                    }
                }
            },
            confirmButton = { TextButton({ scope.launch(Dispatchers.IO) { db.meta().upsertTag(t.copy(name = name.trim(), color = color)) }; edit = null }) { Text("حفظ", color = c.gold) } },
            dismissButton = { TextButton({ edit = null }) { Text("إلغاء", color = c.secondary) } })
    }
    del?.let { t ->
        AlertDialog(onDismissRequest = { del = null }, containerColor = c.background, title = { Text("إزالة «${t.name}»؟", style = TypeScale.name) },
            text = { Text("تُزال التصنيفات فقط من المكالمات والأرقام. لا تُحذف أي مكالمة.", style = TypeScale.body) },
            confirmButton = { TextButton({ scope.launch(Dispatchers.IO) { db.runInTransaction { db.meta().deleteCallTagsOf(t.id); db.meta().deleteNumberTagsOf(t.id); db.meta().deleteTagRow(t.id) } }; del = null }) { Text("إزالة", color = c.error) } },
            dismissButton = { TextButton({ del = null }) { Text("إلغاء", color = c.secondary) } })
    }
}

@Composable
fun SavedFiltersScreen(onBack: () -> Unit, onApply: (Filter) -> Unit) {
    val c = LocalMyLog.current
    val ctx = LocalContext.current
    val db = remember { AppDb.get(ctx) }
    val list by db.meta().filtersFlow().collectAsState(emptyList())
    val scope = rememberCoroutineScope()
    var rename by remember { mutableStateOf<com.mycalllog.app.data.SavedFilter?>(null) }
    SubScreen("الفلاتر المحفوظة", onBack) {
        if (list.isEmpty()) MyLogEmptyState(R.drawable.ic_bookmark, "لا توجد فلاتر محفوظة", "احفظ مجموعة من لوحة الفلاتر في السجل.")
        list.forEach { s ->
            val f = Filter.fromJson(s.json)
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { onApply(f) }.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(s.name, style = TypeScale.body, color = c.text)
                    Text("${f.activeCount()} فلتر · ${f.period.kind.ar}", style = TypeScale.small, color = c.secondary)
                }
                IconBtn(R.drawable.ic_pencil, "إعادة تسمية", c.secondary, 20.dp) { rename = s }
                IconBtn(R.drawable.ic_trash_2, "حذف الفلتر", c.secondary, 20.dp) { scope.launch(Dispatchers.IO) { db.meta().deleteFilter(s.id) } }
            }
        }
    }
    rename?.let { s -> NameDialog("إعادة تسمية", "الاسم", s.name, { rename = null }) { n -> scope.launch(Dispatchers.IO) { db.meta().upsertFilter(s.copy(name = n)) }; rename = null } }
}

@Composable
fun DraftsScreen(onBack: () -> Unit, onOpen: (String, Long) -> Unit) {
    val c = LocalMyLog.current
    val ctx = LocalContext.current
    val db = remember { AppDb.get(ctx) }
    val list by db.meta().draftsFlow().collectAsState(emptyList())
    val scope = rememberCoroutineScope()
    SubScreen("مسودات Time Sheet", onBack) {
        if (list.isEmpty()) MyLogEmptyState(R.drawable.ic_timer, "لا توجد مسودات", "افتح Time Sheet من الضغط المطول على مكالمة واحفظه كمسودة.")
        list.forEach { d ->
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { onOpen(d.normNumber, d.id) }.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(d.title, style = TypeScale.body, color = c.text)
                    Text("${d.selectedIds.split(",").count { it.isNotBlank() }} مكالمة · ${Fmt.dateTime(d.updatedAt)}", style = TypeScale.small, color = c.secondary)
                }
                IconBtn(R.drawable.ic_trash_2, "حذف المسودة", c.secondary, 20.dp) { scope.launch(Dispatchers.IO) { db.meta().deleteDraft(d.id) } }
            }
        }
    }
}

@Composable
fun ImportHistoryScreen(onBack: () -> Unit) {
    val c = LocalMyLog.current
    val ctx = LocalContext.current
    val list by remember { AppDb.get(ctx).meta().importsFlow() }.collectAsState(emptyList())
    SubScreen("سجل الاستيراد", onBack) {
        if (list.isEmpty()) MyLogEmptyState(R.drawable.ic_history, "لا توجد عمليات استيراد")
        list.forEach { r ->
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                Text("${r.source}${r.fileName?.let { " · $it" } ?: ""}", style = TypeScale.body, color = c.text)
                Text("${Fmt.dateTime(r.time)} · ${r.status}", style = TypeScale.small, color = if (r.status.startsWith("OK")) c.secondary else c.warning)
                Text("المكتشف ${r.found} · أُضيف ${r.added} · مكرر ${r.duplicates} · مشكوك ${r.suspect} · غير صالح ${r.invalid}", style = TypeScale.small, color = c.secondary)
            }
            Divider()
        }
    }
}

@Composable
fun HealthScreen(onBack: () -> Unit) {
    val c = LocalMyLog.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var report by remember { mutableStateOf<HealthReport?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }
    var msg by remember { mutableStateOf<String?>(null) }
    suspend fun refresh(integrity: Boolean) { report = withContext(Dispatchers.IO) { Health.report(ctx, integrity) } }
    LaunchedEffect(Unit) { refresh(true) }
    val workInfo by Archive.nowFlow(ctx).collectAsState(emptyList())
    val running = workInfo.any { !it.state.isFinished }
    LaunchedEffect(running) { if (!running) refresh(false) }
    val perms = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()) {
        scope.launch { Archive.now(ctx, full = true, delaySec = 0); refresh(false) }
    }
    SubScreen("مركز الصحة", onBack) {
        val r = report
        if (r == null) { MyLogProgress(null, "جارٍ الفحص…"); return@SubScreen }
        val (col, icon) = when (r.state) { HealthState.OK -> c.success to R.drawable.ic_shield_check; HealthState.WARN -> c.warning to R.drawable.ic_shield_alert; HealthState.STOPPED -> c.error to R.drawable.ic_shield_x }
        Card(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LIcon(icon, col, 32.dp); Spacer(Modifier.width(12.dp))
                Column { Text(if (running) "جارٍ الفحص الشامل…" else r.summary, style = TypeScale.name, color = c.text); Text("${r.archived} مكالمة مؤرشفة" + if (r.suspect > 0) " · ${r.suspect} مكرر محتمل للمراجعة" else "", style = TypeScale.small, color = c.secondary) }
            }
        }
        r.checks.forEach { ch ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                LIcon(when (ch.ok) { true -> R.drawable.ic_circle_check; false -> R.drawable.ic_circle_alert; null -> R.drawable.ic_info },
                    when (ch.ok) { true -> c.success; false -> c.error; null -> c.secondary }, 20.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) { Text(ch.title, style = TypeScale.body, color = c.text); Text(ch.detail, style = TypeScale.small, color = c.secondary) }
                when (ch.fix) {
                    "PERM_CALLLOG", "PERM_PHONE", "PERM_CONTACTS" -> TextButton({
                        perms.launch(arrayOf(android.Manifest.permission.READ_CALL_LOG, android.Manifest.permission.READ_PHONE_STATE, android.Manifest.permission.READ_CONTACTS))
                    }) { Text("منح", color = c.gold) }
                    "BATTERY" -> TextButton({ runCatching { ctx.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}"))) } }) { Text("سماح", color = c.gold) }
                    "REPAIR" -> TextButton({ scope.launch { busy = "إصلاح"; msg = withContext(Dispatchers.IO) { Health.repair(ctx) }; busy = null; refresh(true) } }) { Text("إصلاح", color = c.gold) }
                    else -> {}
                }
            }
        }
        busy?.let { MyLogProgress(null, it) }
        msg?.let { Text(it, style = TypeScale.small, color = c.text, modifier = Modifier.padding(16.dp)) }
        Divider()
        MyLogSettingRow("فحص كامل وإعادة مطابقة", "يقارن سجل الهاتف المتاح بالأرشيف ويضيف الناقص", R.drawable.ic_refresh_cw) {
            Archive.now(ctx, full = true, delaySec = 0); scope.launch { refresh(true) }
        }
        MyLogSettingRow("إصلاح قاعدة البيانات", "إعادة بناء الفهارس والتحقق من السلامة", R.drawable.ic_hard_drive_download) {
            scope.launch { busy = "إصلاح"; msg = withContext(Dispatchers.IO) { Health.repair(ctx) }; busy = null; refresh(true) }
        }
        MyLogSettingRow("فتح إعدادات Android للتطبيق", "الصلاحيات، البطارية، التشغيل التلقائي", R.drawable.ic_settings) {
            runCatching { ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))) }
        }
        MyLogSettingRow("تصدير التشخيص", "بدون أسماء أو أرقام", R.drawable.ic_file_output) {
            scope.launch {
                val text = withContext(Dispatchers.IO) { Health.diagnostics(ctx) }
                val f = java.io.File(ctx.cacheDir, "exports").apply { mkdirs() }.let { java.io.File(it, "mylog-diagnostics.txt") }
                f.writeText(text)
                Actions.shareFile(ctx, androidx.core.content.FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f), "text/plain")
            }
        }
        val legacy = Prefs.get(ctx).legacyNote
        if (legacy.isNotEmpty()) Text(legacy, style = TypeScale.small, color = c.secondary, modifier = Modifier.padding(16.dp))
        Text("الاكتمال يخص ما هو متاح في سجل الهاتف؛ المكالمات التي حُذفت من الهاتف قبل التقاطها لا يمكن استردادها.",
            style = TypeScale.small, color = c.secondary, modifier = Modifier.padding(16.dp))
    }
}

@Composable
fun SecurityScreen(onBack: () -> Unit) {
    val c = LocalMyLog.current
    val ctx = LocalContext.current
    val p = Prefs.get(ctx)
    val lock by p.appLock.collectAsState(); val secure by p.secureScreen.collectAsState(); val wh by p.widgetHide.collectAsState()
    val can = remember { BiometricManager.from(ctx).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL) == BiometricManager.BIOMETRIC_SUCCESS }
    SubScreen("الأمان والخصوصية", onBack) {
        MyLogSettingRow("قفل التطبيق", if (can) "بالبصمة أو قفل الجهاز عند الفتح وبعد 30 ثانية في الخلفية" else "يتطلب تفعيل قفل للشاشة على الجهاز",
            R.drawable.ic_fingerprint, checked = lock && can, onCheckedChange = { if (can) { p.setBool(p.appLock, "appLock", it); Widgets.updateAll(ctx) } })
        MyLogSettingRow("منع لقطات الشاشة", "يخفي محتوى التطبيق في لقطات الشاشة وقائمة التطبيقات الأخيرة", R.drawable.ic_eye_off,
            checked = secure, onCheckedChange = { p.setBool(p.secureScreen, "secureScreen", it) })
        MyLogSettingRow("إخفاء الأسماء والأرقام في الويدجت", "يُطبق تلقائياً أيضاً عند تفعيل قفل التطبيق", R.drawable.ic_layers,
            checked = wh || lock, onCheckedChange = { p.setBool(p.widgetHide, "widgetHide", it); Widgets.updateAll(ctx) })
        Text("البيانات محفوظة محلياً على جهازك فقط، بلا حساب أو خادم. النسخ الاحتياطية مشفرة بكلمة مرور. التشخيص المُصدّر لا يحوي أسماء أو أرقاماً.",
            style = TypeScale.small, color = c.secondary, modifier = Modifier.padding(16.dp))
    }
}

@Composable
fun WidgetsScreen(onBack: () -> Unit) {
    val c = LocalMyLog.current
    val ctx = LocalContext.current
    val p = Prefs.get(ctx)
    val wh by p.widgetHide.collectAsState()
    val m = AppWidgetManager.getInstance(ctx)
    val list = listOf(
        Triple("آخر المكالمات", "4×3", RecentWidget::class.java), Triple("ملخص اليوم", "4×2", TodayWidget::class.java),
        Triple("صحة الأرشفة", "4×1", HealthWidget::class.java), Triple("وصول سريع", "4×1", QuickWidget::class.java),
        Triple("عداد الأرشيف", "2×2", CounterWidget::class.java),
    )
    SubScreen("الويدجت", onBack) {
        list.forEach { (name, size, cls) ->
            val count = m.getAppWidgetIds(ComponentName(ctx, cls)).size
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(name, style = TypeScale.body, color = c.text)
                    Text("$size" + if (count > 0) " · مضاف ($count)" else "", style = TypeScale.small, color = c.secondary)
                }
                if (m.isRequestPinAppWidgetSupported) TextButton({ m.requestPinAppWidget(ComponentName(ctx, cls), null, null) }) { Text("إضافة", color = c.gold) }
            }
        }
        Divider()
        MyLogSettingRow("إخفاء الأسماء والأرقام", null, R.drawable.ic_eye_off, checked = wh, onCheckedChange = { p.setBool(p.widgetHide, "widgetHide", it); Widgets.updateAll(ctx) })
        Text("يتبع الويدجت مظهر التطبيق، ويُحدَّث بعد كل أرشفة دون خدمة دائمة. الأحجام الفعلية تعتمد على الشاشة الرئيسية.",
            style = TypeScale.small, color = c.secondary, modifier = Modifier.padding(16.dp))
    }
}

@Composable
fun LanguageScreen(onBack: () -> Unit) {
    val c = LocalMyLog.current
    val p = Prefs.get(LocalContext.current)
    val lang by p.reportLang.collectAsState()
    SubScreen("اللغة والتفضيلات", onBack) {
        SectionTitle("لغة التقارير والتصدير الافتراضية")
        Segmented(listOf("العربية", "English"), if (lang == "en") 1 else 0, Modifier.fillMaxWidth().padding(horizontal = 16.dp)) { p.setStr(p.reportLang, "reportLang", if (it == 1) "en" else "ar") }
        Text("واجهة التطبيق حالياً بالعربية (من اليمين لليسار). التقارير تدعم العربية والإنجليزية.", style = TypeScale.small, color = c.secondary, modifier = Modifier.padding(16.dp))
    }
}

@Composable
fun AboutScreen(onBack: () -> Unit) {
    val c = LocalMyLog.current
    val ctx = LocalContext.current
    val count by remember { AppDb.get(ctx).calls().countFlow() }.collectAsState(0)
    SubScreen("حول التطبيق", onBack) {
        Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.clip(RoundedCornerShape(16.dp)).background(Color.White).padding(12.dp)) {
                Image(painterResource(R.drawable.logo_full), "MyLog", Modifier.size(110.dp, 122.dp))
            }
            Spacer(Modifier.height(12.dp))
            Text("MyLog — سجلّي", style = TypeScale.name, color = c.text)
            Text("الإصدار ${BuildConfig.VERSION_NAME}", style = TypeScale.small, color = c.secondary)
            Text("$count مكالمة مؤرشفة", style = TypeScale.small, color = c.secondary)
        }
        Text("أرشفة دائمة لمكالماتك الخلوية الفعلية، محلياً وبلا سقف. لا حذف ولا تعديل ولا إدخال يدوي. لا تسجيل صوتي ولا حساب ولا خادم.",
            style = TypeScale.body, color = c.text, modifier = Modifier.padding(16.dp))
        SectionTitle("التراخيص")
        listOf("IBM Plex Sans Arabic — SIL OFL 1.1", "Inter — SIL OFL 1.1", "Lucide Icons — ISC", "libphonenumber — Apache 2.0", "AndroidX / Jetpack Compose — Apache 2.0")
            .forEach { Text(it, style = TypeScale.small, color = c.secondary, modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)) }
        Spacer(Modifier.height(24.dp))
    }
}
