package com.mycalllog.app.ui

import android.net.Uri
import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mycalllog.app.R
import com.mycalllog.app.archive.HealthState
import com.mycalllog.app.data.TypeGroup
import com.mycalllog.app.ui.theme.LocalMyLog
import com.mycalllog.app.ui.theme.Motion
import com.mycalllog.app.ui.theme.TypeScale
import com.mycalllog.app.ui.theme.dur

@Composable
fun LIcon(@DrawableRes res: Int, tint: Color = LocalMyLog.current.text, size: Dp = 22.dp, desc: String? = null, modifier: Modifier = Modifier) {
    Icon(painterResource(res), contentDescription = desc, tint = tint, modifier = modifier.size(size))
}

fun typeIcon(g: TypeGroup) = when (g) {
    TypeGroup.IN -> R.drawable.ic_arrow_down_left
    TypeGroup.OUT -> R.drawable.ic_arrow_up_right
    TypeGroup.MISSED -> R.drawable.ic_phone_missed
    TypeGroup.REJECTED -> R.drawable.ic_phone_off
    TypeGroup.BLOCKED -> R.drawable.ic_ban
    TypeGroup.OTHER -> R.drawable.ic_circle_help
}

/** 48dp touch target icon button. */
@Composable
fun IconBtn(@DrawableRes res: Int, desc: String, tint: Color = LocalMyLog.current.text, size: Dp = 22.dp, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = desc, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { LIcon(res, tint, size, desc) }
}

enum class BtnKind { PRIMARY, SECONDARY, TERTIARY }

@Composable
fun MyLogButton(text: String, modifier: Modifier = Modifier, kind: BtnKind = BtnKind.PRIMARY, enabled: Boolean = true,
                @DrawableRes icon: Int? = null, onClick: () -> Unit) {
    val c = LocalMyLog.current
    val bg = when { !enabled -> c.surface; kind == BtnKind.PRIMARY -> c.gold; else -> Color.Transparent }
    val fg = when { !enabled -> c.secondary; kind == BtnKind.PRIMARY -> if (c.isDark) Color(0xFF191B1E) else Color.White; else -> c.gold }
    Row(
        modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(8.dp)).background(bg)
            .then(if (kind == BtnKind.SECONDARY) Modifier.border(1.dp, if (enabled) c.gold else c.border, RoundedCornerShape(8.dp)) else Modifier)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center
    ) {
        if (icon != null) { LIcon(icon, fg, 18.dp); Spacer(Modifier.width(8.dp)) }
        Text(text, style = TypeScale.button, color = fg, maxLines = 1)
    }
}

@Composable
fun MyLogSearchBar(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier, trailing: @Composable (() -> Unit)? = null) {
    val c = LocalMyLog.current
    Row(
        modifier.height(48.dp).clip(RoundedCornerShape(8.dp)).background(c.surface).padding(start = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        LIcon(R.drawable.ic_search, c.secondary, 20.dp)
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text(placeholder, style = TypeScale.body, color = c.secondary, maxLines = 1)
            BasicTextField(value, onChange, singleLine = true, textStyle = TypeScale.body.copy(color = c.text),
                cursorBrush = SolidColor(c.gold), modifier = Modifier.fillMaxWidth())
        }
        if (value.isNotEmpty()) IconBtn(R.drawable.ic_x, "مسح البحث", c.secondary, 18.dp) { onChange("") }
        trailing?.invoke()
    }
}

@Composable
fun MyLogFilterChip(text: String, selected: Boolean, @DrawableRes icon: Int? = null, iconTint: Color? = null,
                    removable: Boolean = false, onClick: () -> Unit) {
    val c = LocalMyLog.current
    val bg by animateColorAsState(if (selected) c.gold.copy(alpha = 0.14f) else Color.Transparent, tween(dur(Motion.FILTER)), label = "chip")
    Row(
        Modifier.heightIn(min = 36.dp).clip(RoundedCornerShape(8.dp)).background(bg)
            .border(1.dp, if (selected) c.gold else c.border, RoundedCornerShape(8.dp))
            .clickable(role = Role.Checkbox, onClick = onClick).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) { LIcon(icon, iconTint ?: c.text, 16.dp); Spacer(Modifier.width(6.dp)) }
        Text(text, style = TypeScale.label, color = if (selected) c.gold else c.text, maxLines = 1)
        if (removable) { Spacer(Modifier.width(6.dp)); LIcon(R.drawable.ic_x, c.gold, 14.dp, "إزالة") }
    }
}

