package com.mycalllog.app.ui.calls

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.CircleShape
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import com.mycalllog.app.Density
import com.mycalllog.app.R
import com.mycalllog.app.SwipeAction
import com.mycalllog.app.archive.HealthState
import com.mycalllog.app.data.CallRow
import com.mycalllog.app.data.CallSort
import com.mycalllog.app.data.DurBucket
import com.mycalllog.app.data.Filter
import com.mycalllog.app.data.GroupRow
import com.mycalllog.app.data.GroupSort
import com.mycalllog.app.data.PeriodKind
import com.mycalllog.app.data.TypeGroup
import com.mycalllog.app.ui.Actions
import com.mycalllog.app.ui.AppState
import com.mycalllog.app.ui.Divider
import com.mycalllog.app.ui.Fmt
import com.mycalllog.app.ui.IconBtn
import com.mycalllog.app.ui.LIcon
import com.mycalllog.app.ui.MyLogEmptyState
import com.mycalllog.app.ui.MyLogFilterChip
import com.mycalllog.app.ui.MyLogSearchBar
import com.mycalllog.app.ui.MyLogStatusIndicator
import com.mycalllog.app.ui.Names
import com.mycalllog.app.ui.ReportRequest
import com.mycalllog.app.ui.ReportScope
import com.mycalllog.app.ui.Segmented
import com.mycalllog.app.ui.theme.LocalMyLog
import com.mycalllog.app.ui.theme.Motion
import com.mycalllog.app.ui.theme.TypeScale
import com.mycalllog.app.ui.theme.dur
import com.mycalllog.app.ui.typeIcon
import kotlinx.coroutines.launch

