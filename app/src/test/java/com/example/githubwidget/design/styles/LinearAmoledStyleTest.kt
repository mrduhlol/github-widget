package com.example.githubwidget.design.styles

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import androidx.core.graphics.ColorUtils
import com.example.githubwidget.design.Palettes
import com.example.githubwidget.design.WidgetDesign
import com.example.githubwidget.design.WidgetStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LinearAmoledStyleTest {
    private val design = WidgetDesign().let { it.withStyle(it.layout, WidgetStyle.LINEAR_AMOLED) }

    @Test
    fun darkTokens() {
        assertTokens(true, Color.BLACK, 0xFF2ECC71.toInt())
    }

    @Test
    fun lightTokens() {
        assertTokens(false, 0xFFFAFAFA.toInt(), 0xFF1A7F37.toInt())
    }

    private fun assertTokens(dark: Boolean, card: Int, accent: Int) {
        val tokens = tokens(dark)
        assertEquals(card, tokens.cardColor)
        assertEquals(accent, tokens.accent)
        assertEquals(0.75f, tokens.borderWidthDp, 0f)
        assertEquals(16f, requireNotNull(tokens.cornerRadiusOverrideDp), 0f)
        assertEquals(0.22f, requireNotNull(tokens.cellRadiusFractionOverride), 0f)
        assertTrue(ColorUtils.calculateContrast(tokens.textPrimary, card) >= 4.5)

        val levels = requireNotNull(tokens.levelsOverride)
        assertEquals(5, levels.size)
        assertEquals(accent, levels.last())
        val contrasts = levels.map { ColorUtils.calculateContrast(it, card) }
        assertTrue(contrasts.zipWithNext().all { (lower, higher) -> lower < higher })
        assertTrue(levels.drop(1).all { Color.green(it) > maxOf(Color.red(it), Color.blue(it)) })
    }

    @Test
    fun canvasDrawingRespectsOpacity() {
        for (dark in listOf(true, false)) {
            val tokens = tokens(dark)
            val bitmap = Bitmap.createBitmap(96, 64, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            val bounds = RectF(2f, 2f, 94f, 62f)
            val translucent = design.copy(opacity = 50)
            val transparent = design.copy(opacity = 0)

            LinearAmoledStyle.drawCardBackground(canvas, bounds, 16f, 1f, transparent, tokens)
            LinearAmoledStyle.drawCardOverlay(canvas, bounds, 16f, 1f, transparent, tokens)
            assertEquals(Color.TRANSPARENT, bitmap.getPixel(48, 3))
            assertEquals(Color.TRANSPARENT, bitmap.getPixel(48, 32))

            LinearAmoledStyle.drawCardBackground(canvas, bounds, 16f, 1f, translucent, tokens)
            assertEquals(127, Color.alpha(bitmap.getPixel(48, 32)))

            bitmap.eraseColor(Color.TRANSPARENT)
            LinearAmoledStyle.drawCardOverlay(canvas, bounds, 16f, 1f, translucent, tokens)
            val partialHighlight = Color.alpha(bitmap.getPixel(48, 3))
            bitmap.eraseColor(Color.TRANSPARENT)
            LinearAmoledStyle.drawCardOverlay(canvas, bounds, 16f, 1f, design, tokens)
            assertTrue(partialHighlight in 1 until Color.alpha(bitmap.getPixel(48, 3)))

            LinearAmoledStyle.drawTileSurface(canvas, bounds, 16f, 1f, tokens)
        }
    }

    private fun tokens(dark: Boolean) = LinearAmoledStyle.resolveTokens(
        design,
        Palettes.colors(RuntimeEnvironment.getApplication(), design, dark),
        dark,
    )
}
