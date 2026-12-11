package com.example.githubwidget.design

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.core.graphics.ColorUtils
import androidx.test.core.app.ApplicationProvider
import com.example.githubwidget.data.SampleData
import com.example.githubwidget.design.styles.Fluent2LinearStyle
import com.example.githubwidget.design.styles.LinearAmoledStyle
import com.example.githubwidget.design.styles.LiquidGlassBentoStyle
import com.example.githubwidget.design.styles.Md3eBentoStyle
import com.example.githubwidget.design.styles.NothingMd3eStyle
import com.example.githubwidget.widget.ReviewCardPainter
import com.example.githubwidget.widget.WidgetRenderer
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "xxhdpi")
class WidgetStyleIntegrationTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val renderers = mapOf(
        WidgetStyle.NOTHING_MD3E to NothingMd3eStyle,
        WidgetStyle.MD3E_BENTO to Md3eBentoStyle,
        WidgetStyle.LINEAR_AMOLED to LinearAmoledStyle,
        WidgetStyle.LIQUID_GLASS_BENTO to LiquidGlassBentoStyle,
        WidgetStyle.FLUENT2_LINEAR to Fluent2LinearStyle,
    )

    @Test
    fun selectionsRoundTripIndependentlyAndResetOneLayout() {
        val selections = WidgetLayout.entries.take(renderers.size).zip(renderers.keys).toMap()
        val design = selections.entries.fold(WidgetDesign()) { current, (layout, style) ->
            current.withStyle(layout, style)
        }
        val restored = WidgetDesign.fromJson(design.toJson())
        assertEquals(selections, restored.styleByLayout)
        WidgetLayout.entries.forEach { layout ->
            assertEquals(selections[layout] ?: WidgetStyle.DEFAULT, restored.copy(layout = layout).activeStyle)
        }
        val reset = restored.withStyle(WidgetLayout.CLASSIC, WidgetStyle.DEFAULT)
        assertEquals(selections - WidgetLayout.CLASSIC, WidgetDesign.fromJson(reset.toJson()).styleByLayout)
        assertEquals(selections, restored.styleByLayout)
    }

    @Test
    fun missingAndUnknownSelectionsRenderTheDefaultPixels() {
        val legacy = WidgetDesign.fromJson("""{"layout":"NUMBERS"}""")
        val unknown = WidgetDesign.fromJson(
            """{"layout":"NUMBERS","styleByLayout":{"NUMBERS":"future_style","GRAPH":"linear_amoled","future_layout":"MD3E_BENTO"}}""",
        )
        assertEquals(WidgetLayout.NUMBERS, legacy.layout)
        assertEquals(WidgetStyle.DEFAULT, legacy.activeStyle)
        assertEquals(WidgetStyle.DEFAULT, unknown.activeStyle)
        assertEquals(mapOf(WidgetLayout.GRAPH to WidgetStyle.LINEAR_AMOLED), unknown.styleByLayout)
        assertEquals(0, JSONObject(legacy.toJson()).getJSONObject("styleByLayout").length())

        val original = render(WidgetDesign(layout = WidgetLayout.NUMBERS), 170f, 110f, true)
        try {
            for (design in listOf(legacy, unknown)) {
                val fallback = render(design, 170f, 110f, true)
                try {
                    assertTrue("Fallback must yield the default pixels", original.sameAs(fallback))
                } finally {
                    fallback.recycle()
                }
            }
        } finally {
            original.recycle()
        }
    }

    @Test
    fun pickerOptionsResolveToTheExpectedRegisteredRenderers() {
        assertEquals(listOf(WidgetStyle.DEFAULT) + renderers.keys, WidgetStyle.entries.toList())
        assertEquals(renderers.keys.toList(), WidgetStyle.designStyles)
        assertNull(WidgetStyleRegistry.rendererFor(WidgetStyle.DEFAULT))
        renderers.forEach { (style, renderer) ->
            assertSame(style, renderer.style)
            assertSame(renderer, WidgetStyleRegistry.rendererFor(style))
            assertSame(style, WidgetStyle.fromNameOrId(style.id))
        }
        listOf("swiss", "swiss_style", "skeuomorphism", "skeuomorphic").forEach {
            assertSame(WidgetStyle.DEFAULT, WidgetStyle.fromNameOrId(it))
        }
    }

    @Test
    fun primaryAndSecondaryTextMeetNormalTextContrastOnCardAndTile() {
        val design = WidgetDesign(opacity = 100)
        for (dark in listOf(false, true)) {
            val card = if (dark) 0xFF15181C.toInt() else 0xFFF8F9FA.toInt()
            val base = Palettes.colors(context, design, dark, cardOverride = card).copy(
                textPrimary = if (dark) 0xFFF2F4F6.toInt() else 0xFF19212A.toInt(),
                textSecondary = if (dark) 0xFFABB4BE.toInt() else 0xFF53616E.toInt(),
            )
            renderers.forEach { (style, renderer) ->
                val tokens = renderer.resolveTokens(design.withStyle(design.layout, style), base, dark)
                val wallpaper = if (dark) Color.BLACK else Color.WHITE
                val alpha = ((tokens.cardAlphaMultiplier ?: 1f) * 255).toInt()
                val surface = ColorUtils.compositeColors(ColorUtils.setAlphaComponent(tokens.cardColor, alpha), wallpaper)
                val tile = ColorUtils.compositeColors(tokens.surfaceTileColor, surface)
                for ((surfaceName, background) in listOf("card" to surface, "tile" to tile)) {
                    for ((textName, text) in listOf("primary" to tokens.textPrimary, "secondary" to tokens.textSecondary)) {
                        val contrast = ColorUtils.calculateContrast(text, background)
                        assertTrue("$style dark=$dark $textName on $surfaceName has contrast $contrast", contrast >= 4.5)
                    }
                }
            }
        }
    }

    @Test
    fun liveAndRestoredDesignsRenderIdenticalNonEmptyBitmapsAtWidgetSizes() {
        val sizes = listOf(110f to 60f, 240f to 116f, 340f to 260f, 170f to 340f)
        for (layout in WidgetLayout.entries) {
            for (style in WidgetStyle.entries) {
                val live = WidgetDesign(layout = layout).withStyle(layout, style)
                val restored = WidgetDesign.fromJson(live.toJson())
                for ((width, height) in sizes) {
                    for (dark in listOf(false, true)) {
                        val label = "$layout/$style ${width}x$height dark=$dark"
                        val preview = render(live, width, height, dark)
                        try {
                            val runtime = render(restored, width, height, dark)
                            try {
                                val pixelCount = runtime.width * runtime.height
                                assertTrue("$label exceeded the bitmap budget", pixelCount <= 80_000)
                                val pixels = IntArray(pixelCount)
                                runtime.getPixels(pixels, 0, runtime.width, 0, 0, runtime.width, runtime.height)
                                val firstVisible = pixels.firstOrNull { Color.alpha(it) > 0 }
                                assertTrue("$label has no visible content", firstVisible != null)
                                assertTrue("$label has no visible detail", pixels.any { Color.alpha(it) > 0 && it != firstVisible })
                                assertTrue("$label rendered differently after persistence", preview.sameAs(runtime))
                            } finally {
                                runtime.recycle()
                            }
                        } finally {
                            preview.recycle()
                        }
                    }
                }
            }
        }
    }

    private fun render(design: WidgetDesign, width: Float, height: Float, dark: Boolean): Bitmap =
        WidgetRenderer.render(
            context, design, SampleData.userData, null, width, height, dark,
            maxPixels = 80_000,
            inbox = if (design.layout.isReviewWidget) ReviewCardPainter.example else null,
        )
}
