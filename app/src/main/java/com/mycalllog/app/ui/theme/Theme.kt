package com.mycalllog.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import com.mycalllog.app.R
import com.mycalllog.app.ThemeMode
import com.mycalllog.app.data.TypeGroup

/** Design System v1.0 tokens (spec 6.3). */
@Immutable
data class MyLogColors(
    val background: Color, val surface: Color, val border: Color, val text: Color, val secondary: Color,
    val gold: Color, val incoming: Color, val outgoing: Color, val missed: Color, val rejected: Color,
    val blocked: Color, val unknown: Color, val success: Color, val warning: Color, val error: Color, val info: Color,
    val isDark: Boolean,
) {
    fun type(t: TypeGroup) = when (t) {
        TypeGroup.IN -> incoming; TypeGroup.OUT -> outgoing; TypeGroup.MISSED -> missed
        TypeGroup.REJECTED -> rejected; TypeGroup.BLOCKED -> blocked; TypeGroup.OTHER -> unknown
    }
}

object Brand {
    val SignatureGold = Color(0xFFB58B3A)
    val Graphite = Color(0xFF303338)
    val LogoGradient = listOf(Color(0xFF926018), Color(0xFFD6A43B), Color(0xFFF9DE8B), Color(0xFFC28B28), Color(0xFF926018))
    /** Chart palette independent from type colors. */
    val Chart = listOf(Color(0xFFB58B3A), Color(0xFF3568B8), Color(0xFF23865D), Color(0xFF8E5BB5), Color(0xFFC07826), Color(0xFF2B9BA8), Color(0xFFD14343), Color(0xFF777B82))
}

val LightColors = MyLogColors(
    background = Color(0xFFFFFFFF), surface = Color(0xFFF5F5F6), border = Color(0xFFE5E5E7), text = Color(0xFF191B1E),
    secondary = Color(0xFF656970), gold = Color(0xFF87621F), incoming = Color(0xFF23865D), outgoing = Color(0xFF3568B8),
    missed = Color(0xFFD14343), rejected = Color(0xFFC07826), blocked = Color(0xFF777B82), unknown = Color(0xFF92969D),
    success = Color(0xFF23865D), warning = Color(0xFFC07826), error = Color(0xFFD14343), info = Color(0xFF3568B8), isDark = false,
)
/** Colors of the agreed Home design; applied only inside the Home page. */
val HomeDesignColors = LightColors.copy(
    surface = Color(0xFFEFEFF1), text = Color(0xFF111113), secondary = Color(0xFF8A8A8E),
    incoming = Color(0xFF2E8F5B), outgoing = Color(0xFF2F6FCB), missed = Color(0xFFE0392E), rejected = Color(0xFFB56A00),
    success = Color(0xFF2E9B5E), warning = Color(0xFFB56A00), error = Color(0xFFE0392E), info = Color(0xFF2F6FCB),
)
val DarkColors = MyLogColors(
    background = Color(0xFF141517), surface = Color(0xFF202225), border = Color(0xFF303338), text = Color(0xFFF5F5F5),
    secondary = Color(0xFFA5A8AE), gold = Color(0xFFE8C778), incoming = Color(0xFF61C99B), outgoing = Color(0xFF83ACF4),
    missed = Color(0xFFF18080), rejected = Color(0xFFE0A15A), blocked = Color(0xFFA5A8AE), unknown = Color(0xFF92969D),
    success = Color(0xFF61C99B), warning = Color(0xFFE0A15A), error = Color(0xFFF18080), info = Color(0xFF83ACF4), isDark = true,
)
val AmoledColors = DarkColors.copy(background = Color(0xFF000000), surface = Color(0xFF111111), border = Color(0xFF242424))

val Plex = FontFamily(
    Font(R.font.plex_regular, FontWeight.Normal), Font(R.font.plex_medium, FontWeight.Medium),
    Font(R.font.plex_semibold, FontWeight.SemiBold), Font(R.font.plex_bold, FontWeight.Bold),
)
/** Latin + tabular digits. */
val Inter = FontFamily(
    Font(R.font.inter_400, FontWeight.Normal), Font(R.font.inter_500, FontWeight.Medium),
    Font(R.font.inter_600, FontWeight.SemiBold), Font(R.font.inter_700, FontWeight.Bold),
)

