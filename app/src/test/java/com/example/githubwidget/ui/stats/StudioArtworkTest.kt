package com.example.githubwidget.ui.stats

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.example.githubwidget.data.Day
import com.example.githubwidget.data.SampleData
import com.example.githubwidget.data.Stats
import com.example.githubwidget.data.UserData
import com.example.githubwidget.design.WidgetDesign
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "xxhdpi")
class StudioArtworkTest {
    private val templates = listOf(
        ShareTemplate.SKYLINE, ShareTemplate.OVERPRINT, ShareTemplate.PLANET, ShareTemplate.WAVEFORM,
    )

    @Test
    fun templatesHaveDistinctArtworkWithTheSameBackgroundAndPalette() {
        val stills = templates.associateWith { artwork(it) }
        for ((template, pixels) in stills) {
            for (other in templates.takeWhile { it != template }) {
                val previous = stills.getValue(other)
                assertTrue("$template and $other look alike", differences(pixels, previous) > pixels.size / 100)
            }
        }
    }

    @Test
    fun animationChangesEachStillPoster() {
        for (template in templates) {
            val still = artwork(template)
            val moving = artwork(template, progress = .125f)
            assertTrue("$template did not animate", differences(still, moving) > 20)
        }
    }

    @Test
    fun skylineReflectsDailyCountsEvenWhenAllStatsMatch() {
        // Exchange two weeks in the same month outside both 30-day windows. Keep the peak fixed.
        val start = LocalDate.now(ZoneOffset.UTC).minusMonths(3).withDayOfMonth(10)
        fun history(firstWeek: Int, secondWeek: Int): UserData {
            val counts = List(7) { firstWeek } + List(7) { secondWeek } + 20
            val days = counts.mapIndexed { i, count -> Day(start.plusDays(i.toLong()), count, 1) }
            val contributions = SampleData.contributions.copy(days = days, totalLastYear = counts.sum())
            return SampleData.userData.copy(contributions = contributions)
        }

        val early = history(12, 1)
        val late = history(1, 12)
        val a = Stats.from(early.contributions)
        val b = Stats.from(late.contributions)
        assertArrayEquals(a.weekdayTotals, b.weekdayTotals)
        assertEquals(a, b.copy(weekdayTotals = a.weekdayTotals))

        val first = artwork(ShareTemplate.SKYLINE, early)
        val second = artwork(ShareTemplate.SKYLINE, late)
        assertTrue("Skyline ignored daily counts", differences(first, second) > 20)
    }

    private fun differences(a: IntArray, b: IntArray) = a.indices.count { a[it] != b[it] }

    private fun artwork(
        template: ShareTemplate,
        data: UserData = SampleData.userData,
        progress: Float = 1f,
    ): IntArray {
        val design = WidgetDesign()
        val config = ShareConfig(
            template = template, format = ShareFormat.POST, exportType = ExportType.GIF,
            bgPreset = ShareBgPreset.AMOLED, dotPaletteId = design.paletteId,
        )
        val width = 216
        val height = 270
        val inset = 8
        val bitmap = Bitmap.createBitmap(width + 2 * inset, height + 2 * inset, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(bitmap)
            canvas.translate(inset.toFloat(), inset.toFloat())
            val clip = canvas.clipBounds
            val saves = canvas.saveCount
            ShareImage.drawFrame(
                canvas, ApplicationProvider.getApplicationContext(), data, null, design,
                config = config, progress = progress, targetWidth = width.toFloat(), targetHeight = height.toFloat(),
            )
            assertEquals("$template changed the canvas save stack", saves, canvas.saveCount)
            assertEquals("$template changed the caller's clip or transform", clip, canvas.clipBounds)
            val middleX = bitmap.width / 2
            val middleY = bitmap.height / 2
            assertEquals("$template overflowed left", Color.TRANSPARENT, bitmap.getPixel(inset - 1, middleY))
            assertEquals("$template overflowed right", Color.TRANSPARENT, bitmap.getPixel(inset + width, middleY))
            assertEquals("$template overflowed top", Color.TRANSPARENT, bitmap.getPixel(middleX, inset - 1))
            assertEquals("$template overflowed bottom", Color.TRANSPARENT, bitmap.getPixel(middleX, inset + height))

            // Compare the central band, excluding the profile and footer.
            val pixels = IntArray(width * (height / 2))
            bitmap.getPixels(pixels, 0, width, inset, inset + height / 4, width, height / 2)
            return pixels
        } finally {
            bitmap.recycle()
        }
    }
}
