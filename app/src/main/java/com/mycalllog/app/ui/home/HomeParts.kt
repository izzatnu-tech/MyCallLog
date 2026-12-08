package com.mycalllog.app.ui.home

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.CompositionLocalProvider
import com.mycalllog.app.R
import com.mycalllog.app.data.CallRow
import com.mycalllog.app.data.GroupRow
import com.mycalllog.app.data.TypeGroup
import com.mycalllog.app.ui.Fmt
import com.mycalllog.app.ui.LIcon
import com.mycalllog.app.ui.Names
import com.mycalllog.app.ui.typeIcon
import com.mycalllog.app.ui.theme.Inter
import com.mycalllog.app.ui.theme.LocalMyLog
import com.mycalllog.app.ui.theme.Plex

/** Design tokens taken 1:1 from the approved canvas design. */
object D {
    val Fill = Color(0x1F767680)          // rgba(118,118,128,.12)
    val Sep = Color(0x243C3C43)           // rgba(60,60,67,.14)
    val GlassBg = Color(0xB8FFFFFF)       // white ~.72
    val GlassRing = Color(0xE6FFFFFF)
    val Green = Color(0xFF2E8F5B)
    val Blue = Color(0xFF2F6FCB)
    val Red = Color(0xFFE0392E)
    val Amber = Color(0xFFB56A00)
    val Shield = Color(0xFF2E9B5E)
    val Avatars = listOf(
        Color(0xFFCFE8E6) to Color(0xFF4F8F8A), Color(0xFFD7DBF4) to Color(0xFF5B66B8),
        Color(0xFFF0E4C8) to Color(0xFF87621F), Color(0xFFF3D9EC) to Color(0xFFA64A92),
    )
}

fun Modifier.glass(shape: androidx.compose.ui.graphics.Shape, elevation: Int = 6): Modifier =
    this.shadow(elevation.dp, shape, ambientColor = Color(0x26000000), spotColor = Color(0x1F000000))
        .clip(shape).background(D.GlassBg).border(1.dp, D.GlassRing, shape)

private fun typeColor(g: TypeGroup) = when (g) {
    TypeGroup.IN -> D.Green; TypeGroup.OUT -> D.Blue; TypeGroup.MISSED -> D.Red; TypeGroup.REJECTED -> D.Amber; else -> Color(0xFF777B82)
}

@Composable
fun HomeHeader(shieldIcon: Int, shieldTint: Color, onShield: () -> Unit, menuContent: @Composable () -> Unit) {
    val c = LocalMyLog.current
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(R.drawable.logo_mark), "MyLog", Modifier.size(width = 45.dp, height = 34.dp))
            Spacer(Modifier.width(10.dp))
            Text("My", fontFamily = Inter, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = c.text)
            Text("log", fontFamily = Inter, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = c.gold, modifier = Modifier.weight(1f))
            Box(Modifier.size(42.dp).glass(CircleShape).clickable(onClick = onShield), contentAlignment = Alignment.Center) {
                LIcon(shieldIcon, shieldTint, 22.dp, "حالة الأرشفة")
            }
            Spacer(Modifier.width(10.dp))
            Box { menuContent() }
        }
    }
}

@Composable
fun GlassCircleButton(icon: Int, desc: String, onClick: () -> Unit) {
    val c = LocalMyLog.current
    Box(Modifier.size(42.dp).glass(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        LIcon(icon, c.text, 22.dp, desc)
    }
}

@Composable
fun HomeSearchRow(query: String, onQuery: (String) -> Unit, filterCount: Int, onFilter: () -> Unit) {
    val c = LocalMyLog.current
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(22.dp)).background(D.Fill).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            LIcon(R.drawable.ic_search, c.secondary, 18.dp)
            Spacer(Modifier.width(8.dp))
            Box(Modifier.weight(1f)) {
                if (query.isEmpty()) Text("بحث بالاسم أو الرقم", fontFamily = Plex, fontSize = 16.sp, color = c.secondary, maxLines = 1)
                BasicTextField(query, onQuery, singleLine = true, textStyle = androidx.compose.ui.text.TextStyle(fontFamily = Plex, fontSize = 16.sp, color = c.text),
                    cursorBrush = SolidColor(c.gold), modifier = Modifier.fillMaxWidth())
            }
            if (query.isNotEmpty()) Box(Modifier.size(20.dp).clip(CircleShape).background(Color(0x593C3C43)).clickable { onQuery("") }, contentAlignment = Alignment.Center) {
                LIcon(R.drawable.ic_x, Color.White, 12.dp, "مسح البحث")
            }
        }
        Spacer(Modifier.width(10.dp))
        Box(Modifier.size(44.dp)) {
            Box(Modifier.matchParentSize().glass(CircleShape).clickable(onClick = onFilter), contentAlignment = Alignment.Center) {
                LIcon(R.drawable.ic_sliders_horizontal, c.text, 22.dp, "التصفية")
            }
            if (filterCount > 0) Box(Modifier.align(Alignment.TopEnd).offset(x = (-4).dp, y = (-4).dp).heightIn(min = 20.dp).widthIn(min = 20.dp).clip(RoundedCornerShape(10.dp)).background(c.gold)
                .padding(horizontal = 5.dp), contentAlignment = Alignment.Center) {
                Text("$filterCount", fontFamily = Inter, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = Color.White)
            }
        }
    }
}