/** Spec 6.4 type scale. */
object TypeScale {
    val title = TextStyle(fontFamily = Plex, fontWeight = FontWeight.SemiBold, fontSize = 24.sp)
    val name = TextStyle(fontFamily = Plex, fontWeight = FontWeight.Medium, fontSize = 16.sp)
    val number = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 13.sp, fontFeatureSettings = "tnum")
    val duration = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = 15.sp, fontFeatureSettings = "tnum")
    val date = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 12.sp, fontFeatureSettings = "tnum")
    val groupHeader = TextStyle(fontFamily = Plex, fontWeight = FontWeight.Medium, fontSize = 13.sp)
    val button = TextStyle(fontFamily = Plex, fontWeight = FontWeight.Medium, fontSize = 14.sp)
    val nav = TextStyle(fontFamily = Plex, fontWeight = FontWeight.Medium, fontSize = 11.sp)
    val kpi = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 32.sp, fontFeatureSettings = "tnum")
    val body = TextStyle(fontFamily = Plex, fontWeight = FontWeight.Normal, fontSize = 14.sp)
    val small = TextStyle(fontFamily = Plex, fontWeight = FontWeight.Normal, fontSize = 12.sp)
    val label = TextStyle(fontFamily = Plex, fontWeight = FontWeight.Medium, fontSize = 13.sp)
}

/** Spec 6.9 Precision Motion (ms). */
object Motion {
    const val PRESS = 80; const val SELECT = 120; const val FILTER = 150; const val TAB = 180; const val EXPAND = 200
    const val CONTEXT = 150; const val SHEET = 250; const val NAV = 220; const val THEME = 200; const val CHART = 400
    const val LOGO = 700
}

val LocalMyLog = staticCompositionLocalOf { LightColors }
val LocalReduceMotion = staticCompositionLocalOf { false }

/** Duration respecting reduce-motion. */
@Composable
fun dur(ms: Int) = if (LocalReduceMotion.current) 0 else ms

@Composable
fun MyLogTheme(mode: ThemeMode, fontScale: Float, reduceMotion: Boolean, content: @Composable () -> Unit) {
    val dark = when (mode) { ThemeMode.SYSTEM -> isSystemInDarkTheme(); ThemeMode.LIGHT -> false; else -> true }
    val c = when { mode == ThemeMode.AMOLED -> AmoledColors; dark -> DarkColors; else -> LightColors }
    val scheme = if (c.isDark) darkColorScheme(
        primary = c.gold, onPrimary = Color(0xFF191B1E), background = c.background, onBackground = c.text,
        surface = c.background, onSurface = c.text, surfaceVariant = c.surface, onSurfaceVariant = c.secondary,
        outline = c.border, outlineVariant = c.border, error = c.error, secondaryContainer = c.surface,
        surfaceContainer = c.surface, surfaceContainerHigh = c.surface, surfaceContainerLow = c.background,
        surfaceContainerHighest = c.surface, surfaceContainerLowest = c.background,
    ) else lightColorScheme(
        primary = c.gold, onPrimary = Color.White, background = c.background, onBackground = c.text,
        surface = c.background, onSurface = c.text, surfaceVariant = c.surface, onSurfaceVariant = c.secondary,
        outline = c.border, outlineVariant = c.border, error = c.error, secondaryContainer = c.surface,
        surfaceContainer = c.surface, surfaceContainerHigh = c.surface, surfaceContainerLow = c.background,
        surfaceContainerHighest = c.surface, surfaceContainerLowest = c.background,
    )
    val base = Typography()
    val typo = Typography(
        bodyLarge = base.bodyLarge.copy(fontFamily = Plex), bodyMedium = base.bodyMedium.copy(fontFamily = Plex),
        bodySmall = base.bodySmall.copy(fontFamily = Plex), titleLarge = TypeScale.title,
        titleMedium = base.titleMedium.copy(fontFamily = Plex, fontWeight = FontWeight.Medium),
        titleSmall = base.titleSmall.copy(fontFamily = Plex), labelLarge = TypeScale.button,
        labelMedium = base.labelMedium.copy(fontFamily = Plex), labelSmall = base.labelSmall.copy(fontFamily = Plex),
        headlineSmall = base.headlineSmall.copy(fontFamily = Plex),
    )
    val d = LocalDensity.current
    CompositionLocalProvider(
        LocalMyLog provides c,
        LocalReduceMotion provides reduceMotion,
        LocalDensity provides Density(d.density, d.fontScale * fontScale),
    ) {
        MaterialTheme(colorScheme = scheme, typography = typo, content = content)
    }
}
