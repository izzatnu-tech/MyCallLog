package com.mycalllog.app.ui.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.mycalllog.app.R
import com.mycalllog.app.archive.ArchiveEngine
import com.mycalllog.app.data.AppDb
import com.mycalllog.app.data.Bucket
import com.mycalllog.app.data.Callback
import com.mycalllog.app.data.Filter
import com.mycalllog.app.data.Gap
import com.mycalllog.app.data.Gran
import com.mycalllog.app.data.NumberStat
import com.mycalllog.app.data.Period
import com.mycalllog.app.data.PeriodKind
import com.mycalllog.app.data.StatsRepo
import com.mycalllog.app.data.Summary
import com.mycalllog.app.data.TopBy
import com.mycalllog.app.data.TypeGroup
import com.mycalllog.app.ui.AppState
import com.mycalllog.app.ui.Card
import com.mycalllog.app.ui.Fmt
import com.mycalllog.app.ui.IconBtn
import com.mycalllog.app.ui.MyLogFilterChip
import com.mycalllog.app.ui.MyLogProgress
import com.mycalllog.app.ui.MyLogStatCard
import com.mycalllog.app.ui.Names
import com.mycalllog.app.ui.ReportKind
import com.mycalllog.app.ui.ReportRequest
import com.mycalllog.app.ui.ReportScope
import com.mycalllog.app.ui.RootHeader
import com.mycalllog.app.ui.Routes
import com.mycalllog.app.ui.Segmented
import com.mycalllog.app.ui.calls.CallsViewModel
import com.mycalllog.app.ui.goRoot
import com.mycalllog.app.ui.theme.LocalMyLog
import com.mycalllog.app.ui.theme.TypeScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Calendar

private val TABS = listOf("نظرة عامة", "الاتجاهات", "الأرقام", "الخطوط والأجهزة", "مفاتيح الدول", "المدد", "المقارنات")
private val PERIOD_OPTS = listOf(PeriodKind.TODAY, PeriodKind.D7, PeriodKind.THIS_MONTH, PeriodKind.LAST_MONTH, PeriodKind.THIS_YEAR, PeriodKind.ALL)

@Composable
fun StatsScreen(nav: NavHostController, callsVm: CallsViewModel) {
    val c = LocalMyLog.current
    val ctx = LocalContext.current
    var tab by remember { mutableIntStateOf(0) }
    var period by remember { mutableStateOf(PeriodKind.THIS_MONTH) }
    var useLogFilters by remember { mutableStateOf(false) }
    val logFilter by callsVm.filter.collectAsState()
    val archived by remember { AppDb.get(ctx).calls().countFlow() }.collectAsState(0)
    val base = (if (useLogFilters) logFilter.copy(query = "") else Filter()).copy(period = Period(period))
    val repo = remember { StatsRepo(ctx) }
    val contactsAllowed = remember { ArchiveEngine.hasContacts(ctx) }
    fun drill(f: Filter) { AppState.filterForCalls.value = f; nav.goRoot(Routes.CALLS) }
    fun title(n: NumberStat) = Names.current(n.name, n.lastName, contactsAllowed) ?: Names.number(n.raw, n.norm)

    Column(Modifier.fillMaxSize()) {
        RootHeader("الإحصائيات") {
            IconBtn(R.drawable.ic_file_output, "تصدير", c.text) {
                AppState.pendingReport.value = ReportRequest(ReportScope.FILTER, base, kind = if (tab == 6) ReportKind.COMPARE else ReportKind.STATS)
                nav.navigate(Routes.REPORT)
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PERIOD_OPTS.forEach { k -> MyLogFilterChip(k.ar, period == k) { period = k } }
            MyLogFilterChip("فلاتر السجل (${logFilter.activeCount()})", useLogFilters, R.drawable.ic_sliders_horizontal) { useLogFilters = !useLogFilters }
        }
        // underline tabs
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 8.dp)) {
            TABS.forEachIndexed { i, t ->
                Column(Modifier.clickable { tab = i }.padding(horizontal = 14.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(t, style = TypeScale.label, color = if (i == tab) c.gold else c.secondary)
                    Spacer(Modifier.height(6.dp))
                    androidx.compose.foundation.layout.Box(Modifier.width(32.dp).height(2.dp)
                        .background(if (i == tab) c.gold else androidx.compose.ui.graphics.Color.Transparent))
                }
            }
        }
        com.mycalllog.app.ui.Divider()
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when (tab) {
                0 -> Overview(repo, base, archived) { drill(it) }
                1 -> Trends(repo, base, archived) { drill(it) }
                2 -> People(repo, base, archived, ::title) { drill(it) }
                3 -> Lines(repo, base, archived)
                4 -> Countries(repo, base, archived) { cc -> drill(base.copy(countries = setOfNotNull(cc))) }
                5 -> Durations(repo, base, archived)
                6 -> Compare(repo, base, archived, ::title)
            }
        }
    }
}