@Composable
fun Segmented(options: List<String>, selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    val c = LocalMyLog.current
    Row(modifier.clip(RoundedCornerShape(8.dp)).background(c.surface).padding(3.dp)) {
        options.forEachIndexed { i, s ->
            val sel = i == selected
            val bg by animateColorAsState(if (sel) c.background else Color.Transparent, tween(dur(Motion.TAB)), label = "seg")
            Box(
                Modifier.weight(1f).heightIn(min = 40.dp).clip(RoundedCornerShape(6.dp)).background(bg)
                    .then(if (sel) Modifier.border(1.dp, c.border, RoundedCornerShape(6.dp)) else Modifier)
                    .clickable(role = Role.Tab) { onSelect(i) },
                contentAlignment = Alignment.Center
            ) { Text(s, style = TypeScale.label, color = if (sel) c.gold else c.secondary, maxLines = 1) }
        }
    }
}

@Composable
fun MyLogStatCard(title: String, value: String, modifier: Modifier = Modifier, sub: String? = null, valueColor: Color? = null, onClick: (() -> Unit)? = null) {
    val c = LocalMyLog.current
    Column(
        modifier.clip(RoundedCornerShape(8.dp)).background(c.surface)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(16.dp)
    ) {
        Text(title, style = TypeScale.small, color = c.secondary, maxLines = 1)
        Spacer(Modifier.height(4.dp))
        Text(value, style = TypeScale.kpi.copy(fontSize = TypeScale.kpi.fontSize * 0.75f), color = valueColor ?: c.text, maxLines = 1)
        if (sub != null) Text(sub, style = TypeScale.small, color = c.secondary, maxLines = 2)
    }
}

@Composable
fun Card(modifier: Modifier = Modifier, padding: PaddingValues = PaddingValues(16.dp), content: @Composable ColumnScope.() -> Unit) {
    val c = LocalMyLog.current
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(c.surface).padding(padding), content = content)
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, trailing: @Composable (() -> Unit)? = null) {
    val c = LocalMyLog.current
    Row(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = TypeScale.groupHeader, color = c.secondary, modifier = Modifier.weight(1f))
        trailing?.invoke()
    }
}

@Composable
fun MyLogStatusIndicator(state: HealthState, size: Dp = 22.dp, onClick: () -> Unit) {
    val c = LocalMyLog.current
    val (res, col, label) = when (state) {
        HealthState.OK -> Triple(R.drawable.ic_shield_check, c.success, "الأرشفة طبيعية")
        HealthState.WARN -> Triple(R.drawable.ic_shield_alert, c.warning, "الأرشفة تحتاج انتباه أو قيد الاسترداد")
        HealthState.STOPPED -> Triple(R.drawable.ic_shield_x, c.error, "الأرشفة متوقفة")
    }
    IconBtn(res, label, col, size, onClick)
}

@Composable
fun MyLogEmptyState(@DrawableRes icon: Int, title: String, body: String? = null, action: String? = null, onAction: (() -> Unit)? = null) {
    val c = LocalMyLog.current
    Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        LIcon(icon, c.secondary, 48.dp)
        Spacer(Modifier.height(16.dp))
        Text(title, style = TypeScale.name, color = c.text)
        if (body != null) { Spacer(Modifier.height(6.dp)); Text(body, style = TypeScale.body, color = c.secondary) }
        if (action != null && onAction != null) { Spacer(Modifier.height(16.dp)); MyLogButton(action, kind = BtnKind.SECONDARY, onClick = onAction) }
    }
}

