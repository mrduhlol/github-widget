package com.example.githubwidget.design.styles

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import androidx.core.graphics.ColorUtils
import com.example.githubwidget.design.ColorSet
import com.example.githubwidget.design.WidgetDesign
import com.example.githubwidget.design.WidgetStyle
import com.example.githubwidget.design.WidgetStyleRenderer
import com.example.githubwidget.design.WidgetStyleTokens
import kotlin.math.roundToInt

object LiquidGlassBentoStyle : WidgetStyleRenderer {
    override val style = WidgetStyle.LIQUID_GLASS_BENTO

    override fun resolveTokens(design: WidgetDesign, baseColors: ColorSet, isDark: Boolean): WidgetStyleTokens {
        val opacity = design.opacity.coerceIn(0, 100) / 100f
        return WidgetStyleTokens(
            cardColor = if (isDark) 0xFF141C28.toInt() else 0xFFF4F8FF.toInt(),
            surfaceTileColor = ColorUtils.setAlphaComponent(
                if (isDark) 0xFF222D3D.toInt() else 0xFFFFFFFF.toInt(),
                (opacity * (if (isDark) 72 else 124)).roundToInt(),
            ),
            borderColor = ColorUtils.setAlphaComponent(
                if (isDark) 0xFFFFFFFF.toInt() else 0xFF1D2D44.toInt(),
                (opacity * (if (isDark) 72 else 44)).roundToInt(),
            ),
            innerBorderColor = ColorUtils.setAlphaComponent(
                0xFFFFFFFF.toInt(),
                (opacity * (if (isDark) 58 else 160)).roundToInt(),
            ),
            borderWidthDp = 1.25f,
            highlightColor = ColorUtils.setAlphaComponent(
                0xFFFFFFFF.toInt(),
                (opacity * (if (isDark) 175 else 235)).roundToInt(),
            ),
            textPrimary = if (isDark) 0xFFFFFFFF.toInt() else 0xFF0E1726.toInt(),
            textSecondary = if (isDark) 0xFFD4DFEE.toInt() else 0xFF3E4E66.toInt(),
            accent = baseColors.accent,
            cornerRadiusOverrideDp = 28f,
            cardAlphaMultiplier = 0.42f,
            useModularTiles = true,
        )
    }

    override fun drawCardBackground(
        canvas: Canvas,
        bounds: RectF,
        radius: Float,
        scale: Float,
        design: WidgetDesign,
        tokens: WidgetStyleTokens,
    ) {
        val alpha = design.opacity.coerceIn(0, 100) / 100f * (tokens.cardAlphaMultiplier ?: 1f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ColorUtils.setAlphaComponent(tokens.cardColor, (alpha * 255).roundToInt())
        }
        canvas.drawRoundRect(bounds, radius, radius, paint)

        val width = tokens.borderWidthDp * scale
        val outline = RectF(bounds).apply { inset(width / 2, width / 2) }
        paint.color = tokens.borderColor
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = width
        val outlineRadius = (radius - width / 2).coerceAtLeast(0f)
        canvas.drawRoundRect(outline, outlineRadius, outlineRadius, paint)
    }

    override fun drawCardOverlay(
        canvas: Canvas,
        bounds: RectF,
        radius: Float,
        scale: Float,
        design: WidgetDesign,
        tokens: WidgetStyleTokens,
    ) = drawGlassHighlights(canvas, bounds, radius, scale, tokens.highlightColor)

    override fun drawTileSurface(
        canvas: Canvas,
        rect: RectF,
        radius: Float,
        scale: Float,
        tokens: WidgetStyleTokens,
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tokens.surfaceTileColor }
        canvas.drawRoundRect(rect, radius, radius, paint)
        drawGlassHighlights(canvas, rect, radius, scale, tokens.highlightColor)
    }

    private fun drawGlassHighlights(canvas: Canvas, bounds: RectF, radius: Float, scale: Float, highlight: Int) {
        val highlightAlpha = highlight ushr 24
        if (bounds.isEmpty || highlightAlpha == 0) return

        val clear = ColorUtils.setAlphaComponent(highlight, 0)
        // 1. Subtle top-left-to-center optical lens sheen (iOS Liquid Glass dome reflection)
        val topSheen = ColorUtils.setAlphaComponent(highlight, (highlightAlpha * 0.24f).roundToInt())
        val midSheen = ColorUtils.setAlphaComponent(highlight, (highlightAlpha * 0.05f).roundToInt())
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                bounds.left, bounds.top, bounds.right, bounds.bottom,
                intArrayOf(topSheen, midSheen, clear, ColorUtils.setAlphaComponent(highlight, (highlightAlpha * 0.09f).roundToInt())),
                floatArrayOf(0f, 0.38f, 0.72f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRoundRect(bounds, radius, radius, paint)

        // 2. Crisp Fresnel specular rim wrapping top-left & bottom-right glass edge
        val rimWidth = (1.25f * scale).coerceAtLeast(1f)
        if (scale <= 0f) return
        val rim = RectF(bounds).apply { inset(rimWidth / 2f, rimWidth / 2f) }
        if (rim.isEmpty) return
        val rimRadius = (radius - rimWidth / 2f).coerceAtLeast(0f)
        val brightRim = ColorUtils.setAlphaComponent(highlight, highlightAlpha)
        val softRim = ColorUtils.setAlphaComponent(highlight, (highlightAlpha * 0.14f).roundToInt())
        val bounceRim = ColorUtils.setAlphaComponent(highlight, (highlightAlpha * 0.45f).roundToInt())
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = rimWidth
        paint.shader = LinearGradient(
            rim.left, rim.top, rim.right, rim.bottom,
            intArrayOf(brightRim, softRim, softRim, bounceRim),
            floatArrayOf(0f, 0.35f, 0.70f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(rim, rimRadius, rimRadius, paint)
    }
}