@Composable
private fun <T> load(vararg keys: Any?, block: suspend () -> T): T? {
    var v by remember { mutableStateOf<T?>(null) }
    LaunchedEffect(*keys) { v = null; v = withContext(Dispatchers.IO) { block() } }
    return v
}


@Composable
private fun Overview(repo: StatsRepo, f: Filter, k: Int, drill: (Filter) -> Unit) {
    val c = LocalMyLog.current
    val s = load(f, k) { repo.summary(f) } ?: return MyLogProgress(null)
    val oneTime = load(f, k) { repo.countOneTime(f) }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        MyLogStatCard("المكالمات", "${s.count}", Modifier.weight(1f)) { drill(f) }
        MyLogStatCard("إجمالي المدة", Fmt.total(s.total), Modifier.weight(1f), sub = if (s.unknownDur > 0) "${s.unknownDur} مدة غير متاحة" else null)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        MyLogStatCard("متوسط المجابة", Fmt.clock(s.avgAnswered), Modifier.weight(1f), sub = "${s.answered} مجابة")
        MyLogStatCard("أرقام مختلفة", "${s.distinct}", Modifier.weight(1f), sub = oneTime?.let { "$it لمرة واحدة" })
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        MyLogStatCard("صادرة", Fmt.total(s.durOut), Modifier.weight(1f), sub = "${s.nOut} مكالمة") { drill(f.copy(types = setOf(TypeGroup.OUT))) }
        MyLogStatCard("واردة", Fmt.total(s.durIn), Modifier.weight(1f), sub = "${s.nIn} مكالمة") { drill(f.copy(types = setOf(TypeGroup.IN))) }
    }
    Card {
        Text("نسب الأنواع", style = TypeScale.groupHeader, color = c.secondary); Spacer(Modifier.height(8.dp))
        TypeBars(listOf(TypeGroup.IN to s.nIn, TypeGroup.OUT to s.nOut, TypeGroup.MISSED to s.nMissed, TypeGroup.REJECTED to s.nRejected,
            TypeGroup.BLOCKED to s.nBlocked, TypeGroup.OTHER to s.nOther)) { drill(f.copy(types = setOf(it))) }
    }
    val saved = load(f, k) { repo.bySaved(f) }
    if (!saved.isNullOrEmpty()) Card { Text("حالة الحفظ", style = TypeScale.groupHeader, color = c.secondary); BucketList(saved) }
    val tags = load(f, k) { repo.byTag(f) }
    if (!tags.isNullOrEmpty() && tags.any { it.key != "بدون تصنيف" }) Card { Text("التصنيفات", style = TypeScale.groupHeader, color = c.secondary); BucketList(tags) }
    if (s.count > 0) Text("الفترة المؤرشفة: ${Fmt.date(s.first)} – ${Fmt.date(s.last)}", style = TypeScale.small, color = c.secondary)
}

@Composable
fun BucketList(b: List<Bucket>) {
    RankList(b.map { Triple(it.key, "${it.count} · ${Fmt.total(it.duration)}", it.count) })
}

