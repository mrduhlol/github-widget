package com.example.githubwidget.design

import android.graphics.Canvas
import android.graphics.RectF
import com.example.githubwidget.design.styles.Fluent2LinearStyle
import com.example.githubwidget.design.styles.LinearAmoledStyle
import com.example.githubwidget.design.styles.LiquidGlassBentoStyle
import com.example.githubwidget.design.styles.Md3eBentoStyle
import com.example.githubwidget.design.styles.NothingMd3eStyle

/**
 * Selectable visual styles for each widget in the Edit Workbench.
 * [DEFAULT] preserves the original GitHub widget look.
 */
enum class WidgetStyle(
    val id: String,
    val label: String,
    val subtitle: String,
) {
    DEFAULT(
        id = "default",
        label = "Default",
        subtitle = "Original GitHub widget look",
    ),
    NOTHING_MD3E(
        id = "nothing_md3e",
        label = "Nothing OS + MD3E",
        subtitle = "Expressive shapes, dot-matrix accents, monochrome",
    ),
    MD3E_BENTO(
        id = "md3e_bento",
        label = "MD3E + Bento",
        subtitle = "Modular rounded tiles, adaptive spacing & colors",
    ),
    LINEAR_AMOLED(
        id = "linear_amoled",
        label = "Linear + AMOLED",
        subtitle = "True black, fine borders, restrained green accents",
    ),
    LIQUID_GLASS_BENTO(
        id = "liquid_glass_bento",
        label = "Liquid Glass + Bento",
        subtitle = "Translucent layered tiles, subtle optical highlights",
    ),
    FLUENT2_LINEAR(
        id = "fluent2_linear",
        label = "Fluent 2 + Linear",
        subtitle = "Refined layered surfaces, precision spacing",
    );

    companion object {
        /** The five selectable design-system styles (excluding [DEFAULT]). */
        val designStyles: List<WidgetStyle> = listOf(
            NOTHING_MD3E,
            MD3E_BENTO,
            LINEAR_AMOLED,
            LIQUID_GLASS_BENTO,
            FLUENT2_LINEAR,
        )

        fun fromNameOrId(raw: String?): WidgetStyle {
            if (raw.isNullOrBlank()) return DEFAULT
            return entries.firstOrNull {
                it.name.equals(raw, ignoreCase = true) || it.id.equals(raw, ignoreCase = true)
            } ?: DEFAULT
        }
    }
}

/**
 * Resolved visual tokens for rendering a widget in a specific [WidgetStyle].
 * Every renderer computes these deterministically from [WidgetDesign], [ColorSet], and [isDark]
 * so both Edit Workbench previews and home-screen widgets render identically.
 */
data class WidgetStyleTokens(
    val cardColor: Int,
    val surfaceTileColor: Int,
    val borderColor: Int,
    val innerBorderColor: Int,
    val borderWidthDp: Float = 1f,
    /** Optional top specular/optical highlight color (0 = none). */
    val highlightColor: Int = 0,
    val textPrimary: Int,
    val textSecondary: Int,
    val accent: Int,
    /** Optional 5-level graph color override ([0] = empty, [1..4] = intensity levels). */
    val levelsOverride: IntArray? = null,
    /** Optional style-characteristic corner radius in dp (null = use design.corners.dp). */
    val cornerRadiusOverrideDp: Float? = null,
    /** Optional graph cell corner radius fraction override (0f..0.5f; null = use design.cellShape). */
    val cellRadiusFractionOverride: Float? = null,
    /** Optional multiplier applied to card alpha for translucent styles (0f..1f; null = 1f). */
    val cardAlphaMultiplier: Float? = null,
    val useDotMatrixAccents: Boolean = false,
    val useModularTiles: Boolean = false,
    val preferDotMatrixNumbers: Boolean = false,
    val paddingScale: Float = 1f,
) {
    /** Applies these tokens onto a base [ColorSet] for downstream painters. */
    fun toColorSet(base: ColorSet): ColorSet = base.copy(
        card = cardColor,
        border = borderColor,
        textPrimary = textPrimary,
        textSecondary = textSecondary,
        accent = accent,
        levels = levelsOverride?.takeIf { it.size == 5 } ?: base.levels,
    )
}

/**
 * Integration contract implemented by each of the five widget styles.
 * All drawing uses Android Canvas primitives compatible with RemoteViews bitmaps.
 */
interface WidgetStyleRenderer {
    val style: WidgetStyle

    /** Resolves style-specific colors, geometry, and surface flags. */
    fun resolveTokens(
        design: WidgetDesign,
        baseColors: ColorSet,
        isDark: Boolean,
    ): WidgetStyleTokens

    /** Draws the widget's outer card background and outer border. */
    fun drawCardBackground(
        canvas: Canvas,
        bounds: RectF,
        radius: Float,
        scale: Float,
        design: WidgetDesign,
        tokens: WidgetStyleTokens,
    )

    /**
     * Draws subtle style accents over the card surface (e.g., optical top-edge highlight,
     * dot-matrix corner motif, or precision hairline) without obscuring content.
     */
    fun drawCardOverlay(
        canvas: Canvas,
        bounds: RectF,
        radius: Float,
        scale: Float,
        design: WidgetDesign,
        tokens: WidgetStyleTokens,
    )

    /** Draws an inner modular tile / layered section surface for Bento & Layered styles. */
    fun drawTileSurface(
        canvas: Canvas,
        rect: RectF,
        radius: Float,
        scale: Float,
        tokens: WidgetStyleTokens,
    )
}

/**
 * Central registry mapping [WidgetStyle] to its [WidgetStyleRenderer].
 * [WidgetStyle.DEFAULT] returns null so the original rendering path is preserved verbatim.
 */
object WidgetStyleRegistry {
    private val renderers: MutableMap<WidgetStyle, WidgetStyleRenderer> = mutableMapOf(
        WidgetStyle.NOTHING_MD3E to NothingMd3eStyle,
        WidgetStyle.MD3E_BENTO to Md3eBentoStyle,
        WidgetStyle.LINEAR_AMOLED to LinearAmoledStyle,
        WidgetStyle.LIQUID_GLASS_BENTO to LiquidGlassBentoStyle,
        WidgetStyle.FLUENT2_LINEAR to Fluent2LinearStyle,
    )

    fun register(renderer: WidgetStyleRenderer) {
        if (renderer.style != WidgetStyle.DEFAULT) {
            renderers[renderer.style] = renderer
        }
    }

    fun rendererFor(style: WidgetStyle): WidgetStyleRenderer? =
        if (style == WidgetStyle.DEFAULT) null else renderers[style]
}
