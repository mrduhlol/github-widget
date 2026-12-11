package com.example.githubwidget.ui.theme

import android.app.Activity
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.ColorUtils
import androidx.core.view.WindowCompat
import com.example.githubwidget.data.Repository
import com.example.githubwidget.design.Palettes

/**
 * Material Design 3 Expressive (MD3E) motion physics tokens.
 * - Spatial springs carry subtle bounce for shape, scale, and position changes.
 * - Effects springs are critically damped (no overshoot) for color and opacity.
 */
object ExpressiveMotion {
    fun <T> fastSpatial(): SpringSpec<T> = spring(dampingRatio = 0.6f, stiffness = 800f)
    fun <T> defaultSpatial(): SpringSpec<T> = spring(dampingRatio = 0.8f, stiffness = 380f)
    fun <T> slowSpatial(): SpringSpec<T> = spring(dampingRatio = 0.8f, stiffness = 200f)
    fun <T> fastEffects(): SpringSpec<T> = spring(dampingRatio = 1f, stiffness = 3800f)
    fun <T> defaultEffects(): SpringSpec<T> = spring(dampingRatio = 1f, stiffness = 1600f)
    fun <T> slowEffects(): SpringSpec<T> = spring(dampingRatio = 1f, stiffness = 800f)
}

/**
 * Extra colors Material doesn't have slots for. Read them with
 * `AppTheme.colors.success` etc.
 */
data class ExtraColors(
    /** Screen background behind cards. */
    val canvas: Color,
    /** Card surface. */
    val card: Color,
    /** Slightly raised element inside a card (chips, tiles, segmented track). */
    val raised: Color,
    val hairline: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val success: Color,
    val warning: Color,
    val danger: Color,
    /** The 5 GitHub green levels for decorative graphs in the app UI. */
    val graph: List<Color>,
    val isDark: Boolean,
)

private val LightExtra = ExtraColors(
    canvas = Color(0xFFF1F2ED),
    card = Color(0xFFFFFFFF),
    raised = Color(0xFFF0F2ED),
    hairline = Color(0xFFD7DCD4),
    textPrimary = Color(0xFF1C241F),
    textSecondary = Color(0xFF566159),
    textTertiary = Color(0xFF626D65),
    success = Color(0xFF1A7F37),
    warning = Color(0xFF9A6700),
    danger = Color(0xFFCF222E),
    graph = listOf(Color(0xFFEFF2F5), Color(0xFF9BE9A8), Color(0xFF40C463), Color(0xFF30A14E), Color(0xFF216E39)),
    isDark = false,
)

private val DarkExtra = ExtraColors(
    canvas = Color(0xFF0C0E10),
    card = Color(0xFF171A1C),
    raised = Color(0xFF222729),
    hairline = Color(0xFF353C3B),
    textPrimary = Color(0xFFF2F5F0),
    textSecondary = Color(0xFFAAB5AE),
    textTertiary = Color(0xFF9CA89F),
    success = Color(0xFF3FB950),
    warning = Color(0xFFD29922),
    danger = Color(0xFFF85149),
    graph = listOf(Color(0xFF1D232C), Color(0xFF0E4429), Color(0xFF006D32), Color(0xFF26A641), Color(0xFF39D353)),
    isDark = true,
)

private fun scheme(x: ExtraColors, accent: Color?): ColorScheme {
    val base = if (x.isDark) darkColorScheme() else lightColorScheme()
    val primaryContainer = accent?.let { lerp(x.card, it, if (x.isDark) .16f else .13f) }
        ?: if (x.isDark) Color(0xFF033A16) else Color(0xFFDAFBE1)
    val primary = accent?.let {
        val contrastSurface = listOf(x.raised, primaryContainer).let { surfaces ->
            if (x.isDark) surfaces.maxBy { ColorUtils.calculateLuminance(it.toArgb()) }
            else surfaces.minBy { ColorUtils.calculateLuminance(it.toArgb()) }
        }
        readableAccent(it, contrastSurface, x.isDark)
    } ?: x.success
    val onPrimary = if (x.isDark) x.canvas else Color.White
    val onPrimaryContainer = if (accent != null) x.textPrimary else if (x.isDark) Color(0xFFCFF7D3) else Color(0xFF0A3618)
    val surfaceLowest = if (x.isDark) lerp(x.canvas, Color.Black, 0.25f) else Color.White
    val surfaceLow = lerp(x.canvas, x.card, 0.78f)
    val surfaceHigh = lerp(x.card, x.raised, 0.55f)
    val tertiary = if (x.isDark) Color(0xFF79C0FF) else Color(0xFF0969DA)
    val tertiaryContainer = lerp(x.card, tertiary, if (x.isDark) 0.18f else 0.12f)
    return base.copy(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        secondary = primary,
        onSecondary = onPrimary,
        secondaryContainer = surfaceHigh,
        onSecondaryContainer = x.textPrimary,
        tertiary = tertiary,
        onTertiary = if (x.isDark) x.canvas else Color.White,
        tertiaryContainer = tertiaryContainer,
        onTertiaryContainer = x.textPrimary,
        background = x.canvas,
        onBackground = x.textPrimary,
        surface = x.card,
        onSurface = x.textPrimary,
        surfaceVariant = x.raised,
        onSurfaceVariant = x.textSecondary,
        surfaceContainerLowest = surfaceLowest,
        surfaceContainerLow = surfaceLow,
        surfaceContainer = x.card,
        surfaceContainerHigh = surfaceHigh,
        surfaceContainerHighest = x.raised,
        outline = x.hairline,
        outlineVariant = lerp(x.card, x.hairline, 0.65f),
        error = x.danger,
        inverseSurface = x.textPrimary,
        inverseOnSurface = x.card,
        surfaceTint = primary,
    )
}

