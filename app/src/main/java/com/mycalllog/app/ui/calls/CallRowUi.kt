package com.mycalllog.app.ui.calls

import kotlinx.coroutines.launch
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.gestures.draggable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mycalllog.app.Density
import com.mycalllog.app.R
import com.mycalllog.app.SwipeAction
import com.mycalllog.app.data.CallRow
import com.mycalllog.app.data.GroupRow
import com.mycalllog.app.data.TagEntity
import com.mycalllog.app.data.TypeGroup
import com.mycalllog.app.ui.Avatar
import com.mycalllog.app.ui.Fmt
import com.mycalllog.app.ui.Highlighted
import com.mycalllog.app.ui.IconBtn
import com.mycalllog.app.ui.LIcon
import com.mycalllog.app.ui.Names
import com.mycalllog.app.ui.TagPill
import com.mycalllog.app.ui.theme.LocalMyLog
import com.mycalllog.app.ui.theme.Motion
import com.mycalllog.app.ui.theme.TypeScale
import com.mycalllog.app.ui.theme.dur
import com.mycalllog.app.ui.typeIcon

fun swipeIcon(a: SwipeAction) = when (a) {
    SwipeAction.CALL -> R.drawable.ic_phone; SwipeAction.WHATSAPP -> R.drawable.ic_message_circle
    SwipeAction.TIMESHEET -> R.drawable.ic_timer; SwipeAction.STATS -> R.drawable.ic_chart_column
    SwipeAction.COPY -> R.drawable.ic_copy; SwipeAction.TAG -> R.drawable.ic_tag; SwipeAction.NONE -> R.drawable.ic_x
}

@Composable
fun DayHeader(label: String, count: Int?, total: Long?, modifier: Modifier = Modifier) {
    val c = LocalMyLog.current
    Row(modifier.fillMaxWidth().background(c.background).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = TypeScale.groupHeader, color = c.text, modifier = Modifier.weight(1f))
        if (count != null) Text("$count مكالمة" + (total?.takeIf { it > 0 }?.let { " · " + Fmt.total(it) } ?: ""), style = TypeScale.date, color = c.secondary)
    }
}

/** Swipe wrapper: action fires at threshold, row springs back. */
@Composable
fun Swipeable(right: SwipeAction, left: SwipeAction, enabled: Boolean, haptics: Boolean, onAction: (SwipeAction) -> Unit, content: @Composable () -> Unit) {
    if (!enabled || (right == SwipeAction.NONE && left == SwipeAction.NONE)) { content(); return }
    val c = LocalMyLog.current
    val hf = LocalHapticFeedback.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val off = remember { androidx.compose.animation.core.Animatable(0f) }
    var width by remember { androidx.compose.runtime.mutableFloatStateOf(1f) }
    var armed by remember { androidx.compose.runtime.mutableStateOf(false) }
    // The action fires only when the row is dragged ~80% of its width and released. Physical direction: dx>0 = finger moves right.
    val need = 0.8f
    val ds = androidx.compose.foundation.gestures.rememberDraggableState { d ->
        scope.launch {
            var n = off.value + d
            if (n > 0 && right == SwipeAction.NONE) n = 0f
            if (n < 0 && left == SwipeAction.NONE) n = 0f
            off.snapTo(n.coerceIn(-width, width))
            val now = kotlin.math.abs(off.value) >= need * width
            if (now && !armed && haptics) hf.performHapticFeedback(HapticFeedbackType.LongPress)
            armed = now
        }
    }
    Box(Modifier.fillMaxWidth().onSizeChanged { width = it.width.toFloat().coerceAtLeast(1f) }) {
        if (off.value != 0f) {
            val a = if (off.value > 0) right else left
            val col = if (a == SwipeAction.WHATSAPP) Color(0xFF25D366) else c.gold
            val prog = (kotlin.math.abs(off.value) / (need * width)).coerceIn(0f, 1f)
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) {
                Box(Modifier.matchParentSize().background(col.copy(alpha = 0.10f + 0.12f * prog)).padding(horizontal = 24.dp),
                    contentAlignment = if (off.value > 0) Alignment.CenterStart else Alignment.CenterEnd) {
                    val tint = col.copy(alpha = 0.4f + 0.6f * prog)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (off.value > 0) {
                            LIcon(swipeIcon(a), tint, 24.dp, a.ar); Spacer(Modifier.width(8.dp)); Text(a.ar, style = TypeScale.label, color = tint)
                        } else {
                            Text(a.ar, style = TypeScale.label, color = tint); Spacer(Modifier.width(8.dp)); LIcon(swipeIcon(a), tint, 24.dp, a.ar)
                        }
                    }
                }
            }
        }
        Box(Modifier.offset { androidx.compose.ui.unit.IntOffset(off.value.toInt(), 0) }
            .draggable(ds, androidx.compose.foundation.gestures.Orientation.Horizontal, onDragStopped = {
                val fire = kotlin.math.abs(off.value) >= need * width
                val a = if (off.value > 0) right else left
                armed = false
                scope.launch {
                    off.animateTo(0f, tween(180))
                    if (fire) onAction(a)
                }
            })) { content() }
    }
}

