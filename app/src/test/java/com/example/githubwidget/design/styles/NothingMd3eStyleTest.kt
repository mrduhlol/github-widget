package com.example.githubwidget.design.styles

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import androidx.core.graphics.ColorUtils
import com.example.githubwidget.design.ColorSet
import com.example.githubwidget.design.WidgetDesign
import com.example.githubwidget.design.WidgetStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class NothingMd3eStyleTest {
    private val style = NothingMd3eStyle
    private val design = WidgetDesign()
    private val baseColors = ColorSet(
        card = Color.BLUE,
        border = Color.BLUE,
        textPrimary = Color.WHITE,
        textSecondary = Color.WHITE,
        accent = Color.GREEN,
        levels = IntArray(5) { Color.GREEN },
        isDark = false,
    )

    @Test
    fun lightAndDarkTokensUseContrastingMonochromeAndDotMatrix() {
        assertEquals(WidgetStyle.NOTHING_MD3E, style.style)
        for (dark in listOf(false, true)) {
            val tokens = style.resolveTokens(design, baseColors.copy(isDark = dark), dark)
            assertTrue(ColorUtils.calculateContrast(tokens.textPrimary, tokens.cardColor) >= 4.5)
            assertEquals(dark, ColorUtils.calculateLuminance(tokens.cardColor) < 0.5)
            assertEquals(26f, requireNotNull(tokens.cornerRadiusOverrideDp), 0f)
            assertEquals(0.5f, requireNotNull(tokens.cellRadiusFractionOverride), 0f)
            assertTrue(tokens.useDotMatrixAccents)
            assertTrue(tokens.preferDotMatrixNumbers)

            val levels = requireNotNull(tokens.levelsOverride)
            assertEquals(5, levels.size)
            for (level in levels) {
                assertEquals(255, Color.alpha(level))
                assertEquals(Color.red(level), Color.green(level))
                assertEquals(Color.red(level), Color.blue(level))
            }
            assertTrue(levels.toList().zipWithNext().all { (lower, higher) ->
                if (dark) Color.red(lower) < Color.red(higher) else Color.red(lower) > Color.red(higher)
            })
        }
    }

    @Test
    fun paintersHandleEmptySmallAndNormalBounds() {
        val bitmap = Bitmap.createBitmap(80, 80, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val tokens = style.resolveTokens(design, baseColors, false)
        for (size in listOf(0f, 1f, 80f)) {
            bitmap.eraseColor(Color.TRANSPARENT)
            val bounds = RectF(0f, 0f, size, size)
            style.drawCardBackground(canvas, bounds, 26f, 1f, design, tokens)
            style.drawCardOverlay(canvas, bounds, 26f, 1f, design, tokens)
            assertEquals(if (size == 80f) tokens.cardColor else Color.TRANSPARENT, bitmap.getPixel(40, 40))
            style.drawTileSurface(canvas, bounds, 26f, 1f, tokens)
            assertEquals(if (size == 80f) tokens.surfaceTileColor else Color.TRANSPARENT, bitmap.getPixel(40, 40))
        }
    }

    @Test
    fun opacityFadesCardAndCornerMotif() {
        val bitmap = Bitmap.createBitmap(80, 80, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val bounds = RectF(0f, 0f, 80f, 80f)
        val tokens = style.resolveTokens(design, baseColors, false)
        val hidden = design.copy(opacity = 0)
        style.drawCardBackground(canvas, bounds, 26f, 1f, hidden, tokens)
        style.drawCardOverlay(canvas, bounds, 26f, 1f, hidden, tokens)
        assertEquals(Color.TRANSPARENT, bitmap.getPixel(40, 40))
        assertEquals(Color.TRANSPARENT, bitmap.getPixel(66, 13))

        val faded = design.copy(opacity = 50)
        style.drawCardBackground(canvas, bounds, 26f, 1f, faded, tokens)
        assertEquals(127, Color.alpha(bitmap.getPixel(40, 40)))

        bitmap.eraseColor(Color.TRANSPARENT)
        style.drawCardOverlay(canvas, bounds, 26f, 1f, faded, tokens)
        val fadedDot = Color.alpha(bitmap.getPixel(66, 13))
        bitmap.eraseColor(Color.TRANSPARENT)
        style.drawCardOverlay(canvas, bounds, 26f, 1f, design, tokens)
        assertTrue(fadedDot in 1 until Color.alpha(bitmap.getPixel(66, 13)))
    }
}
