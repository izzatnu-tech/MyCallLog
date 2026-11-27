package com.mycalllog.app.ui.dashboard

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
import androidx.sqlite.db.SimpleSQLiteQuery
import com.mycalllog.app.Prefs
import com.mycalllog.app.R
import com.mycalllog.app.archive.HealthState
import com.mycalllog.app.data.AppDb
import com.mycalllog.app.data.CallRow
import com.mycalllog.app.data.CallSort
import com.mycalllog.app.data.Filter
import com.mycalllog.app.data.Gran
import com.mycalllog.app.data.Period
import com.mycalllog.app.data.PeriodKind
import com.mycalllog.app.data.StatsRepo
import com.mycalllog.app.data.Summary
import com.mycalllog.app.data.TopBy
import com.mycalllog.app.data.TypeGroup
import com.mycalllog.app.data.Bucket
import com.mycalllog.app.data.NumberStat
import com.mycalllog.app.data.Sql
import com.mycalllog.app.archive.ArchiveEngine
import com.mycalllog.app.ui.AppState
import com.mycalllog.app.ui.Card
import com.mycalllog.app.ui.Fmt
import com.mycalllog.app.ui.IconBtn
import com.mycalllog.app.ui.LIcon
import com.mycalllog.app.ui.MyLogStatCard
import com.mycalllog.app.ui.MyLogStatusIndicator
import com.mycalllog.app.ui.Names
import com.mycalllog.app.ui.RootHeader
import com.mycalllog.app.ui.Routes
import com.mycalllog.app.ui.SectionTitle
import com.mycalllog.app.ui.Segmented
import com.mycalllog.app.ui.goRoot
import com.mycalllog.app.ui.stats.BarChart
import com.mycalllog.app.ui.stats.RankList
import com.mycalllog.app.ui.stats.TypeBars
import com.mycalllog.app.ui.theme.LocalMyLog
import com.mycalllog.app.ui.theme.TypeScale
import com.mycalllog.app.ui.typeIcon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val PERIODS = listOf("TODAY" to PeriodKind.TODAY, "WEEK" to PeriodKind.D7, "MONTH" to PeriodKind.THIS_MONTH, "ALL" to PeriodKind.ALL)

