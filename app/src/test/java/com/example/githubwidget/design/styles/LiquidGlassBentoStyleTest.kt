package com.example.githubwidget.design.styles

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import androidx.core.graphics.ColorUtils
import androidx.test.core.app.ApplicationProvider
import com.example.githubwidget.design.Palettes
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
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LiquidGlassBentoStyleTest {
    private val renderer = LiquidGlassBentoStyle
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test fun lightTokensMeetContrastRequirement() = assertTokens(isDark = false)

    @Test fun darkTokensMeetContrastRequirement() = assertTokens(isDark = true)

    private fun assertTokens(isDark: Boolean) {
        val design = WidgetDesign()
        val tokens = renderer.resolveTokens(design, Palettes.colors(context, design, isDark), isDark)

        assertEquals(WidgetStyle.LIQUID_GLASS_BENTO, renderer.style)
        assertTrue(tokens.useModularTiles)
        assertEquals(0.42f, checkNotNull(tokens.cardAlphaMultiplier), 0f)
        assertEquals(28f, checkNotNull(tokens.cornerRadiusOverrideDp), 0f)
        assertTrue(Color.alpha(tokens.highlightColor) > 0)
        for (surface in listOf(tokens.cardColor, tokens.surfaceTileColor)) {
            val opaque = ColorUtils.setAlphaComponent(surface, 255)
            assertTrue(ColorUtils.calculateContrast(tokens.textPrimary, opaque) >= 4.5)
        }
    }

    @Test fun canvasDrawsCardAndTileHighlights() {
        val design = WidgetDesign(opacity = 50)
        val tokens = renderer.resolveTokens(design, Palettes.colors(context, design, true), true)
        val bitmap = Bitmap.createBitmap(140, 100, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val card = RectF(0f, 0f, 140f, 100f)
        val tile = RectF(20f, 30f, 120f, 80f)

        renderer.drawCardBackground(canvas, card, 26f, 1f, design, tokens)
        val cardCenter = bitmap.getPixel(70, 50)
        assertEquals(54, Color.alpha(cardCenter))
        val cardEdge = bitmap.getPixel(70, 0)
        renderer.drawCardOverlay(canvas, card, 26f, 1f, design, tokens)
        assertTrue(Color.alpha(bitmap.getPixel(70, 0)) > Color.alpha(cardEdge))

        val tileEdge = bitmap.getPixel(70, 30)
        renderer.drawTileSurface(canvas, tile, 12f, 1f, tokens)
        assertTrue(Color.alpha(bitmap.getPixel(70, 30)) > Color.alpha(tileEdge))
        assertTrue(Color.alpha(bitmap.getPixel(70, 30)) > Color.alpha(bitmap.getPixel(70, 79)))
    }

    @Test fun zeroOpacityLeavesCanvasTransparent() {
        val design = WidgetDesign(opacity = 0)
        val tokens = renderer.resolveTokens(design, Palettes.colors(context, design, false), false)
        val bitmap = Bitmap.createBitmap(80, 80, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val bounds = RectF(0f, 0f, 80f, 80f)

        renderer.drawCardBackground(canvas, bounds, 26f, 1f, design, tokens)
        renderer.drawCardOverlay(canvas, bounds, 26f, 1f, design, tokens)
        renderer.drawTileSurface(canvas, RectF(10f, 10f, 70f, 70f), 12f, 1f, tokens)

        val pixels = IntArray(80 * 80)
        bitmap.getPixels(pixels, 0, 80, 0, 0, 80, 80)
        assertTrue(pixels.all { it == Color.TRANSPARENT })
    }
}
