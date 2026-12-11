package com.example.githubwidget.design.styles

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import androidx.core.graphics.ColorUtils
import com.example.githubwidget.design.Palettes
import com.example.githubwidget.design.WidgetDesign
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
class Fluent2LinearStyleTest {
    private val style = Fluent2LinearStyle
    private val design = WidgetDesign()

    @Test fun bothThemesHaveSubtlyElevatedTilesAndReadableText() {
        for (dark in listOf(false, true)) {
            val base = Palettes.colors(RuntimeEnvironment.getApplication(), design, dark)
            val tokens = style.resolveTokens(design, base, dark)
            assertTrue(tokens.useModularTiles)
            assertEquals(.85f, tokens.borderWidthDp, 0f)
            assertEquals(16f, tokens.cornerRadiusOverrideDp)
            assertEquals(1f, tokens.paddingScale, 0f)
            val card = ColorUtils.calculateLuminance(tokens.cardColor)
            val tile = ColorUtils.calculateLuminance(tokens.surfaceTileColor)
            assertTrue(if (dark) card < .1 else card > .7)
            assertTrue(tile > card && tile - card < .15)
            for (surface in listOf(tokens.cardColor, tokens.surfaceTileColor)) {
                assertTrue(ColorUtils.calculateContrast(tokens.textPrimary, surface) >= 4.5)
            }
        }
    }

    @Test fun cardAndBevelFollowOpacityAndTileDrawsItsOwnSurface() {
        val base = Palettes.colors(RuntimeEnvironment.getApplication(), design, true)
        val tokens = style.resolveTokens(design, base, true)
        val bitmap = Bitmap.createBitmap(80, 64, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val bounds = RectF(0f, 0f, 80f, 64f)
        for (opacity in listOf(0, 50, 100)) {
            bitmap.eraseColor(Color.TRANSPARENT)
            val current = design.copy(opacity = opacity)
            style.drawCardBackground(canvas, bounds, 16f, 2f, current, tokens)
            val edgeBefore = bitmap.getPixel(40, 0)
            style.drawCardOverlay(canvas, bounds, 16f, 2f, current, tokens)
            assertEquals(255 * opacity / 100, Color.alpha(bitmap.getPixel(40, 32)))
            val edge = bitmap.getPixel(40, 0)
            if (opacity == 0) assertEquals(Color.TRANSPARENT, edge)
            else assertTrue(Color.red(edge) > Color.red(edgeBefore))
        }
        style.drawTileSurface(canvas, RectF(10f, 12f, 70f, 52f), 8f, 2f, tokens)
        assertEquals(tokens.surfaceTileColor, bitmap.getPixel(40, 32))
    }
}