@Composable
fun DashboardScreen(health: HealthState, nav: NavHostController) {
    val c = LocalMyLog.current
    val ctx = LocalContext.current
    val p = Prefs.get(ctx)
    val cards by p.dashCards.collectAsState()
    val defPeriod by p.dashPeriod.collectAsState()
    var period by remember(defPeriod) { mutableIntStateOf(PERIODS.indexOfFirst { it.first == defPeriod }.coerceAtLeast(0)) }
    val archived by remember { AppDb.get(ctx).calls().countFlow() }.collectAsState(0)
    var sum by remember { mutableStateOf<Summary?>(null) }
    var act by remember { mutableStateOf<List<Bucket>>(emptyList()) }
    var recent by remember { mutableStateOf<List<CallRow>>(emptyList()) }
    var top by remember { mutableStateOf<List<NumberStat>>(emptyList()) }
    val f = Filter(period = Period(PERIODS[period].second))
    val contactsAllowed = remember { ArchiveEngine.hasContacts(ctx) }
    LaunchedEffect(period, archived) {
        withContext(Dispatchers.IO) {
            val s = StatsRepo(ctx)
            sum = s.summary(f)
            act = when (PERIODS[period].second) {
                PeriodKind.TODAY -> s.series(f, Gran.HOUR)
                PeriodKind.ALL -> s.series(f, Gran.MONTH).takeLast(24)
                else -> s.series(f, Gran.DAY)
            }
            val q = Sql.calls(Filter(), CallSort.NEWEST)
            recent = AppDb.get(ctx).calls().calls(SimpleSQLiteQuery(q.sql + " LIMIT 5"))
            top = s.top(f, TopBy.DURATION, 5)
        }
    }
    fun openCalls(filter: Filter) { AppState.filterForCalls.value = filter; nav.goRoot(Routes.CALLS) }

    Column(Modifier.fillMaxSize()) {
        RootHeader("لوحة المعلومات") {
            IconBtn(R.drawable.ic_sliders_horizontal, "تخصيص", c.text) { nav.navigate(Routes.DASH_CFG) }
        }
        Segmented(listOf("اليوم", "7 أيام", "الشهر", "الكل"), period, Modifier.fillMaxWidth().padding(horizontal = 16.dp)) { period = it }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val s = sum
            cards.split(",").forEach { card ->
                when (card) {
                    "HEALTH" -> Card {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            MyLogStatusIndicator(health) { nav.navigate(Routes.HEALTH) }
                            Column(Modifier.weight(1f)) {
                                Text(when (health) { HealthState.OK -> "الأرشفة تعمل بشكل طبيعي"; HealthState.WARN -> "الأرشفة تحتاج انتباهك"; HealthState.STOPPED -> "الأرشفة متوقفة" }, style = TypeScale.body, color = c.text)
                                Text("$archived مكالمة في الأرشيف", style = TypeScale.small, color = c.secondary)
                            }
                        }
                    }
                    "KPI" -> if (s != null) Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            MyLogStatCard("المكالمات", "${s.count}", Modifier.weight(1f)) { openCalls(f) }
                            MyLogStatCard("المدة", Fmt.total(s.total), Modifier.weight(1f), sub = if (s.unknownDur > 0) "ناقص ${s.unknownDur}" else null)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            MyLogStatCard("الفائتة", "${s.nMissed}", Modifier.weight(1f), valueColor = c.missed) { openCalls(f.copy(types = setOf(TypeGroup.MISSED))) }
                            MyLogStatCard("أرقام مختلفة", "${s.distinct}", Modifier.weight(1f))
                        }
                    }
                    "TYPES" -> if (s != null && s.count > 0) Card {
                        Text("توزيع الأنواع", style = TypeScale.groupHeader, color = c.secondary); Spacer(Modifier.height(8.dp))
                        TypeBars(listOf(TypeGroup.IN to s.nIn, TypeGroup.OUT to s.nOut, TypeGroup.MISSED to s.nMissed, TypeGroup.REJECTED to s.nRejected,
                            TypeGroup.BLOCKED to s.nBlocked, TypeGroup.OTHER to s.nOther)) { t -> openCalls(f.copy(types = setOf(t))) }
                    }
                    "ACTIVITY" -> Card {
                        Text("النشاط", style = TypeScale.groupHeader, color = c.secondary); Spacer(Modifier.height(8.dp))
                        BarChart(act, byDuration = false, label = { k -> if (PERIODS[period].second == PeriodKind.TODAY) k else k.takeLast(5) })
                    }
                    "RECENT" -> Card {
                        Text("آخر خمس مكالمات", style = TypeScale.groupHeader, color = c.secondary)
                        recent.forEach { r ->
                            val g = TypeGroup.of(r.type)
                            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                LIcon(typeIcon(g), c.type(g), 16.dp); Spacer(Modifier.width(8.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(Names.row(r, contactsAllowed) ?: Names.number(r.rawNumber, r.normNumber), style = TypeScale.body, color = c.text, maxLines = 1)
                                    Text(Fmt.dayHeader(r.date) + " · " + Fmt.time(r.date), style = TypeScale.date, color = c.secondary)
                                }
                                Text(Fmt.callDuration(r.type, r.duration), style = TypeScale.duration, color = c.text)
                            }
                        }
                        if (recent.isEmpty()) Text("لا توجد مكالمات", style = TypeScale.small, color = c.secondary)
                    }
                    "TOP" -> if (top.isNotEmpty()) Card {
                        Text("الأكثر تواصلاً (بالمدة)", style = TypeScale.groupHeader, color = c.secondary)
                        RankList(top.map { Triple(Names.current(it.name, it.lastName, contactsAllowed) ?: Names.number(it.raw, it.norm), Fmt.total(it.duration), it.duration) }) { i ->
                            openCalls(Filter(numbers = setOf(top[i].norm), period = f.period))
                        }
                    }
                }
            }
        }
    }
}