@Composable
private fun Trends(repo: StatsRepo, f: Filter, k: Int, drill: (Filter) -> Unit) {
    val c = LocalMyLog.current
    var g by remember { mutableIntStateOf(0) }
    var byDur by remember { mutableStateOf(false) }
    val gran = listOf(Gran.DAY, Gran.MONTH, Gran.YEAR)[g]
    val data = load(f, k, g) { repo.series(f, gran).let { if (gran == Gran.DAY) it.takeLast(62) else it } }
    Segmented(listOf("يومي", "شهري", "سنوي"), g, Modifier.fillMaxWidth()) { g = it }
    Segmented(listOf("العدد", "المدة"), if (byDur) 1 else 0, Modifier.fillMaxWidth()) { byDur = it == 1 }
    Card {
        if (data == null) MyLogProgress(null) else BarChart(data, byDur, 180.dp, label = { if (gran == Gran.DAY) it.takeLast(5) else it }) { b ->
            drill(f.copy(period = bucketPeriod(b.key, gran)))
        }
    }
    val hm = load(f, k) { repo.heatmap(f) }
    Card { Text("الخريطة الحرارية (اليوم × الساعة)", style = TypeScale.groupHeader, color = c.secondary); Spacer(Modifier.height(8.dp)); if (hm != null) Heatmap(hm) }
    val hours = load(f, k) { repo.series(f, Gran.HOUR) }
    Card { Text("حسب الساعة", style = TypeScale.groupHeader, color = c.secondary); if (hours != null) BarChart(hours, byDur, 120.dp) }
}

/** Period covering one bucket key (for drill-down). */
fun bucketPeriod(key: String, g: Gran): Period {
    val p = key.split("-").map { it.toIntOrNull() ?: 1 }
    val cal = Calendar.getInstance().apply { clear(); set(p[0], (p.getOrElse(1) { 1 }) - 1, p.getOrElse(2) { 1 }) }
    val from = cal.timeInMillis
    when (g) { Gran.DAY -> cal.add(Calendar.DAY_OF_MONTH, 1); Gran.MONTH -> cal.add(Calendar.MONTH, 1); else -> cal.add(Calendar.YEAR, 1) }
    return Period(PeriodKind.CUSTOM, from, cal.timeInMillis)
}

@Composable
private fun People(repo: StatsRepo, f: Filter, k: Int, title: (NumberStat) -> String, drill: (Filter) -> Unit) {
    val c = LocalMyLog.current
    var by by remember { mutableStateOf(TopBy.DURATION) }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TopBy.values().forEach { t -> MyLogFilterChip(t.ar, by == t) { by = t } }
    }
    val top = load(f, k, by) { repo.top(f, by, 15) }
    Card {
        if (top == null) MyLogProgress(null) else if (top.isEmpty()) Text("لا توجد بيانات", style = TypeScale.small, color = c.secondary)
        else RankList(top.map { Triple(title(it), if (by == TopBy.DURATION) Fmt.total(it.value) else "${it.value}", it.value) }) { i -> drill(f.copy(numbers = setOf(top[i].norm))) }
    }
    val fresh = load(f, k) { repo.newNumbers(f, 20) }
    if (f.period.kind != PeriodKind.ALL) Card {
        Text("أرقام جديدة في الفترة (${fresh?.size ?: "…"})", style = TypeScale.groupHeader, color = c.secondary)
        fresh?.forEach { n -> Text("${title(n)} · ${n.count} مكالمة", style = TypeScale.body, color = c.text, modifier = Modifier.fillMaxWidth().clickable { drill(Filter(numbers = setOf(n.norm))) }.padding(vertical = 6.dp)) }
    }
    val lapsed = load(f, k) { repo.lapsed(f) }
    if (!lapsed.isNullOrEmpty()) Card {
        Text("أرقام منقطعة (تواصل سابق ≥3 ولا شيء في الفترة)", style = TypeScale.groupHeader, color = c.secondary)
        lapsed.take(20).forEach { n -> Text("${title(n)} · آخر مكالمة ${Fmt.date(n.value)}", style = TypeScale.body, color = c.text, modifier = Modifier.fillMaxWidth().clickable { drill(Filter(numbers = setOf(n.norm))) }.padding(vertical = 6.dp)) }
    }
    val once = load(f, k) { repo.oneTime(f, 20) }
    if (!once.isNullOrEmpty()) Card {
        Text("أرقام لمرة واحدة", style = TypeScale.groupHeader, color = c.secondary)
        once.forEach { n -> Text("${title(n)} · ${Fmt.date(n.value)}", style = TypeScale.body, color = c.text, modifier = Modifier.padding(vertical = 4.dp)) }
    }
}

