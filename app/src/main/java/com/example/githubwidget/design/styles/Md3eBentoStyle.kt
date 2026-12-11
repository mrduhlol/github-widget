package com.example.githubwidget.design.styles

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import androidx.core.graphics.ColorUtils
import com.example.githubwidget.design.ColorSet
import com.example.githubwidget.design.WidgetDesign
import com.example.githubwidget.design.WidgetStyle
import com.example.githubwidget.design.WidgetStyleRenderer
import com.example.githubwidget.design.WidgetStyleTokens

/** Expressive tonal surfaces arranged as a set of compact, rounded Bento tiles. */
object Md3eBentoStyle : WidgetStyleRenderer {
    override val style = WidgetStyle.MD3E_BENTO

    override fun resolveTokens(design: WidgetDesign, baseColors: ColorSet, isDark: Boolean): WidgetStyleTokens {
        val neutral = if (isDark) 0xFF19191E.toInt() else 0xFFF7F4F8.toInt()
        val tileNeutral = if (isDark) 0xFF29282F.toInt() else 0xFFFFFEFF.toInt()
        val accent = baseColors.accent
        val card = ColorUtils.blendARGB(neutral, accent, if (isDark) 0.12f else 0.07f)
        val tile = ColorUtils.blendARGB(tileNeutral, accent, if (isDark) 0.17f else 0.035f)
        val primary = if (isDark) 0xFFF3EFF7.toInt() else 0xFF211F24.toInt()
        val secondary = if (isDark) 0xFFC5C0CA.toInt() else 0xFF625F66.toInt()
        return WidgetStyleTokens(
            cardColor = card,
            surfaceTileColor = tile,
            borderColor = ColorUtils.setAlphaComponent(primary, if (isDark) 48 else 28),
            innerBorderColor = ColorUtils.setAlphaComponent(primary, if (isDark) 28 else 20),
            borderWidthDp = 1f,
            textPrimary = primary,
            textSecondary = secondary,
            accent = accent,
            cornerRadiusOverrideDp = 28f,
            useModularTiles = true,
            paddingScale = 1.05f,
        )
    }

    override fun drawCardBackground(canvas: Canvas, bounds: RectF, radius: Float, scale: Float, design: WidgetDesign, tokens: WidgetStyleTokens) {
        val alpha = design.opacity.coerceIn(0, 100) * 255 / 100
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tokens.cardColor; this.alpha = alpha }
        canvas.drawRoundRect(bounds, radius, radius, paint)
        paint.color = tokens.borderColor
        paint.alpha = Color.alpha(tokens.borderColor) * alpha / 255
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = scale.coerceAtLeast(0f)
        canvas.drawRoundRect(bounds, radius, radius, paint)
    }

    override fun drawCardOverlay(canvas: Canvas, bounds: RectF, radius: Float, scale: Float, design: WidgetDesign, tokens: WidgetStyleTokens) {
        val alpha = design.opacity.coerceIn(0, 100) * 18 / 100
        val inset = scale.coerceAtLeast(0f) * 1.5f
        val inner = RectF(bounds.left + inset, bounds.top + inset, bounds.right - inset, bounds.bottom - inset)
        val innerRadius = (radius - inset).coerceAtLeast(0f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = tokens.textPrimary
            this.alpha = alpha
            style = Paint.Style.STROKE
            strokeWidth = scale.coerceAtLeast(0f)
        }
        canvas.drawRoundRect(inner, innerRadius, innerRadius, paint)
    }

    override fun drawTileSurface(canvas: Canvas, rect: RectF, radius: Float, scale: Float, tokens: WidgetStyleTokens) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tokens.surfaceTileColor }
        canvas.drawRoundRect(rect, radius, radius, paint)
        paint.color = tokens.innerBorderColor
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = scale.coerceAtLeast(0f)
        canvas.drawRoundRect(rect, radius, radius, paint)
    }
}
