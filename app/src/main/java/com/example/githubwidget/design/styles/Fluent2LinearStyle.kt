package com.example.githubwidget.design.styles

import android.graphics.Canvas
import android.graphics.Color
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

object Fluent2LinearStyle : WidgetStyleRenderer {
    override val style = WidgetStyle.FLUENT2_LINEAR

    override fun resolveTokens(design: WidgetDesign, baseColors: ColorSet, isDark: Boolean): WidgetStyleTokens {
        val steel = if (isDark) 0xFF22262D.toInt() else 0xFFE9EDF2.toInt()
        val accent = ColorUtils.setAlphaComponent(baseColors.accent, 255)
        val card = ColorUtils.setAlphaComponent(ColorUtils.blendARGB(steel, accent, .035f), 255)
        return WidgetStyleTokens(
            cardColor = card,
            surfaceTileColor = ColorUtils.setAlphaComponent(ColorUtils.blendARGB(card, Color.WHITE, if (isDark) .055f else .48f), 255),
            borderColor = if (isDark) 0x24FFFFFF else 0x28212C3A,
            innerBorderColor = if (isDark) 0x19FFFFFF else 0x1C212C3A,
            highlightColor = if (isDark) 0x32FFFFFF else 0x75FFFFFF,
            borderWidthDp = .85f,
            textPrimary = if (isDark) 0xFFF2F4F7.toInt() else 0xFF20252C.toInt(),
            textSecondary = baseColors.textSecondary,
            accent = baseColors.accent,
            cornerRadiusOverrideDp = 16f,
            useModularTiles = true,
            paddingScale = 1f,
        )
    }

    override fun drawCardBackground(canvas: Canvas, bounds: RectF, radius: Float, scale: Float,
                                    design: WidgetDesign, tokens: WidgetStyleTokens) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = faded(tokens.cardColor, design.opacity)
        canvas.drawRoundRect(bounds, radius, radius, paint)
        paint.color = faded(tokens.borderColor, design.opacity)
        stroke(canvas, bounds, radius, tokens.borderWidthDp * scale, paint)
    }

    override fun drawCardOverlay(canvas: Canvas, bounds: RectF, radius: Float, scale: Float,
                                 design: WidgetDesign, tokens: WidgetStyleTokens) {
        bevel(canvas, bounds, radius, tokens.borderWidthDp * scale, faded(tokens.highlightColor, design.opacity))
    }

    override fun drawTileSurface(canvas: Canvas, rect: RectF, radius: Float, scale: Float, tokens: WidgetStyleTokens) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = tokens.surfaceTileColor
        canvas.drawRoundRect(rect, radius, radius, paint)
        val width = tokens.borderWidthDp * scale
        paint.color = tokens.innerBorderColor
        stroke(canvas, rect, radius, width, paint)
        bevel(canvas, rect, radius, width, tokens.highlightColor)
    }

    private fun faded(color: Int, opacity: Int) =
        ColorUtils.setAlphaComponent(color, Color.alpha(color) * opacity.coerceIn(0, 100) / 100)

    private fun bevel(canvas: Canvas, rect: RectF, radius: Float, width: Float, color: Int) {
        if (rect.isEmpty || width <= 0f) return
        val depth = radius.coerceAtLeast(width).coerceAtMost(rect.height() / 2)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = LinearGradient(0f, rect.top, 0f, rect.top + depth, color,
            ColorUtils.setAlphaComponent(color, 0), Shader.TileMode.CLAMP)
        stroke(canvas, rect, radius, width, paint)
    }

    private fun stroke(canvas: Canvas, rect: RectF, radius: Float, width: Float, paint: Paint) {
        if (width <= 0f) return
        val inset = width / 2
        val edge = RectF(rect).apply { inset(inset, inset) }
        if (edge.isEmpty) return
        val edgeRadius = (radius - inset).coerceAtLeast(0f)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = width
        canvas.drawRoundRect(edge, edgeRadius, edgeRadius, paint)
    }
}