@Composable
fun MyLogProgress(progress: Float?, label: String? = null) {
    val c = LocalMyLog.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        if (label != null) Text(label, style = TypeScale.small, color = c.secondary)
        Spacer(Modifier.height(6.dp))
        if (progress == null) LinearProgressIndicator(Modifier.fillMaxWidth(), color = c.gold, trackColor = c.border)
        else LinearProgressIndicator({ progress }, Modifier.fillMaxWidth(), color = c.gold, trackColor = c.border)
    }
}

@Composable
fun MyLogSettingRow(title: String, sub: String? = null, @DrawableRes icon: Int? = null, checked: Boolean? = null,
                    onCheckedChange: ((Boolean) -> Unit)? = null, trailingText: String? = null, onClick: (() -> Unit)? = null) {
    val c = LocalMyLog.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .then(if (onClick != null || onCheckedChange != null) Modifier.clickable {
                if (checked != null && onCheckedChange != null) onCheckedChange(!checked) else onClick?.invoke()
            } else Modifier).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) { LIcon(icon, c.secondary, 22.dp); Spacer(Modifier.width(16.dp)) }
        Column(Modifier.weight(1f)) {
            Text(title, style = TypeScale.name.copy(fontSize = TypeScale.name.fontSize * 0.95f), color = c.text)
            if (sub != null) Text(sub, style = TypeScale.small, color = c.secondary)
        }
        if (trailingText != null) Text(trailingText, style = TypeScale.label, color = c.gold)
        if (checked != null) Switch(checked, onCheckedChange, colors = SwitchDefaults.colors(checkedTrackColor = c.gold, checkedThumbColor = Color.White))
    }
}

@Composable
fun Divider() = HorizontalDivider(thickness = 1.dp, color = LocalMyLog.current.border)

@Composable
fun TagPill(name: String, color: Int) {
    val col = Color(color)
    Text(name, style = TypeScale.small, color = col, maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(col.copy(alpha = 0.14f)).padding(horizontal = 6.dp, vertical = 1.dp))
}

/** Contact photo from the system, or initials/placeholder. */
@Composable
fun Avatar(photoUri: String?, name: String?, size: Dp) {
    val c = LocalMyLog.current
    val ctx = LocalContext.current
    val bmp = remember(photoUri) {
        photoUri?.let { u ->
            runCatching { ctx.contentResolver.openInputStream(Uri.parse(u))?.use { android.graphics.BitmapFactory.decodeStream(it) } }.getOrNull()
        }
    }
    Box(Modifier.size(size).clip(CircleShape).background(c.surface).border(1.dp, c.border, CircleShape), contentAlignment = Alignment.Center) {
        if (bmp != null) Image(bmp.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else if (!name.isNullOrBlank()) Text(name.trim().take(1), style = TypeScale.name, color = c.secondary)
        else LIcon(R.drawable.ic_user_round, c.secondary, size * 0.5f)
    }
}

/** Range of [query] inside [text]: plain text match, or digit match ignoring spaces/dashes and a leading 0. */
fun matchRange(text: String, query: String): IntRange? {
    val q = query.trim()
    if (q.isEmpty()) return null
    val i = text.indexOf(q, ignoreCase = true)
    if (i >= 0) return i until i + q.length
    for (d in com.mycalllog.app.data.Normalize.digitPatterns(q)) {
        if (d.length < 2) continue
        val pos = text.indices.filter { text[it].isDigit() }
        val digits = pos.map { text[it] }.joinToString("")
        val j = digits.indexOf(d)
        if (j >= 0) return pos[j]..pos[j + d.length - 1]
    }
    return null
}

@Composable
fun Highlighted(text: String, query: String, style: TextStyle, color: Color, modifier: Modifier = Modifier, maxLines: Int = 1) {
    val c = LocalMyLog.current
    val r = matchRange(text, query)
    val s = androidx.compose.ui.text.buildAnnotatedString {
        append(text)
        if (r != null) addStyle(androidx.compose.ui.text.SpanStyle(color = c.gold, background = c.gold.copy(alpha = 0.14f)), r.first, r.last + 1)
    }
    Text(s, style = style, color = color, maxLines = maxLines, overflow = TextOverflow.Ellipsis, modifier = modifier)
}

val BorderNone = BorderStroke(0.dp, Color.Transparent)