@Composable
fun CallRowView(
    r: CallRow, density: Density, query: String, contactsAllowed: Boolean, tags: Map<Long, TagEntity>,
    selected: Boolean, selecting: Boolean, focused: Boolean, showDate: Boolean = false,
    onClick: () -> Unit, onLong: () -> Unit, onCall: () -> Unit,
) {
    val c = LocalMyLog.current
    val g = TypeGroup.of(r.type)
    val name = Names.row(r, contactsAllowed)
    val number = Names.ltr(Names.number(r.rawNumber, r.normNumber))
    val bg by animateColorAsState(when { selected -> c.gold.copy(alpha = 0.14f); focused -> c.surface; else -> c.background }, tween(dur(Motion.SELECT)), label = "row")
    Row(
        Modifier.fillMaxWidth().heightIn(min = density.rowDp.dp).background(bg)
            .combinedClickable(onClick = onClick, onLongClick = onLong)
            .semantics { contentDescription = "${name ?: number}، ${g.ar}، ${Fmt.dateTime(r.date)}، المدة ${Fmt.callDuration(r.type, r.duration)}" }
            .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (selecting) {
            LIcon(if (selected) R.drawable.ic_square_check_big else R.drawable.ic_square, if (selected) c.gold else c.secondary, 22.dp)
            Spacer(Modifier.width(12.dp))
        }
        Avatar(r.photoUri, name, density.photoDp.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Highlighted(name ?: number, query, TypeScale.name, c.text)
            if (name != null) Highlighted(number, query, TypeScale.number, c.secondary)
            Row(verticalAlignment = Alignment.CenterVertically) {
                LIcon(typeIcon(g), c.type(g), 16.dp, g.ar)
                Spacer(Modifier.width(4.dp))
                val meta = buildList {
                    add(if (showDate) Fmt.dateTime(r.date) else Fmt.time(r.date))
                    (r.simLabel ?: r.simSlot?.let { "SIM $it" })?.let { add(it) }
                    if (density != Density.COMPACT) { r.operatorName?.let { add(it) }; r.tech?.let { add(it) } }
                }.joinToString(" · ")
                Text(meta, style = TypeScale.date, color = c.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (r.suspect) { Spacer(Modifier.width(4.dp)); LIcon(R.drawable.ic_triangle_alert, c.warning, 14.dp, "مكرر محتمل للمراجعة") }
            }
            val tagList = r.tagIds?.split(",")?.mapNotNull { it.toLongOrNull()?.let { id -> tags[id] } }.orEmpty()
            if (tagList.isNotEmpty() && density != Density.COMPACT) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(top = 2.dp)) {
                    tagList.forEach { TagPill(it.name, it.color) }
                }
            }
        }
        Spacer(Modifier.width(10.dp))
        Text(Fmt.callDuration(r.type, r.duration), style = TypeScale.duration,
            color = if (r.duration == null && g != TypeGroup.MISSED) c.secondary else c.text)
        if (!selecting) IconBtn(R.drawable.ic_phone, "اتصال", c.gold, 20.dp, onCall) else Spacer(Modifier.width(12.dp))
    }
}