@Composable
fun TotalsCards(count: Long, duration: Long) {
    val c = LocalMyLog.current
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f).glass(RoundedCornerShape(22.dp), 4).padding(horizontal = 12.dp, vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("مجموع المكالمات", fontFamily = Plex, fontSize = 12.5.sp, color = c.secondary, maxLines = 1)
            Text("$count", fontFamily = Inter, fontWeight = FontWeight.Bold, fontSize = 28.sp, color = c.text, maxLines = 1, modifier = Modifier.padding(top = 4.dp))
        }
        Column(Modifier.weight(1f).glass(RoundedCornerShape(22.dp), 4).padding(horizontal = 12.dp, vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("إجمالي مدة المكالمات", fontFamily = Plex, fontSize = 12.5.sp, color = c.secondary, maxLines = 1)
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(Fmt.hms(duration), fontFamily = Inter, fontWeight = FontWeight.Bold, fontSize = 28.sp, color = c.gold, maxLines = 1, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

@Composable
fun HomeDayLabel(label: String) {
    val c = LocalMyLog.current
    Text(label, fontFamily = Plex, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp, color = c.secondary,
        modifier = Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 16.dp, bottom = 2.dp))
}

/** One number-group row exactly like the design: avatar, name (count), sub line, time, (i), chevron + optional expanded panel. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeRow(
    g: GroupRow, name: String?, expanded: Boolean, isLast: Boolean,
    onToggle: () -> Unit, onInfo: () -> Unit, loadCalls: suspend (Int) -> List<CallRow>,
    selecting: Boolean = false, selected: Boolean = false, onLong: () -> Unit = {},
    blink: Boolean = false, onBlinked: () -> Unit = {},
) {
    val c = LocalMyLog.current
    val number = Names.ltr(Names.number(g.rawNumber, g.normNumber))
    val last by produceState<CallRow?>(null, g.normNumber, g.lastDate, g.cnt) { value = loadCalls(1).firstOrNull() }
    val lastG = last?.let { TypeGroup.of(it.type) } ?: TypeGroup.IN
    val missed = lastG == TypeGroup.MISSED
    val subColor = if (missed) D.Red else c.secondary
    val nameColor = if (missed) D.Red else c.text
    val operator = last?.let { it.operatorName ?: it.simLabel ?: it.simSlot?.let { s -> "SIM $s" } }
    val sub = if (missed) listOfNotNull("فائتة", operator).joinToString(" · ")
    else listOfNotNull(if (name == null) "غير محفوظ" else operator, last?.let { Fmt.callDuration(it.type, it.duration) }).joinToString(" · ")
    val flash = remember { androidx.compose.animation.core.Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(blink) {
        if (blink) { repeat(3) { flash.animateTo(1f, tween(300)); flash.animateTo(0f, tween(300)) }; onBlinked() }
    }
    val rot by animateFloatAsState(if (expanded) 180f else 0f, tween(200), label = "chev")
    val pal = D.Avatars[(g.normNumber.hashCode() and 0x7fffffff) % 4]

    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        Box {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (selected) c.gold.copy(alpha = 0.08f) else c.gold.copy(alpha = 0.20f * flash.value))
                .combinedClickable(onClick = onToggle, onLongClick = onLong).padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                if (selecting) {
                    Box(Modifier.size(24.dp).clip(CircleShape).background(if (selected) c.gold else Color.Transparent)
                        .then(if (selected) Modifier else Modifier.border(1.8.dp, Color(0x4D3C3C43), CircleShape)), contentAlignment = Alignment.Center) {
                        if (selected) LIcon(R.drawable.ic_check, Color.White, 14.dp)
                    }
                    Spacer(Modifier.width(12.dp))
                }
                if (name == null) Box(Modifier.size(50.dp).clip(CircleShape).background(D.Avatars[1].first), contentAlignment = Alignment.Center) {
                    LIcon(R.drawable.ic_user_round, D.Avatars[1].second, 26.dp)
                } else Box(Modifier.size(50.dp).clip(CircleShape).background(pal.first), contentAlignment = Alignment.Center) {
                    Text(name.trim().take(1), fontFamily = Plex, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, color = pal.second)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(name ?: number, fontFamily = Plex, fontWeight = FontWeight.SemiBold, fontSize = 16.5.sp, color = nameColor, maxLines = 1,
                            overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        Text(" (${g.cnt})", fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = 16.5.sp, color = c.secondary, maxLines = 1)
                    }
                    Row(Modifier.padding(top = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        LIcon(typeIcon(lastG), typeColor(lastG), 13.dp)
                        Spacer(Modifier.width(5.dp))
                        Text(sub, fontFamily = Plex, fontSize = 13.sp, color = subColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Spacer(Modifier.width(12.dp))
                Text(Fmt.time(g.lastDate), fontFamily = Plex, fontSize = 13.5.sp, color = c.secondary, maxLines = 1)
                if (!selecting) {
                    Spacer(Modifier.width(12.dp))
                    Box(Modifier.size(34.dp).clip(CircleShape).background(c.gold.copy(alpha = 0.10f)).clickable(onClick = onInfo), contentAlignment = Alignment.Center) {
                        LIcon(R.drawable.ic_info, c.gold, 20.dp, "تفاصيل")
                    }
                    Box(Modifier.size(width = 26.dp, height = 34.dp).offset(x = 6.dp).clickable(onClick = onToggle), contentAlignment = Alignment.Center) {
                        LIcon(R.drawable.ic_chevron_down, c.secondary, 20.dp, if (expanded) "طي" else "توسيع", Modifier.rotate(rot))
                    }
                }
            }
            if (!isLast && !expanded) Box(Modifier.align(Alignment.BottomEnd).fillMaxWidth().padding(start = 0.dp, end = 62.dp).height(1.dp).background(D.Sep))
        }
        if (expanded && !selecting) HomePanel(g, loadCalls)
    }
}

@Composable
private fun HomePanel(g: GroupRow, loadCalls: suspend (Int) -> List<CallRow>) {
    val c = LocalMyLog.current
    var limit by remember { mutableStateOf(30) }
    val rows by produceState<List<CallRow>?>(null, limit, g.cnt, g.lastDate) { value = loadCalls(limit) }
    Column(Modifier.fillMaxWidth().padding(bottom = 6.dp).clip(RoundedCornerShape(18.dp)).background(D.Fill).padding(horizontal = 14.dp, vertical = 2.dp)
        .heightIn(max = 158.dp).verticalScroll(rememberScrollState())) {
        rows?.forEachIndexed { i, r ->
            val t = TypeGroup.of(r.type)
            if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(D.Sep))
            Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(28.dp).clip(CircleShape).background(typeColor(t).copy(alpha = 0.10f)), contentAlignment = Alignment.Center) {
                    LIcon(typeIcon(t), typeColor(t), 15.dp)
                }
                Spacer(Modifier.width(10.dp))
                Text(Fmt.weekday(r.date), fontFamily = Plex, fontWeight = FontWeight.Medium, fontSize = 13.5.sp, color = c.text, modifier = Modifier.width(50.dp), maxLines = 1)
                Text(Fmt.date(r.date).split("/").reversed().joinToString("/"), fontFamily = Inter, fontSize = 13.sp, color = c.secondary, modifier = Modifier.width(76.dp), maxLines = 1)
                Box(Modifier.weight(1f)) {
                    val sim = r.simLabel ?: r.simSlot?.let { "SIM $it" }
                    if (sim != null) Text(sim, fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, color = c.gold,
                        modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(c.gold.copy(alpha = 0.12f)).padding(horizontal = 8.dp, vertical = 2.dp))
                }
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text(Fmt.callDuration(r.type, r.duration), fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = c.text)
                }
            }
        }
    }
}

/** Floating glass tab bar, as designed. */
@Composable
fun FloatingTabBar(items: List<Triple<String, Int, Boolean>>, onClick: (Int) -> Unit, modifier: Modifier = Modifier) {
    val c = LocalMyLog.current
    Row(
        modifier.navigationBarsPadding().padding(start = 22.dp, end = 22.dp, bottom = 14.dp).fillMaxWidth().height(68.dp)
            .glass(RoundedCornerShape(34.dp), 14).padding(7.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        items.forEachIndexed { i, (label, icon, selected) ->
            val tint = if (selected) c.gold else c.secondary
            Column(
                Modifier.weight(1f).height(54.dp).clip(RoundedCornerShape(27.dp)).background(if (selected) Color(0x29767680) else Color.Transparent)
                    .clickable { onClick(i) },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                LIcon(icon, tint, 24.dp)
                Text(label, fontFamily = Plex, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium, fontSize = 10.5.sp, color = tint, modifier = Modifier.padding(top = 3.dp))
            }
        }
    }
}

/** Floating jump control (arrow, optional counter). */
@Composable
fun FloatArrow(icon: Int, desc: String, count: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = LocalMyLog.current
    Row(modifier.height(44.dp).glass(RoundedCornerShape(22.dp), 6).clickable(onClick = onClick).widthIn(min = 44.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center) {
        LIcon(icon, c.text, 22.dp, desc)
        if (count > 0) { Spacer(Modifier.width(8.dp)); Text("$count", fontFamily = Inter, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = c.gold) }
    }
}



@Composable
fun HomeEmpty(icon: Int, tint: Color, title: String, sub: String, button: String?, onButton: () -> Unit, modifier: Modifier = Modifier) {
    val c = LocalMyLog.current
    Column(modifier.fillMaxWidth().padding(horizontal = 40.dp, vertical = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(96.dp).clip(CircleShape).background(tint.copy(alpha = 0.10f)), contentAlignment = Alignment.Center) { LIcon(icon, tint, 44.dp) }
        Text(title, fontFamily = Plex, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = c.text, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 22.dp))
        Text(sub, fontFamily = Plex, fontSize = 14.5.sp, color = c.secondary, textAlign = TextAlign.Center, lineHeight = 24.sp, modifier = Modifier.padding(top = 8.dp))
        if (button != null) Box(Modifier.padding(top = 22.dp).height(46.dp).clip(RoundedCornerShape(23.dp)).background(c.gold).clickable(onClick = onButton).padding(horizontal = 28.dp), contentAlignment = Alignment.Center) {
            Text(button, fontFamily = Plex, fontWeight = FontWeight.SemiBold, fontSize = 15.5.sp, color = Color.White)
        }
    }
}

@Composable
fun SelectionHeader(count: Int, duration: Long, onCancel: () -> Unit, onSelectAll: () -> Unit) {
    val c = LocalMyLog.current
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.height(42.dp).glass(RoundedCornerShape(21.dp)).clickable(onClick = onCancel).padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
            Text("إلغاء", fontFamily = Plex, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = c.text)
        }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(when (count) { 1 -> "مكالمة واحدة محددة"; 2 -> "مكالمتان محددتان"; in 3..10 -> "$count مكالمات محددة"; else -> "$count مكالمة محددة" }, fontFamily = Plex, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = c.text)
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(Fmt.hms(duration), fontFamily = Inter, fontSize = 12.5.sp, color = c.secondary)
            }
        }
        Box(Modifier.height(42.dp).glass(RoundedCornerShape(21.dp)).clickable(onClick = onSelectAll).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
            Text("تحديد الكل", fontFamily = Plex, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = c.gold)
        }
    }
}

@Composable
fun FloatingActions(items: List<Triple<String, Int, () -> Unit>>, modifier: Modifier = Modifier) {
    val c = LocalMyLog.current
    Row(modifier.navigationBarsPadding().padding(start = 22.dp, end = 22.dp, bottom = 14.dp).fillMaxWidth().height(68.dp).glass(RoundedCornerShape(34.dp), 14).padding(7.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        items.forEach { (label, icon, click) ->
            Column(Modifier.weight(1f).height(54.dp).clip(RoundedCornerShape(27.dp)).clickable(onClick = click), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                LIcon(icon, c.text, 24.dp)
                Text(label, fontFamily = Plex, fontWeight = FontWeight.SemiBold, fontSize = 10.5.sp, color = c.text, modifier = Modifier.padding(top = 3.dp))
            }
        }
    }
}