private fun readableAccent(accent: Color, surface: Color, dark: Boolean): Color {
    val background = surface.toArgb()
    val source = accent.toArgb()
    if (ColorUtils.calculateContrast(source, background) >= 4.5) return accent
    val endpoint = if (dark) Color.White else Color.Black
    var low = 0
    var high = 255
    while (low < high) {
        val middle = (low + high) / 2
        val candidate = ColorUtils.blendARGB(source, endpoint.toArgb(), middle / 255f)
        if (ColorUtils.calculateContrast(candidate, background) >= 4.5) high = middle else low = middle + 1
    }
    return Color(ColorUtils.blendARGB(source, endpoint.toArgb(), high / 255f))
}

private val systemSans = FontFamily.SansSerif

private fun appTypography(display: FontFamily): Typography = Typography(
    displaySmall = TextStyle(fontFamily = display, fontWeight = FontWeight.Bold, fontSize = 34.sp, lineHeight = 40.sp, letterSpacing = (-0.5).sp),
    headlineMedium = TextStyle(fontFamily = display, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.3).sp),
    headlineSmall = TextStyle(fontFamily = display, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 28.sp),
    titleLarge = TextStyle(fontFamily = display, fontWeight = FontWeight.SemiBold, fontSize = 19.sp, lineHeight = 24.sp),
    titleMedium = TextStyle(fontFamily = display, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontFamily = display, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = systemSans, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = systemSans, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = systemSans, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontFamily = systemSans, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontFamily = systemSans, fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 18.sp),
    labelSmall = TextStyle(fontFamily = systemSans, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 0.4.sp),
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

val LocalExtraColors = staticCompositionLocalOf { DarkExtra }

object AppTheme {
    val colors: ExtraColors @Composable get() = LocalExtraColors.current
}

@Composable
fun GhTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val context = LocalContext.current
    val design by Repository.design.collectAsState()
    val palette = Palettes.palette(context, design, dark)
    val accent = Color(ColorUtils.setAlphaComponent(palette.accent, 255)).takeUnless { palette.id == Palettes.DEFAULT_ID }
    val base = if (dark) DarkExtra else LightExtra
    val extra = remember(base, accent) {
        if (accent == null) base else base.copy(
            canvas = lerp(base.canvas, accent, if (dark) .08f else .04f),
            card = lerp(base.card, accent, if (dark) .10f else .05f),
            raised = lerp(base.raised, accent, if (dark) .10f else .06f),
            hairline = lerp(base.hairline, accent, .19f),
            textSecondary = lerp(base.textSecondary, accent, if (dark) .12f else .06f),
        )
    }
    val colorScheme = remember(extra, accent) { scheme(extra, accent) }
    val display = remember(context) {
        val asset = "fonts/SpaceGrotesk-Variable.ttf"
        fun face(weight: FontWeight) = Font(
            path = asset,
            assetManager = context.assets,
            weight = weight,
            variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)),
        )
        FontFamily(
            face(FontWeight.Normal),
            face(FontWeight.Medium),
            face(FontWeight.SemiBold),
            face(FontWeight.Bold),
            face(FontWeight.ExtraBold),
        )
    }
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !dark
            controller.isAppearanceLightNavigationBars = !dark
        }
    }
    androidx.compose.runtime.CompositionLocalProvider(LocalExtraColors provides extra) {
        MaterialTheme(colorScheme = colorScheme, typography = appTypography(display), shapes = AppShapes, content = content)
    }
}
