package com.example.githubwidget.ui.stats

import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import com.example.githubwidget.data.Day
import com.example.githubwidget.data.SampleData
import com.example.githubwidget.design.NumberFont
import com.example.githubwidget.design.WidgetDesign
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate

/** Renders the "Share your year" picture to build/share-renders/ for a visual check. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "xxhdpi")
class ShareImageRenderTest {
    @Test
    fun renderStudioPosters() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val out = File("build/share-renders").apply { mkdirs() }
        for (template in ShareTemplate.entries) {
            for (format in ShareFormat.entries) {
                val config = ShareConfig(template = template, format = format)
                val bitmap = ShareImage.render(context, SampleData.userData, null, WidgetDesign(), config = config)
                assertEquals(format.width, bitmap.width)
                assertEquals(format.height, bitmap.height)
                File(out, "${template.name}_${format.name}.png").outputStream().use {
                    check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
                }
                bitmap.recycle()
            }
        }
    }


    @Test
    fun longLabelsStayInsideTheirColumns() {
        val paint = android.text.TextPaint().apply { textSize = 32f; letterSpacing = .08f }
        for (width in listOf(0f, 100f, 320f, 640f)) {
            val label = ShareImage.ellipsize("Wide Name ".repeat(10), paint, width)
            org.junit.Assert.assertTrue(paint.measureText(label) <= width)
        }
    }

    @Test
    fun renderLongNamesAndOptionalSections() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val out = File("build/share-renders").apply { mkdirs() }
        val sample = SampleData.userData
        val data = sample.copy(
            profile = com.example.githubwidget.data.Profile("w".repeat(39), "Wide Name ".repeat(10), ""),
            contributions = sample.contributions.copy(totalLastYear = 123456789),
        )
        for (template in ShareTemplate.entries) {
            for (format in ShareFormat.entries) {
                val config = ShareConfig(
                    template = template, format = format, showStatsStrip = false,
                    showArchetype = false, showBranding = format != ShareFormat.STORY,
                    showProfile = format != ShareFormat.WIDE, showPeakCallout = format != ShareFormat.SQUARE,
                )
                val bmp = ShareImage.render(ctx, data, null, WidgetDesign(), config = config)
                File(out, "edge_${template.name}_${format.name}.png").outputStream().use {
                    check(bmp.compress(Bitmap.CompressFormat.PNG, 100, it))
                }
                bmp.recycle()
            }
        }
    }

    @Test
    fun csvIncludesKnownDaysInOrderAndKeepsZeroCounts() {
        val start = LocalDate.of(2026, 12, 1)
        val later = start.plusDays(2)
        val days = listOf(Day(later, 12, 4), Day(start, 0, 0), Day(later, 99, 4))

        assertEquals("date,count\r\n2026-12-01,0\r\n2026-12-03,12\r\n", ShareImage.contributionCsv(days))
    }

    @Test
    fun renderShareImage() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val out = File("build/share-renders").apply { mkdirs() }
        NumberFont.entries.forEach { font ->
            val bmp = ShareImage.render(ctx, SampleData.userData, null, WidgetDesign(), font)
            assertEquals(1080, bmp.width)
            assertEquals(1350, bmp.height)
            File(out, "share_${font.name.lowercase()}.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    @Test
    fun renderDotAnimations() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        for (anim in DotAnimation.entries) {
            for (template in ShareTemplate.entries) {
                val cfg = ShareConfig(
                    template = template,
                    format = if (template == ShareTemplate.STORY_RIBBON) ShareFormat.STORY else ShareFormat.WIDE,
                    exportType = ExportType.GIF,
                    dotAnimation = anim,
                    twinkleSpeed = TwinkleSpeed.MEDIUM,
                )
                val bmp = ShareImage.render(ctx, SampleData.userData, null, WidgetDesign(), config = cfg, progress = 0.35f)
                assertEquals(cfg.format.width, bmp.width)
                assertEquals(cfg.format.height, bmp.height)
                bmp.recycle()
            }
        }
    }
}