@Composable
private fun Lines(repo: StatsRepo, f: Filter, k: Int) {
    val c = LocalMyLog.current
    listOf<Pair<String, suspend () -> List<Bucket>>>("الخطوط (SIM)" to { repo.bySim(f) }, "المشغل" to { repo.byOperator(f) },
        "التقنية" to { repo.byTech(f) }, "الأجهزة" to { repo.byDevice(f) }).forEach { (t, q) ->
        val d = load(f, k, t) { q() }
        Card { Text(t, style = TypeScale.groupHeader, color = c.secondary); if (d == null) MyLogProgress(null) else BucketList(d) }
    }
    Text("تظهر «غير متاح» حين لا يوفر النظام المعلومة؛ المشغل يُسجَّل فقط للمكالمات الملتقطة مباشرة.", style = TypeScale.small, color = c.secondary)
}

@Composable
private fun Countries(repo: StatsRepo, f: Filter, k: Int, drill: (Int?) -> Unit) {
    val c = LocalMyLog.current
    val d = load(f, k) { repo.byCountry(f) }
    Card {
        Text("مفاتيح الدول", style = TypeScale.groupHeader, color = c.secondary)
        if (d == null) MyLogProgress(null) else RankList(d.map { Triple(it.key, "${it.count} · ${Fmt.total(it.duration)}", it.count) }) { i -> drill(d[i].key.removePrefix("+").toIntOrNull()) }
    }
    Text("مفتاح الدولة مستخرج من صيغة الرقم وليس موقعاً فعلياً للمتصل.", style = TypeScale.small, color = c.secondary)
}

@Composable
private fun Durations(repo: StatsRepo, f: Filter, k: Int) {
    val c = LocalMyLog.current
    val d = load(f, k) { repo.durationDist(f) }
    Card {
        Text("توزيع المدد (دقائق)", style = TypeScale.groupHeader, color = c.secondary)
        if (d != null) {
            val order = listOf("1 <", "1–5", "5–30", "30+", "—", "غير متاح")
            BarChart(order.mapNotNull { o -> d.firstOrNull { it.key == o } }, byDuration = false, 140.dp)
            BucketList(d)
        }
    }
    val s = load(f, k) { repo.summary(f) }
    if (s != null) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        MyLogStatCard("الأطول", Fmt.clock(s.longest), Modifier.weight(1f))
        MyLogStatCard("متوسط المجابة", Fmt.clock(s.avgAnswered), Modifier.weight(1f))
    }
}

private enum class CmpMode(val ar: String) { PREV("الفترة السابقة المساوية"), INOUT("واردة مقابل صادرة"), NUMBERS("رقمان"), SIMS("خطّان") }

