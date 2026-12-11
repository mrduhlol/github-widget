package com.example.githubwidget.design.styles

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import com.example.githubwidget.design.ColorSet
import com.example.githubwidget.design.WidgetDesign
import com.example.githubwidget.design.WidgetStyle
import com.example.githubwidget.design.WidgetStyleRenderer
import com.example.githubwidget.design.WidgetStyleTokens

object LinearAmoledStyle : WidgetStyleRenderer {
    override val style = WidgetStyle.LINEAR_AMOLED

    override fun resolveTokens(
        design: WidgetDesign,
        baseColors: ColorSet,
        isDark: Boolean,
    ): WidgetStyleTokens {
        val accent = if (isDark) 0xFF2ECC71.toInt() else 0xFF1A7F37.toInt()
        return WidgetStyleTokens(
            cardColor = if (isDark) Color.BLACK else 0xFFFAFAFA.toInt(),
            surfaceTileColor = if (isDark) 0xFF101211.toInt() else Color.WHITE,
            borderColor = if (isDark) 0x33FFFFFF else 0x22000000,
            innerBorderColor = if (isDark) 0x1FFFFFFF else 0x14000000,
            borderWidthDp = 0.75f,
            highlightColor = if (isDark) 0x24FFFFFF else 0xCCFFFFFF.toInt(),
            textPrimary = if (isDark) 0xFFF4F5F4.toInt() else 0xFF171A18.toInt(),
            textSecondary = if (isDark) 0xFFA4ADA7.toInt() else 0xFF535E57.toInt(),
            accent = accent,
            levelsOverride = if (isDark) {
                intArrayOf(0xFF151C18.toInt(), 0xFF123923.toInt(), 0xFF17613A.toInt(), 0xFF209351.toInt(), accent)
            } else {
                intArrayOf(0xFFE9EEEA.toInt(), 0xFFC3E4CC.toInt(), 0xFF8CC99E.toInt(), 0xFF4EA66A.toInt(), accent)
            },
            cornerRadiusOverrideDp = 16f,
            cellRadiusFractionOverride = 0.22f,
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
        val opacity = design.opacity.coerceIn(0, 100)
        if (opacity == 0 || bounds.isEmpty) return

        val layer = if (opacity < 100) canvas.saveLayerAlpha(bounds, opacity * 255 / 100) else null
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tokens.cardColor }
        canvas.drawRoundRect(bounds, radius, radius, paint)

        val strokeWidth = tokens.borderWidthDp * scale
        val halfStroke = strokeWidth / 2f
        val border = RectF(bounds).apply { inset(halfStroke, halfStroke) }
        if (!border.isEmpty && strokeWidth > 0f) {
            paint.color = tokens.borderColor
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = strokeWidth
            val borderRadius = (radius - halfStroke).coerceAtLeast(0f)
            canvas.drawRoundRect(border, borderRadius, borderRadius, paint)
        }
        if (layer != null) canvas.restoreToCount(layer)
    }

    override fun drawCardOverlay(
        canvas: Canvas,
        bounds: RectF,
        radius: Float,
        scale: Float,
        design: WidgetDesign,
        tokens: WidgetStyleTokens,
    ) {
        val highlightAlpha = Color.alpha(tokens.highlightColor) * design.opacity.coerceIn(0, 100) / 100
        val y = bounds.top + 1.25f * scale
        val inset = maxOf(radius, 2f * scale)
        if (highlightAlpha == 0 || scale <= 0f || bounds.width() <= 2f * inset || y >= bounds.bottom) return

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = tokens.highlightColor
            alpha = highlightAlpha
            strokeWidth = 0.5f * scale
        }
        canvas.drawLine(bounds.left + inset, y, bounds.right - inset, y, paint)
    }

    override fun drawTileSurface(
        canvas: Canvas,
        rect: RectF,
        radius: Float,
        scale: Float,
        tokens: WidgetStyleTokens,
    ) = Unit
}