@Composable
fun CallsScreen(
    vm: CallsViewModel, health: HealthState, onHealth: () -> Unit, onTimeSheet: (String) -> Unit,
    onReport: () -> Unit, onSettingsDensity: () -> Unit, onImport: () -> Unit = {},
) {
    val c = LocalMyLog.current
    val ctx = LocalContext.current
    val hf = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val grouped = true
    val density by vm.prefs.density.collectAsState()
    val haptics by vm.prefs.haptics.collectAsState()
    val swipeR by vm.prefs.swipeRight.collectAsState()
    val swipeL by vm.prefs.swipeLeft.collectAsState()
    val filter by vm.filter.collectAsState()
    val query by vm.query.collectAsState()
    val sel by vm.selection.collectAsState()
    val selTotals by vm.selTotals.collectAsState()
    val totals by vm.totals.collectAsState()
    val groupCount by vm.groupCount.collectAsState()
    val dayCounts by vm.dayCounts.collectAsState()
    val expanded by vm.expanded.collectAsState()
    val focused by vm.focused.collectAsState()
    val tagList by vm.tags.collectAsState()
    val tags = remember(tagList) { tagList.associateBy { it.id } }
    val archived by vm.totalArchived.collectAsState()
    val savedFilters by vm.savedFilters.collectAsState()
    val callSort by vm.prefs.callSort.collectAsState()
    val groupSort by vm.prefs.groupSort.collectAsState()
    val contactsAllowed = remember { vm.contactsAllowed() }

    val calls = vm.calls.collectAsLazyPagingItems()
    val groups = vm.groups.collectAsLazyPagingItems()
    val listState = rememberLazyListState()
    val groupState = rememberLazyListState()

    var showFilters by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var sortDialog by remember { mutableStateOf(false) }
    var savedDialog by remember { mutableStateOf(false) }
    var action by remember { mutableStateOf<ActionTarget?>(null) }
    var statsFor by remember { mutableStateOf<Pair<String, Filter>?>(null) }
    var tagFor by remember { mutableStateOf<ActionTarget?>(null) }
    var tagSelected by remember { mutableStateOf(false) }
    var logoVisible by remember { mutableStateOf(true) }
    var anchorCount by remember { mutableIntStateOf(-1) }

    // deep links: search / missed
    val pendingAction by AppState.callsAction.collectAsState()
    LaunchedEffect(pendingAction) {
        when (pendingAction) {
            "missed" -> vm.setFilter(Filter(types = setOf(TypeGroup.MISSED)))
            "search" -> {}
        }
        if (pendingAction != null) AppState.callsAction.value = null
    }
    val external by AppState.filterForCalls.collectAsState()
    LaunchedEffect(external) { external?.let { vm.setFilter(it); AppState.filterForCalls.value = null } }

    val top by AppState.scrollTop.collectAsState()
    LaunchedEffect(top) {
        if (top == com.mycalllog.app.ui.Routes.CALLS) {
            if (grouped) groupState.animateScrollToItem(0) else listState.animateScrollToItem(0)
            logoVisible = true; AppState.scrollTop.value = null
        }
    }
    val nested = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < -6) logoVisible = false else if (available.y > 6) logoVisible = true
                return Offset.Zero
            }
        }
    }

    // "new calls" indicator while browsing older entries
    val away by remember { derivedStateOf { groupState.firstVisibleItemIndex > 3 } }
    LaunchedEffect(away) { anchorCount = if (away) archived else -1 }
    val newCount = if (away && anchorCount >= 0) archived - anchorCount else 0

    fun openActions(r: CallRow) {
        if (haptics) hf.performHapticFeedback(HapticFeedbackType.LongPress)
        action = ActionTarget(r, r.normNumber, r.rawNumber, Names.row(r, contactsAllowed))
    }
    fun openGroupActions(g: GroupRow) {
        if (haptics) hf.performHapticFeedback(HapticFeedbackType.LongPress)
        action = ActionTarget(null, g.normNumber, g.rawNumber, Names.group(g, contactsAllowed))
    }
    fun doSwipe(a: SwipeAction, t: ActionTarget) {
        when (a) {
            SwipeAction.CALL -> Actions.dial(ctx, t.raw.ifBlank { t.norm })
            SwipeAction.WHATSAPP -> Actions.whatsapp(ctx, t.norm)
            SwipeAction.TIMESHEET -> onTimeSheet(t.norm)
            SwipeAction.STATS -> statsFor = (t.name ?: Names.number(t.raw, t.norm)) to Filter(numbers = setOf(t.norm))
            SwipeAction.COPY -> Actions.copy(ctx, "number", t.raw.ifBlank { t.norm })
            SwipeAction.TAG -> tagFor = t
            SwipeAction.NONE -> {}
        }
    }

    Column(Modifier.fillMaxSize().background(c.background)) {
        // ---------- top bar ----------
        if (sel.active) {
            Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconBtn(R.drawable.ic_x, "إلغاء التحديد") { vm.clearSelection() }
                Column(Modifier.weight(1f)) {
                    Text("${selTotals.count} محدد", style = TypeScale.name, color = c.text)
                    Text(Fmt.hms(selTotals.duration), style = TypeScale.date, color = c.secondary)
                }
                var selMenu by remember { mutableStateOf(false) }
                Box {
                    IconBtn(R.drawable.ic_list_checks, "خيارات التحديد") { selMenu = true }
                    DropdownMenu(selMenu, { selMenu = false }) {
                        DropdownMenuItem({ Text("تحديد الكل (${totals.count})") }, { vm.selectAll(); selMenu = false })
                        DropdownMenuItem({ Text("تحديد المعروض") }, {
                            val ids = (0 until calls.itemCount).mapNotNull { (calls.peek(it) as? ListItem.Call)?.row?.id }
                            vm.selectVisible(ids); selMenu = false
                        })
                        DropdownMenuItem({ Text("إلغاء تحديد الكل") }, { vm.startSelection(); selMenu = false })
                    }
                }
            }
        } else {
            AnimatedVisibility(logoVisible, enter = expandVertically(tween(dur(Motion.NAV))) + fadeIn(), exit = shrinkVertically(tween(dur(Motion.NAV))) + fadeOut()) {
                androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) {
                Row(Modifier.fillMaxWidth().height(56.dp).padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.clip(RoundedCornerShape(6.dp)).background(androidx.compose.ui.graphics.Color.White).padding(3.dp)) {
                        Image(painterResource(R.drawable.logo_mark), "MyLog", Modifier.size(28.dp, 21.dp))
                    }
                    Spacer(Modifier.width(10.dp))
                    Text("My", style = TypeScale.title.copy(fontFamily = com.mycalllog.app.ui.theme.Inter), color = c.text)
                    Text("log", style = TypeScale.title.copy(fontFamily = com.mycalllog.app.ui.theme.Inter), color = c.gold, modifier = Modifier.weight(1f))
                    MyLogStatusIndicator(health, onClick = onHealth)
                    Box {
                        IconBtn(R.drawable.ic_ellipsis_vertical, "المزيد") { menu = true }
                        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Rtl) {
                        DropdownMenu(menu, { menu = false }) {
                            DropdownMenuItem({ Text("الفرز") }, { sortDialog = true; menu = false }, leadingIcon = { LIcon(R.drawable.ic_arrow_down_up, size = 18.dp) })
                            DropdownMenuItem({ Text("الفلاتر المحفوظة") }, { savedDialog = true; menu = false }, leadingIcon = { LIcon(R.drawable.ic_bookmark, size = 18.dp) })
                            DropdownMenuItem({ Text("تصدير") }, {
                                AppState.pendingReport.value = ReportRequest(if (vm.currentFilter().isDefault && query.isBlank()) ReportScope.ALL else ReportScope.FILTER, vm.currentFilter())
                                menu = false; onReport()
                            }, leadingIcon = { LIcon(R.drawable.ic_file_output, size = 18.dp) })
                            DropdownMenuItem({ Text("استيراد") }, { menu = false; onImport() }, leadingIcon = { LIcon(R.drawable.ic_file_input, size = 18.dp) })
                            DropdownMenuItem({ Text("كثافة العرض: ${density.ar}") }, { menu = false; onSettingsDensity() }, leadingIcon = { LIcon(R.drawable.ic_rows_3, size = 18.dp) })
                            DropdownMenuItem({ Text("التحقق من اكتمال السجل") }, { vm.checkNow(); menu = false; Actions.toast(ctx, "بدأ الفحص الشامل") }, leadingIcon = { LIcon(R.drawable.ic_refresh_cw, size = 18.dp) })
                        }
                        }
                    }
                }
                }
            }
        }

        // ---------- search + filter ----------
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            MyLogSearchBar(query, { vm.query.value = it }, "بحث بالاسم أو الرقم", Modifier.weight(1f).clip(RoundedCornerShape(24.dp)))
            Spacer(Modifier.width(8.dp))
            Box(Modifier.size(48.dp).clip(CircleShape).background(if (filter.activeCount() > 0) c.gold.copy(alpha = 0.14f) else c.surface)
                .clickable { showFilters = true }, contentAlignment = Alignment.Center) {
                LIcon(R.drawable.ic_sliders_horizontal, if (filter.activeCount() > 0) c.gold else c.text, 22.dp, "التصفية")
                if (filter.activeCount() > 0) Box(Modifier.align(Alignment.TopEnd).padding(2.dp).size(20.dp).clip(CircleShape).background(c.gold), contentAlignment = Alignment.Center) {
                    Text("${filter.activeCount()}", style = TypeScale.nav, color = androidx.compose.ui.graphics.Color.White)
                }
            }
        }
        // active filters as removable chips
        val active = activeChips(filter)
        if (active.isNotEmpty() || filter.types.isNotEmpty()) {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                filter.types.forEach { t -> MyLogFilterChip(t.ar, true, typeIcon(t), c.type(t), removable = true) { vm.setFilter(filter.copy(types = filter.types - t)) } }
                active.forEach { (label, remove) -> MyLogFilterChip(label, true, removable = true) { vm.setFilter(remove(filter)) } }
                Text("مسح الكل", style = TypeScale.label, color = c.error, modifier = Modifier.clickable { vm.resetFilters() }.padding(8.dp))
            }
        } else Spacer(Modifier.height(8.dp))
        // ---------- totals ----------
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f).clip(RoundedCornerShape(22.dp)).background(c.surface).padding(vertical = 14.dp, horizontal = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("مجموع المكالمات", style = TypeScale.small, color = c.secondary, maxLines = 1)
                Text("${totals.count}", style = TypeScale.kpi.copy(fontSize = 28.sp), color = c.text, maxLines = 1)
            }
            Column(Modifier.weight(1f).clip(RoundedCornerShape(22.dp)).background(c.surface).padding(vertical = 14.dp, horizontal = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("إجمالي مدة المكالمات", style = TypeScale.small, color = c.secondary, maxLines = 1)
                Text(Fmt.hms(totals.duration), style = TypeScale.kpi.copy(fontSize = 28.sp), color = c.gold, maxLines = 1)
            }
        }
        Spacer(Modifier.height(4.dp))

        // ---------- list ----------
        Box(Modifier.weight(1f).fillMaxWidth().nestedScroll(nested)) {
            if (!grouped) {
                val loading = calls.loadState.refresh is LoadState.Loading
                if (calls.itemCount == 0 && !loading) {
                    if (archived == 0) MyLogEmptyState(R.drawable.ic_phone, "لا توجد مكالمات مؤرشفة بعد", "ستظهر هنا فور التقاطها من سجل الهاتف.")
                    else MyLogEmptyState(R.drawable.ic_filter_x, "لا نتائج مطابقة", "جرّب تعديل البحث أو الفلاتر.", "إعادة ضبط") { vm.resetFilters(); vm.query.value = "" }
                }
                LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                    items(calls.itemCount, key = calls.itemKey { when (it) { is ListItem.Header -> "h" + it.key; is ListItem.Call -> it.row.id } },
                        contentType = { i -> if (calls.peek(i) is ListItem.Header) 0 else 1 }) { i ->
                        when (val it = calls[i]) {
                            is ListItem.Header -> { val dc = dayCounts[it.key]; DayHeader(it.label, dc?.first, dc?.second) }
                            is ListItem.Call -> {
                                val r = it.row
                                val t = ActionTarget(r, r.normNumber, r.rawNumber, Names.row(r, contactsAllowed))
                                Swipeable(swipeR, swipeL, !sel.active, haptics, { a -> doSwipe(a, t) }) {
                                    CallRowView(r, density, query, contactsAllowed, tags, sel.isSelected(r.id), sel.active, focused == r.id,
                                        showDate = callSort !in listOf(CallSort.NEWEST.name, CallSort.OLDEST.name),
                                        onClick = {
                                            if (sel.active) { vm.toggle(r.id); if (haptics) hf.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                                            else vm.focused.value = if (focused == r.id) null else r.id
                                        },
                                        onLong = { if (sel.active) vm.toggle(r.id) else openActions(r) },
                                        onCall = { Actions.dial(ctx, r.rawNumber.ifBlank { r.normNumber }) })
                                }
                            }
                            null -> Spacer(Modifier.height(density.rowDp.dp))
                        }
                    }
                }
                // sticky day header (overlay of the first visible item's day)
                val stickyLabel by remember {
                    derivedStateOf {
                        if (listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0) null
                        else (runCatching { calls.peek(listState.firstVisibleItemIndex) }.getOrNull()).let { item ->
                            when (item) { is ListItem.Header -> item.key to item.label; is ListItem.Call -> Fmt.dayKey(item.row.date) to Fmt.dayHeader(item.row.date); else -> null }
                        }
                    }
                }
                if (callSort == CallSort.NEWEST.name || callSort == CallSort.OLDEST.name) stickyLabel?.let { (k, l) ->
                    val dc = dayCounts[k]
                    Column { DayHeader(l, dc?.first, dc?.second); Divider() }
                }
                NewCallsPill(newCount, Modifier.align(Alignment.TopCenter).padding(top = 48.dp)) { scope.launch { listState.animateScrollToItem(0) } }
            } else {
                if (groups.itemCount == 0 && groups.loadState.refresh !is LoadState.Loading)
                    MyLogEmptyState(R.drawable.ic_filter_x, if (archived == 0) "لا توجد مكالمات مؤرشفة بعد" else "لا نتائج مطابقة")
                LazyColumn(state = groupState, modifier = Modifier.fillMaxSize()) {
                    items(groups.itemCount, key = groups.itemKey { it.normNumber }) { i ->
                        val g = groups[i] ?: return@items
                        val t = ActionTarget(null, g.normNumber, g.rawNumber, Names.group(g, contactsAllowed))
                        val prev = if (i > 0) groups.peek(i - 1) else null
                        if (groupSort == GroupSort.LAST.name && (prev == null || Fmt.dayKey(prev.lastDate) != Fmt.dayKey(g.lastDate)))
                            DayHeader(Fmt.dayHeader(g.lastDate), null, null)
                        Swipeable(swipeR, swipeL, true, haptics, { a -> doSwipe(a, t) }) {
                            Column(Modifier.background(c.background)) {
                                GroupRowView(g, density, query, contactsAllowed, g.normNumber in expanded,
                                    onToggle = { vm.toggleExpand(g.normNumber) }, onLong = { openGroupActions(g) },
                                    onCall = { Actions.dial(ctx, g.rawNumber) }, loadCalls = { lim -> vm.callsOf(g.normNumber, lim) },
                                    tags = tags, onCallLong = { r -> openActions(r) })
                                Divider()
                            }
                        }
                    }
                }
                // floating jump arrows (up with new-calls counter, down)
                val canUp by remember { derivedStateOf { groupState.firstVisibleItemIndex > 3 } }
                val canDown by remember { derivedStateOf { groupState.canScrollForward } }
                FloatFade(canUp, Modifier.align(Alignment.TopCenter).padding(top = 10.dp)) {
                    Row(Modifier.height(44.dp).clip(RoundedCornerShape(22.dp)).background(c.surface.copy(alpha = 0.92f))
                        .clickable { scope.launch { groupState.animateScrollToItem(0) } }.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        LIcon(R.drawable.ic_arrow_up, c.text, 22.dp, "إلى الأعلى")
                        if (newCount > 0) { Spacer(Modifier.width(8.dp)); Text("$newCount", style = TypeScale.kpi.copy(fontSize = 17.sp), color = c.gold) }
                    }
                }
                FloatFade(canDown, Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp)) {
                    Box(Modifier.size(44.dp).clip(CircleShape).background(c.surface.copy(alpha = 0.92f))
                        .clickable { scope.launch { groupState.animateScrollToItem((groups.itemCount - 1).coerceAtLeast(0)) } }, contentAlignment = Alignment.Center) {
                        LIcon(R.drawable.ic_arrow_down, c.text, 22.dp, "إلى آخر السجل")
                    }
                }
            }
        }

        // ---------- selection action bar (replaces bottom navigation) ----------
        if (sel.active) {
            Divider()
            Row(Modifier.fillMaxWidth().height(64.dp).background(c.background), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                SelAction(R.drawable.ic_tag, "تصنيف") { tagSelected = true }
                SelAction(R.drawable.ic_file_output, "تصدير") {
                    scope.launch {
                        val ids = vm.selectedIds()
                        AppState.pendingReport.value = ReportRequest(ReportScope.SELECTED, vm.currentFilter(), ids); onReport()
                    }
                }
                SelAction(R.drawable.ic_share_2, "مشاركة") {
                    scope.launch {
                        val ids = vm.selectedIds()
                        val rows = vm.callsByIds(ids.take(500))
                        Actions.share(ctx, rows.joinToString("\n") { r ->
                            listOfNotNull(Names.row(r, contactsAllowed), Names.number(r.rawNumber, r.normNumber), TypeGroup.of(r.type).ar,
                                Fmt.dateTime(r.date), Fmt.callDuration(r.type, r.duration)).joinToString(" | ")
                        } + if (ids.size > 500) "\n… (${ids.size - 500} أخرى — استخدم التصدير)" else "")
                    }
                }
                SelAction(R.drawable.ic_chart_column, "إحصائيات") {
                    scope.launch { val ids = vm.selectedIds(); statsFor = "${ids.size} مكالمة محددة" to Filter(ids = ids.toSet()) }
                }
            }
        }
    }

    if (showFilters) FilterSheet(vm) { showFilters = false }
    action?.let { t ->
        ActionSheet(t, onDismiss = { action = null }, onTimeSheet = { onTimeSheet(t.norm) },
            onStats = { statsFor = (t.name ?: Names.number(t.raw, t.norm)) to Filter(numbers = setOf(t.norm)) },
            onTag = { tagFor = t },
            onExport = {
                AppState.pendingReport.value = ReportRequest(ReportScope.NUMBER, Filter(numbers = setOf(t.norm)), number = t.norm, title = t.name ?: t.raw)
                onReport()
            },
            onSelect = if (grouped) null else ({ vm.startSelection(t.call?.id) }),
            lookup = { vm.lookupUri(t.norm) })
    }
    statsFor?.let { (title, f) -> StatsSheet(title, f) { statsFor = null } }
    tagFor?.let { t ->
        var current by remember(t) { mutableStateOf<Set<Long>?>(null) }
        var forCall by remember(t) { mutableStateOf(false) }
        LaunchedEffect(t, forCall) { current = if (forCall && t.call != null) vm.tagsOfCall(t.call.id) else vm.tagsOfNumber(t.norm) }
        if (t.call != null && current != null && !forCall) {
            // ask scope: number or this call
            AlertDialog(onDismissRequest = { tagFor = null }, containerColor = c.background,
                title = { Text("تصنيف", style = TypeScale.name) },
                text = { Text("تطبيق التصنيف على الرقم (كل مكالماته) أم على هذه المكالمة فقط؟", style = TypeScale.body) },
                confirmButton = { TextButton({ forCall = true; current = null }) { Text("هذه المكالمة", color = c.gold) } },
                dismissButton = { TextButton({ tagFor = t.copy(call = null) }) { Text("الرقم", color = c.gold) } })
        } else current?.let { cur ->
            TagDialog(vm, if (forCall) "تصنيف المكالمة" else "تصنيف الرقم", cur, { id, add ->
                if (forCall && t.call != null) vm.tagCalls(listOf(t.call.id), id, add) else vm.tagNumber(t.norm, id, add)
            }) { tagFor = null }
        }
    }
    if (tagSelected) TagDialog(vm, "تصنيف المكالمات المحددة", emptySet(), { id, add ->
        scope.launch { vm.tagCalls(vm.selectedIds(), id, add) }
    }) { tagSelected = false }
    if (sortDialog) SortDialog(grouped, if (grouped) groupSort else callSort, { vm.setSort(it, grouped); sortDialog = false }) { sortDialog = false }
    if (savedDialog) AlertDialog(onDismissRequest = { savedDialog = false }, containerColor = c.background,
        title = { Text("الفلاتر المحفوظة", style = TypeScale.name) },
        text = {
            Column {
                if (savedFilters.isEmpty()) Text("لا توجد فلاتر محفوظة. احفظ مجموعة من لوحة الفلاتر.", style = TypeScale.body, color = c.secondary)
                savedFilters.forEach { s ->
                    Row(Modifier.fillMaxWidth().clickable { vm.applySaved(s); savedDialog = false }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        LIcon(R.drawable.ic_bookmark, c.gold, 18.dp); Spacer(Modifier.width(12.dp))
                        Text(s.name, style = TypeScale.body, color = c.text, modifier = Modifier.weight(1f))
                    }
                }
            }
        }, confirmButton = { TextButton({ savedDialog = false }) { Text("إغلاق", color = c.gold) } })
}

