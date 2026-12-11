package com.example.githubwidget.design.styles

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import androidx.core.graphics.ColorUtils
import com.example.githubwidget.design.ColorSet
import com.example.githubwidget.design.WidgetDesign
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Md3eBentoStyleTest {
    private val colors = ColorSet(
        card = 0xFFFFFFFF.toInt(), border = 0xFFCCCCCC.toInt(),
        textPrimary = 0xFF222222.toInt(), textSecondary = 0xFF555555.toInt(),
        accent = 0xFF6750A4.toInt(), levels = IntArray(5), isDark = false,
    )

    @Test fun resolvesReadableDistinctLightAndDarkSurfaces() {
        listOf(false, true).forEach { dark ->
            val tokens = Md3eBentoStyle.resolveTokens(WidgetDesign(), colors, dark)
            assertTrue(tokens.useModularTiles)
            assertNotEquals(tokens.cardColor, tokens.surfaceTileColor)
            assertTrue(ColorUtils.calculateContrast(tokens.textPrimary, tokens.cardColor) >= 4.5)
            assertTrue(ColorUtils.calculateContrast(tokens.textPrimary, tokens.surfaceTileColor) >= 4.5)
        }
    }

    @Test fun drawingMethodsExecute() {
        val bitmap = Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val bounds = RectF(8f, 8f, 112f, 112f)
        val design = WidgetDesign(opacity = 70)
        val tokens = Md3eBentoStyle.resolveTokens(design, colors, isDark = false)
        Md3eBentoStyle.drawCardBackground(canvas, bounds, 28f, 1f, design, tokens)
        Md3eBentoStyle.drawCardOverlay(canvas, bounds, 28f, 1f, design, tokens)
        Md3eBentoStyle.drawTileSurface(canvas, RectF(18f, 18f, 102f, 102f), 20f, 1f, tokens)
        assertTrue(bitmap.getPixel(60, 60) != 0)
    }
}
