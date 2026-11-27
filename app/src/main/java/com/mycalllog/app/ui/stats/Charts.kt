package com.mycalllog.app.ui.stats

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mycalllog.app.data.Bucket
import com.mycalllog.app.data.TypeGroup
import com.mycalllog.app.ui.Fmt
import com.mycalllog.app.ui.LIcon
import com.mycalllog.app.ui.theme.LocalMyLog
import com.mycalllog.app.ui.theme.Motion
import com.mycalllog.app.ui.theme.TypeScale
import com.mycalllog.app.ui.theme.dur
import com.mycalllog.app.ui.typeIcon

/** Horizontal bars per type with counts and percentages (not color-only: icon + label). */
@Composable
fun TypeBars(items: List<Pair<TypeGroup, Long>>, onClick: ((TypeGroup) -> Unit)? = null) {
    val c = LocalMyLog.current
    val total = items.sumOf { it.second }.coerceAtLeast(1)
    Column(Modifier.fillMaxWidth()) {
        items.filter { it.second > 0 }.forEach { (t, n) ->
            Row(Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable { onClick(t) } else Modifier).padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                LIcon(typeIcon(t), c.type(t), 16.dp); Spacer(Modifier.width(6.dp))
                Text(t.ar, style = TypeScale.small, color = c.text, modifier = Modifier.width(64.dp))
                Box(Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(5.dp)).background(c.border)) {
                    Box(Modifier.fillMaxWidth(n.toFloat() / total).height(10.dp).clip(RoundedCornerShape(5.dp)).background(c.type(t)))
                }
                Spacer(Modifier.width(8.dp))
                Text("$n · ${"%.0f".format(java.util.Locale.US, n * 100.0 / total)}%", style = TypeScale.date, color = c.secondary, modifier = Modifier.width(72.dp))
            }
        }
    }
}

/** Vertical bar chart with tap-to-inspect. */
@Composable
fun BarChart(data: List<Bucket>, byDuration: Boolean, height: Dp = 160.dp, label: (String) -> String = { it }, onPick: ((Bucket) -> Unit)? = null) {
    val c = LocalMyLog.current
    if (data.isEmpty()) { Text("لا توجد بيانات", style = TypeScale.small, color = c.secondary, modifier = Modifier.padding(16.dp)); return }
    val anim = remember(data) { Animatable(0f) }
    val d = dur(Motion.CHART)
    LaunchedEffect(data) { anim.animateTo(1f, tween(d)) }
    var picked by remember(data) { mutableStateOf<Int?>(null) }
    val max = data.maxOf { if (byDuration) it.duration else it.count }.coerceAtLeast(1)
    val desc = data.joinToString("، ") { "${label(it.key)}: ${if (byDuration) Fmt.total(it.duration) else it.count}" }
    Column(Modifier.fillMaxWidth()) {
        val p = picked?.let { data.getOrNull(it) }
        Text(p?.let { "${label(it.key)} · ${it.count} مكالمة · ${Fmt.total(it.duration)}" } ?: " ", style = TypeScale.date, color = c.gold)
        Canvas(Modifier.fillMaxWidth().height(height).semantics { contentDescription = desc }.pointerInput(data) {
            detectTapGesturesCompat { off ->
                val w = size.width / data.size
                // RTL: first bucket on the right
                val idx = (data.size - 1 - (off.x / w).toInt()).coerceIn(0, data.size - 1)
                picked = idx; onPick?.invoke(data[idx])
            }
        }) {
            val w = size.width / data.size
            val gap = (w * 0.2f).coerceAtMost(6f)
            data.forEachIndexed { i, b ->
                val v = (if (byDuration) b.duration else b.count).toFloat() / max
                val h = size.height * v * anim.value
                val x = size.width - (i + 1) * w + gap / 2
                drawRoundRect(if (picked == i) c.gold else c.gold.copy(alpha = 0.55f), Offset(x, size.height - h), Size(w - gap, h), CornerRadius(3f, 3f))
            }
        }
        if (data.size <= 12) Row(Modifier.fillMaxWidth()) {
            data.forEach { Text(label(it.key), style = TypeScale.nav, color = c.secondary, maxLines = 1, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
        } else Row(Modifier.fillMaxWidth()) {
            Text(label(data.first().key), style = TypeScale.nav, color = c.secondary, modifier = Modifier.weight(1f))
            Text(label(data.last().key), style = TypeScale.nav, color = c.secondary)
        }
    }
}

private suspend fun androidx.compose.ui.input.pointer.PointerInputScope.detectTapGesturesCompat(onTap: (Offset) -> Unit) =
    androidx.compose.foundation.gestures.detectTapGestures(onTap = onTap)

val WEEKDAYS = listOf("أحد", "اثنين", "ثلاثاء", "أربعاء", "خميس", "جمعة", "سبت")

/** Weekday × hour heatmap. */
@Composable
fun Heatmap(m: Array<LongArray>) {
    val c = LocalMyLog.current
    val max = m.maxOf { r -> r.maxOrNull() ?: 0 }.coerceAtLeast(1)
    var picked by remember(m) { mutableStateOf<Pair<Int, Int>?>(null) }
    Column(Modifier.fillMaxWidth()) {
        Text(picked?.let { (d, h) -> "${WEEKDAYS[d]} · الساعة $h:00 · ${m[d][h]} مكالمة" } ?: "اضغط على خلية", style = TypeScale.date, color = c.gold)
        Spacer(Modifier.height(6.dp))
        for (d in 0 until 7) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(WEEKDAYS[d], style = TypeScale.nav, color = c.secondary, modifier = Modifier.width(44.dp))
                Canvas(Modifier.weight(1f).height(16.dp).pointerInput(m, d) {
                    detectTapGesturesCompat { off -> val h = 23 - (off.x / (size.width / 24f)).toInt().coerceIn(0, 23); picked = d to h }
                }) {
                    val w = size.width / 24f
                    for (h in 0 until 24) {
                        val v = m[d][h].toFloat() / max
                        drawRoundRect(if (v == 0f) c.border else c.gold.copy(alpha = 0.15f + 0.85f * v),
                            Offset(size.width - (h + 1) * w + 1, 1f), Size(w - 2, size.height - 2), CornerRadius(2f, 2f))
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 44.dp)) {
            listOf("0", "6", "12", "18", "23").forEach { Text(it, style = TypeScale.nav, color = c.secondary, modifier = Modifier.weight(1f)) }
        }
    }
}

/** Simple ranked list with proportional bars. */
@Composable
fun RankList(rows: List<Triple<String, String, Long>>, onClick: ((Int) -> Unit)? = null) {
    val c = LocalMyLog.current
    val max = rows.maxOfOrNull { it.third }?.coerceAtLeast(1) ?: 1
    rows.forEachIndexed { i, (title, value, n) ->
        Column(Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable { onClick(i) } else Modifier).padding(vertical = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${i + 1}. $title", style = TypeScale.body, color = c.text, maxLines = 1, modifier = Modifier.weight(1f))
                Text(value, style = TypeScale.date, color = c.secondary)
            }
            Box(Modifier.fillMaxWidth().padding(top = 4.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(c.border)) {
                Box(Modifier.fillMaxWidth(n.toFloat() / max).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFFB58B3A)))
            }
        }
    }
}