@Composable
private fun FloatFade(visible: Boolean, modifier: Modifier, content: @Composable () -> Unit) {
    androidx.compose.animation.AnimatedVisibility(visible, modifier, enter = fadeIn(), exit = fadeOut()) { content() }
}

@Composable
private fun NewCallsPill(n: Int, modifier: Modifier, onClick: () -> Unit) {
    val c = LocalMyLog.current
    AnimatedVisibility(n > 0, modifier, enter = fadeIn(), exit = fadeOut()) {
        Row(Modifier.clip(RoundedCornerShape(20.dp)).background(c.gold).clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            LIcon(R.drawable.ic_arrow_up, androidx.compose.ui.graphics.Color.White, 16.dp)
            Spacer(Modifier.width(6.dp))
            Text("$n مكالمة جديدة", style = TypeScale.label, color = androidx.compose.ui.graphics.Color.White)
        }
    }
}

@Composable
private fun SelAction(icon: Int, label: String, onClick: () -> Unit) {
    val c = LocalMyLog.current
    Column(Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        LIcon(icon, c.gold, 22.dp); Text(label, style = TypeScale.nav, color = c.text)
    }
}

@Composable
fun SortDialog(grouped: Boolean, current: String, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val c = LocalMyLog.current
    val opts = if (grouped) GroupSort.values().map { it.name to it.ar } else CallSort.values().map { it.name to it.ar }
    AlertDialog(onDismissRequest = onDismiss, containerColor = c.background, title = { Text("الفرز", style = TypeScale.name) },
        text = {
            Column {
                opts.forEach { (k, l) ->
                    Row(Modifier.fillMaxWidth().clickable { onPick(k) }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(l, style = TypeScale.body, color = if (k == current) c.gold else c.text, modifier = Modifier.weight(1f))
                        if (k == current) LIcon(R.drawable.ic_check, c.gold, 18.dp)
                    }
                }
            }
        }, confirmButton = {})
}