@Composable
private fun Compare(repo: StatsRepo, f: Filter, k: Int, title: (NumberStat) -> String) {
    val c = LocalMyLog.current
    var mode by remember { mutableStateOf(CmpMode.PREV) }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CmpMode.values().forEach { m -> MyLogFilterChip(m.ar, mode == m) { mode = m } }
    }
    val (fa, fb, la, lb) = when (mode) {
        CmpMode.PREV -> {
            val (from, to) = f.period.range()
            if (from == null) return Text("اختر فترة محددة (ليست «الكل») للمقارنة بالفترة السابقة.", style = TypeScale.body, color = c.secondary)
            val end = to ?: System.currentTimeMillis()
            val len = end - from
            Quad(f, f.copy(period = Period(PeriodKind.CUSTOM, from - len, from)), "الحالية", "السابقة")
        }
        CmpMode.INOUT -> Quad(f.copy(types = setOf(TypeGroup.IN)), f.copy(types = setOf(TypeGroup.OUT)), "واردة", "صادرة")
        CmpMode.NUMBERS -> {
            val top = load(f, k, "cmpnum") { repo.top(f, TopBy.DURATION, 2) }
            if (top == null || top.size < 2) return Text("يلزم رقمان على الأقل في الفترة. (المقارنة بين أعلى رقمين بالمدة)", style = TypeScale.body, color = c.secondary)
            Quad(f.copy(numbers = setOf(top[0].norm)), f.copy(numbers = setOf(top[1].norm)), title(top[0]), title(top[1]))
        }
        CmpMode.SIMS -> {
            val sims = load(f, k, "cmpsim") { AppDb.get(repo.let { ctxOf(it) }).calls().simKeys() }
            if (sims == null || sims.size < 2) return Text("لا يوجد خطّان مسجّلان.", style = TypeScale.body, color = c.secondary)
            Quad(f.copy(sims = setOf(sims[0])), f.copy(sims = setOf(sims[1])), sims[0].let { s -> s.toIntOrNull()?.let { "SIM $it" } ?: s }, sims[1].let { s -> s.toIntOrNull()?.let { "SIM $it" } ?: s })
        }
    }
    val a = load(fa, fb, k) { repo.summary(fa) }
    val b = load(fa, fb, k) { repo.summary(fb) }
    if (a == null || b == null) return MyLogProgress(null)
    Card {
        Row { Text("", Modifier.weight(1.2f)); Text(la, style = TypeScale.label, color = c.gold, modifier = Modifier.weight(1f), maxLines = 1); Text(lb, style = TypeScale.label, color = c.gold, modifier = Modifier.weight(1f), maxLines = 1); Text("الفرق", style = TypeScale.label, color = c.secondary, modifier = Modifier.weight(0.8f)) }
        CmpRow("المكالمات", a.count, b.count) { "$it" }
        CmpRow("المدة", a.total, b.total) { Fmt.total(it) }
        CmpRow("متوسط المجابة", a.avgAnswered, b.avgAnswered) { Fmt.clock(it) }
        CmpRow("الفائتة", a.nMissed, b.nMissed) { "$it" }
        CmpRow("صادرة", a.nOut, b.nOut) { "$it" }
        CmpRow("واردة", a.nIn, b.nIn) { "$it" }
        CmpRow("أرقام مختلفة", a.distinct, b.distinct) { "$it" }
    }
    val peakH = load(f, k) { repo.series(f, Gran.HOUR).maxByOrNull { it.count } }
    val peakD = load(f, k) { repo.series(f, Gran.WEEKDAY).maxByOrNull { it.count } }
    val cb = load(f, k) { repo.callback(f) }
    val gap = load(f, k) { repo.longestGap(f) }
    Card {
        Text("مؤشرات الفترة", style = TypeScale.groupHeader, color = c.secondary)
        peakH?.let { Text("ساعة الذروة: ${it.key}:00 (${it.count} مكالمة)", style = TypeScale.body, color = c.text) }
        peakD?.let { Text("يوم الذروة: ${WEEKDAYS.getOrElse(it.key.toIntOrNull() ?: 0) { "" }} (${it.count})", style = TypeScale.body, color = c.text) }
        cb?.let { if (it.missed > 0) Text("اتصال لاحق بعد فائتة: ${it.calledBack} من ${it.missed} (${"%.0f".format(java.util.Locale.US, it.calledBack * 100.0 / it.missed)}%) · متوسط الفاصل ${Fmt.total(it.avgGapSec)}", style = TypeScale.body, color = c.text) }
        Text("الاتصال اللاحق لا يعني بالضرورة أنه تمت الإجابة.", style = TypeScale.small, color = c.secondary)
        gap?.let { Text("أطول انقطاع: ${Fmt.total((it.to - it.from) / 1000)} (${Fmt.date(it.from)} – ${Fmt.date(it.to)})", style = TypeScale.body, color = c.text) }
        Text("ضمن الفترة التي يغطيها الأرشيف فقط.", style = TypeScale.small, color = c.secondary)
    }
}

private data class Quad(val a: Filter, val b: Filter, val la: String, val lb: String)

private fun ctxOf(r: StatsRepo): android.content.Context = r.context

@Composable
private fun CmpRow(label: String, a: Long, b: Long, fmt: (Long) -> String) {
    val c = LocalMyLog.current
    val d = a - b
    val pct = if (b != 0L) " (${if (d >= 0) "+" else ""}${"%.0f".format(java.util.Locale.US, d * 100.0 / b)}%)" else ""
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(label, style = TypeScale.small, color = c.secondary, modifier = Modifier.weight(1.2f))
        Text(fmt(a), style = TypeScale.date, color = c.text, modifier = Modifier.weight(1f))
        Text(fmt(b), style = TypeScale.date, color = c.text, modifier = Modifier.weight(1f))
        Text((if (d > 0) "▲" else if (d < 0) "▼" else "=") + pct, style = TypeScale.date, color = if (d > 0) c.success else if (d < 0) c.error else c.secondary, modifier = Modifier.weight(0.8f))
    }
}