@Composable
fun GroupRowView(
    g: GroupRow, density: Density, query: String, contactsAllowed: Boolean, expanded: Boolean,
    onToggle: () -> Unit, onLong: () -> Unit, onCall: () -> Unit,
    loadCalls: suspend (Int) -> List<CallRow>, tags: Map<Long, TagEntity>, onCallLong: (CallRow) -> Unit,
) {
    val c = LocalMyLog.current
    val name = Names.group(g, contactsAllowed)
    val number = Names.ltr(Names.number(g.rawNumber, g.normNumber))
    val rot by animateFloatAsState(if (expanded) 180f else 0f, tween(dur(Motion.EXPAND)), label = "arrow")
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = density.rowDp.dp).combinedClickable(onClick = onToggle, onLongClick = onLong)
                .semantics { contentDescription = "${name ?: number}، ${g.cnt} مكالمة، المجموع ${Fmt.total(g.total)}" }
                .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Avatar(g.photoUri, name, density.photoDp.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Highlighted(name ?: number, query, TypeScale.name, c.text, Modifier.weight(1f, fill = false))
                    Text("  (${g.cnt})", style = TypeScale.number, color = c.secondary, maxLines = 1)
                }
                if (name != null) Highlighted(number, query, TypeScale.number, c.secondary)
                Text(Fmt.time(g.lastDate), style = TypeScale.date, color = c.secondary, maxLines = 1)
            }
            Spacer(Modifier.width(10.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(Fmt.hms(g.total), style = TypeScale.duration, color = c.text)
                if (g.unknownDur > 0) Text("ناقص ${g.unknownDur}", style = TypeScale.date, color = c.secondary)
            }
            Box(Modifier.size(48.dp).combinedClickable(onClick = onToggle), contentAlignment = Alignment.Center) {
                LIcon(R.drawable.ic_chevron_down, c.secondary, 20.dp, if (expanded) "طي" else "توسيع", Modifier.rotate(rot))
            }
        }
        AnimatedVisibility(expanded, enter = expandVertically(tween(dur(Motion.EXPAND))), exit = shrinkVertically(tween(dur(Motion.EXPAND)))) {
            var limit by remember { mutableIntStateOf(30) }
            var rows by remember { mutableStateOf<List<CallRow>?>(null) }
            LaunchedEffect(limit, g.cnt, g.lastDate) { rows = loadCalls(limit) }
            Column(Modifier.fillMaxWidth().background(c.surface).padding(vertical = 6.dp)) {
                // type summary
                FlowRow(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    listOf(TypeGroup.IN to g.nIn, TypeGroup.OUT to g.nOut, TypeGroup.MISSED to g.nMissed, TypeGroup.REJECTED to g.nRejected,
                        TypeGroup.BLOCKED to g.nBlocked, TypeGroup.OTHER to g.nOther).filter { it.second > 0 }.forEach { (t, n) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            LIcon(typeIcon(t), c.type(t), 14.dp); Spacer(Modifier.width(4.dp))
                            Text("${t.ar} $n", style = TypeScale.small, color = c.secondary)
                        }
                    }
                }
                rows?.forEach { r ->
                    val t = TypeGroup.of(r.type)
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).combinedClickable(onClick = {}, onLongClick = { onCallLong(r) })
                        .padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        LIcon(typeIcon(t), c.type(t), 16.dp, t.ar); Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(Fmt.dateTime(r.date), style = TypeScale.date.copy(fontSize = TypeScale.number.fontSize), color = c.text)
                            val meta = listOfNotNull(t.ar, r.simLabel ?: r.simSlot?.let { "SIM $it" }, r.operatorName, r.tech).joinToString(" · ")
                            Text(meta, style = TypeScale.date, color = c.secondary, maxLines = 1)
                        }
                        Spacer(Modifier.width(10.dp))
        Text(Fmt.callDuration(r.type, r.duration), style = TypeScale.duration, color = c.text)
                    }
                }
                if (rows != null && rows!!.size >= limit && limit < g.cnt) {
                    Text("عرض المزيد (${g.cnt - limit})", style = TypeScale.label, color = c.gold,
                        modifier = Modifier.fillMaxWidth().combinedClickable(onClick = { limit += 50 }).padding(16.dp))
                }
            }
        }
    }
}