/** Removable chips for non-type filters. */
fun activeChips(f: Filter): List<Pair<String, (Filter) -> Filter>> = buildList {
    if (f.period.kind != PeriodKind.ALL) add(
        (if (f.period.kind == PeriodKind.CUSTOM && f.period.from != null) "${Fmt.date(f.period.from)} – ${f.period.to?.let { Fmt.date(it - 1) } ?: "…"}" else f.period.kind.ar)
            to { x: Filter -> x.copy(period = com.mycalllog.app.data.Period()) })
    f.sims.forEach { s -> add((s.toIntOrNull()?.let { "SIM $it" } ?: s) to { x: Filter -> x.copy(sims = x.sims - s) }) }
    f.durations.forEach { d: DurBucket -> add(d.ar to { x: Filter -> x.copy(durations = x.durations - d) }) }
    if (f.minDur != null || f.maxDur != null) add("مدة مخصصة" to { x: Filter -> x.copy(minDur = null, maxDur = null) })
    f.saved?.let { add((if (it) "محفوظ" else "غير محفوظ") to { x: Filter -> x.copy(saved = null) }) }
    if (f.devices.isNotEmpty()) add("الجهاز (${f.devices.size})" to { x: Filter -> x.copy(devices = emptySet()) })
    f.countries.forEach { cc -> add("+$cc" to { x: Filter -> x.copy(countries = x.countries - cc) }) }
    if (f.tags.isNotEmpty()) add("التصنيفات (${f.tags.size})" to { x: Filter -> x.copy(tags = emptySet()) })
    if (f.onlyUnknownData) add("بيانات مجهولة" to { x: Filter -> x.copy(onlyUnknownData = false) })
    if (f.onlySuspect) add("مكررات محتملة" to { x: Filter -> x.copy(onlySuspect = false) })
    if (f.numbers.isNotEmpty()) add("رقم محدد" to { x: Filter -> x.copy(numbers = emptySet()) })
}
