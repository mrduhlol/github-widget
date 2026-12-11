package com.example.githubwidget.design.styles

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.core.graphics.ColorUtils
import com.example.githubwidget.design.ColorSet
import com.example.githubwidget.design.WidgetDesign
import com.example.githubwidget.design.WidgetStyle
import com.example.githubwidget.design.WidgetStyleRenderer
import com.example.githubwidget.design.WidgetStyleTokens

object NothingMd3eStyle : WidgetStyleRenderer {
    override val style = WidgetStyle.NOTHING_MD3E

    override fun resolveTokens(
        design: WidgetDesign,
        baseColors: ColorSet,
        isDark: Boolean,
    ) = WidgetStyleTokens(
        cardColor = if (isDark) 0xFF141414.toInt() else 0xFFFAFAFA.toInt(),
        surfaceTileColor = if (isDark) 0xFF222222.toInt() else 0xFFF0F0F0.toInt(),
        borderColor = if (isDark) 0xFF383838.toInt() else 0xFFDADADA.toInt(),
        innerBorderColor = if (isDark) 0xFF303030.toInt() else 0xFFE0E0E0.toInt(),
        textPrimary = if (isDark) 0xFFF5F5F5.toInt() else 0xFF171717.toInt(),
        textSecondary = if (isDark) 0xFFB3B3B3.toInt() else 0xFF5C5C5C.toInt(),
        accent = 0xFFD71921.toInt(),
        levelsOverride = if (isDark) {
            intArrayOf(0xFF292929.toInt(), 0xFF606060.toInt(), 0xFF919191.toInt(),
                0xFFC2C2C2.toInt(), 0xFFF5F5F5.toInt())
        } else {
            intArrayOf(0xFFE8E8E8.toInt(), 0xFFA6A6A6.toInt(), 0xFF777777.toInt(),
                0xFF484848.toInt(), 0xFF171717.toInt())
        },
        cornerRadiusOverrideDp = 26f,
        cellRadiusFractionOverride = 0.5f,
        useDotMatrixAccents = true,
        preferDotMatrixNumbers = true,
    )

    override fun drawCardBackground(
        canvas: Canvas,
        bounds: RectF,
        radius: Float,
        scale: Float,
        design: WidgetDesign,
        tokens: WidgetStyleTokens,
    ) {
        val opacity = design.opacity.coerceIn(0, 100)
        if (bounds.isEmpty || opacity == 0) return
        val layer = if (opacity < 100) canvas.saveLayerAlpha(bounds, opacity * 255 / 100) else null
        drawSurface(canvas, bounds, radius, tokens.borderWidthDp * scale, tokens.cardColor, tokens.borderColor)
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
        val opacity = design.opacity.coerceIn(0, 100)
        if (bounds.isEmpty || opacity == 0 || scale <= 0f || !tokens.useDotMatrixAccents) return
        val inset = maxOf(6f * scale, radius * 0.5f)
        val spacing = 3.5f * scale
        val dotRadius = 0.8f * scale
        if (bounds.width() < 2 * inset + 2 * spacing || bounds.height() < 2 * inset + 2 * spacing) return
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ColorUtils.setAlphaComponent(tokens.textPrimary, 42 * opacity / 100)
        }
        for (row in 0..2) {
            for (column in 0..(2 - row)) {
                canvas.drawCircle(
                    bounds.right - inset - column * spacing,
                    bounds.top + inset + row * spacing,
                    dotRadius,
                    paint,
                )
            }
        }
    }

    override fun drawTileSurface(
        canvas: Canvas,
        rect: RectF,
        radius: Float,
        scale: Float,
        tokens: WidgetStyleTokens,
    ) {
        if (rect.isEmpty) return
        drawSurface(canvas, rect, radius, tokens.borderWidthDp * scale, tokens.surfaceTileColor, tokens.innerBorderColor)
    }

    private fun drawSurface(
        canvas: Canvas,
        bounds: RectF,
        radius: Float,
        borderWidth: Float,
        fillColor: Int,
        borderColor: Int,
    ) {
        val maxRadius = minOf(bounds.width(), bounds.height()) / 2f
        val corner = radius.coerceIn(0f, maxRadius)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fillColor }
        canvas.drawRoundRect(bounds, corner, corner, paint)
        if (borderWidth <= 0f || borderWidth >= maxRadius) return
        val inset = borderWidth / 2f
        val border = RectF(bounds).apply { inset(inset, inset) }
        val borderCorner = (corner - inset).coerceAtLeast(0f)
        paint.color = borderColor
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = borderWidth
        canvas.drawRoundRect(border, borderCorner, borderCorner, paint)
    }
}
