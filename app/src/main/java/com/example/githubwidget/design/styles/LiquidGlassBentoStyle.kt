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
            cardColor = if (isDark) 0xFF151B27.toInt() else 0xFFF4F7FC.toInt(),
            surfaceTileColor = ColorUtils.setAlphaComponent(
                if (isDark) 0xFF283344.toInt() else 0xFFFFFFFF.toInt(),
                (opacity * 153).roundToInt(),
            ),
            borderColor = ColorUtils.setAlphaComponent(
                if (isDark) 0xFFFFFFFF.toInt() else 0xFF26364E.toInt(),
                (opacity * 26).roundToInt(),
            ),
            innerBorderColor = 0,
            highlightColor = ColorUtils.setAlphaComponent(
                0xFFFFFFFF.toInt(),
                (opacity * (if (isDark) 68 else 180)).roundToInt(),
            ),
            textPrimary = if (isDark) 0xFFF5F7FC.toInt() else 0xFF182235.toInt(),
            textSecondary = if (isDark) 0xFFC1CCDE.toInt() else 0xFF4D5B70.toInt(),
            accent = baseColors.accent,
            cornerRadiusOverrideDp = 26f,
            cardAlphaMultiplier = 0.76f,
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

    private fun drawGlassHighlights(canvas: Canvas, bounds: RectF, radius: Float, rimWidth: Float, highlight: Int) {
        val highlightAlpha = highlight ushr 24
        if (bounds.isEmpty || highlightAlpha == 0) return

        val clear = ColorUtils.setAlphaComponent(highlight, 0)
        val sheen = ColorUtils.setAlphaComponent(highlight, highlightAlpha / 4)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                bounds.left, bounds.top, bounds.right, bounds.bottom, sheen, clear, Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRoundRect(bounds, radius, radius, paint)

        if (rimWidth <= 0f) return
        val rim = RectF(bounds).apply { inset(rimWidth / 2, rimWidth / 2) }
        if (rim.isEmpty) return
        val rimRadius = (radius - rimWidth / 2).coerceAtLeast(0f)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = rimWidth
        paint.shader = LinearGradient(
            rim.left, rim.top, rim.left, rim.top + maxOf(rimRadius, rimWidth * 2),
            highlight, clear, Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(rim, rimRadius, rimRadius, paint)
    }
}
