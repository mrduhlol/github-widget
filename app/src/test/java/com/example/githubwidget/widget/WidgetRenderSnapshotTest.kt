package com.example.githubwidget.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import androidx.test.core.app.ApplicationProvider
import com.example.githubwidget.data.Day
import com.example.githubwidget.data.Contributions
import com.example.githubwidget.data.SampleData
import com.example.githubwidget.data.Stats
import com.example.githubwidget.data.UserData
import com.example.githubwidget.design.Background
import com.example.githubwidget.design.NumberFont
import com.example.githubwidget.design.CellShape
import com.example.githubwidget.design.Range
import com.example.githubwidget.design.WidgetDesign
import com.example.githubwidget.design.WidgetLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate

/**
 * Renders the widget in its main variants. Images are written to
 * build/widget-renders/ so the look can be reviewed without a device.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "xxhdpi")
class WidgetRenderSnapshotTest {

    private val out = File("build/widget-renders").apply { mkdirs() }

    @Test
    fun launcherLayersResetOnJanuaryFirstWithOfflineCache() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val jan = LocalDate.of(2027, 1, 1)
        val december = listOf(Day(jan.minusDays(2), 3, 2), Day(jan.minusDays(1), 7, 4))
        val cached = Contributions("octocat", 3144, december)
        val fresh = cached.copy(days = december + Day(jan, 2, 2) + Day(jan.plusDays(1), 9, 4))
        assertEquals(10, cached.calendarYearTotal(jan.minusDays(1)))
        assertEquals(0, cached.calendarYearTotal(jan))
        assertEquals(2, fresh.calendarYearTotal(jan))
        assertEquals(2, Stats.from(cached, jan).currentStreak)
        assertEquals(0, Stats.from(cached, jan).today)
        assertEquals(3, Stats.from(fresh, jan).currentStreak)
        assertEquals(2, Stats.from(fresh, jan).today)
        assertTrue(
            FocusWidgetPainter.accessibilityText(WidgetDesign(), UserData(cached, null, 0), jan)
                .contains("0 this year"),
        )

        for (layout in listOf(WidgetLayout.CLASSIC, WidgetLayout.GRAPH, WidgetLayout.NUMBERS)) {
            val design = WidgetDesign(layout = layout, showStreak = false)
            fun render(data: Contributions, today: LocalDate) =
                WidgetRenderer.renderLayers(
                    ctx, design, UserData(data, null, 0), null, 340f, 170f, true, today = today,
                ).foreground

            val dec31 = render(cached, jan.minusDays(1))
            val offline = render(cached, jan)
            val jan1 = render(fresh, jan)
            assertTrue(offline.sameAs(render(cached.copy(totalLastYear = 0, days = emptyList()), jan)))
            assertTrue(jan1.sameAs(render(fresh.copy(days = fresh.days.filter { it.date == jan }), jan)))
            assertTrue(!dec31.sameAs(offline))
            assertTrue(!offline.sameAs(jan1))
            for ((label, image) in listOf("dec31" to dec31, "jan1_offline" to offline, "jan1" to jan1)) {
                File(out, "calendar_${layout.name.lowercase()}_$label.png").outputStream().use {
                    image.compress(Bitmap.CompressFormat.PNG, 100, it)
                }
            }
        }
    }

    @Test
    fun leapYearGraphIncludesFirstAndLastDaysAcross54Weeks() {
        val start = LocalDate.of(2000, 1, 1)
        val end = start.plusDays(365)
        val bitmap = Bitmap.createBitmap(650, 80, Bitmap.Config.ARGB_8888)
        val levels = intArrayOf(Color.GRAY, Color.RED, Color.GREEN, Color.BLUE, Color.WHITE)
        GraphPainter.draw(
            Canvas(bitmap), RectF(0f, 0f, 650f, 80f),
            listOf(Day(start, 1, 1), Day(end, 1, 2)),
            GraphPainter.Spec(levels, 0f, false, 53, 13f, calendarYearThrough = end),
        )
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        assertTrue(Color.RED in pixels)
        assertTrue(Color.GREEN in pixels)
    }

    private fun save(name: String, design: WidgetDesign, w: Float, h: Float, dark: Boolean = true, signedOut: Boolean = false) {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val bmp = WidgetRenderer.render(
            ctx, design, if (signedOut) null else SampleData.userData, null, w, h, dark,
        )
        assertTrue(bmp.width > 0 && bmp.height > 0)
        File(out, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun renderVariants() {
        val d = WidgetDesign()
        save("classic_wide_dark", d, 340f, 170f)
        save("classic_wide_light", d, 340f, 170f, dark = false)
        save("classic_large", d, 340f, 260f)
        save("classic_small", d, 170f, 170f)
        save("classic_short", d, 340f, 90f)
        save("classic_minimum", d, 110f, 60f)
        save("classic_portrait", d, 170f, 340f)
        save("numbers_short", d.copy(layout = WidgetLayout.NUMBERS), 340f, 60f)
        save("numbers_minimum", d.copy(layout = WidgetLayout.NUMBERS), 110f, 60f)
        save("graph_wide", d.copy(layout = WidgetLayout.GRAPH), 340f, 170f)
        save("graph_year_circles", d.copy(layout = WidgetLayout.GRAPH, range = Range.YEAR, cellShape = CellShape.CIRCLE, paletteId = "violet"), 400f, 130f)
        save("numbers_wide", d.copy(layout = WidgetLayout.NUMBERS, paletteId = "sunset"), 340f, 170f)
        save("numbers_small", d.copy(layout = WidgetLayout.NUMBERS, paletteId = "ocean"), 170f, 170f)
        save("numbers_small_light", d.copy(layout = WidgetLayout.NUMBERS, paletteId = "rose", background = Background.LIGHT), 170f, 170f)
        save("seethrough", d.copy(opacity = 20, paletteId = "teal"), 340f, 170f)
        save("black_mono", d.copy(background = Background.BLACK, paletteId = "mono"), 340f, 170f)
        save("signed_out", d, 340f, 170f, signedOut = true)
    }

    @Test
    fun renderEachFont() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        NumberFont.entries.forEach { font ->
            val bmp = WidgetRenderer.render(
                ctx, WidgetDesign(layout = WidgetLayout.NUMBERS), SampleData.userData, null, 340f, 170f, true, font = font,
            )
            File(out, "font_${font.name.lowercase()}.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    @Test
    fun limitedBitmapBudgetPreservesLauncherAspectRatio() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        for ((width, height) in listOf(110f to 60f, 170f to 340f, 600f to 90f, 540f to 420f)) {
            val bmp = WidgetRenderer.render(
                ctx, WidgetDesign(), SampleData.userData, null, width, height, true,
                maxPixels = 50_000,
            )
            assertTrue("Combined RemoteViews bitmap budget must be respected", bmp.width * bmp.height <= 50_000)
            assertEquals("Render must retain the host's proportions", width / height,
                bmp.width.toFloat() / bmp.height, width / height * 0.01f)
        }
    }

    @Test
    fun replayLiftsAndLightsSparseCellsWithoutDrawingFutureDays() {
        val first = LocalDate.of(2026, 11, 8)
        val days = listOf(Day(first, 1, 1), Day(first.plusDays(7), 2, 2), Day(first.plusDays(9), 3, 3))
        val levels = intArrayOf(Color.GRAY, Color.GREEN, Color.BLUE, Color.RED, Color.MAGENTA)
        fun colorsAt(elapsedMs: Long?): List<Int> {
            val size = 260
            val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val grid = GraphPainter.draw(
                Canvas(bitmap), RectF(0f, 0f, size.toFloat(), size.toFloat()), days,
                GraphPainter.Spec(levels, 0f, false, 2, 100f, replayElapsedMs = elapsedMs),
            )
            val cell = GraphPainter.cellForHeight(size.toFloat())
            val step = cell * (1f + GraphPainter.GAP)
            fun pixel(column: Int, row: Int, xFraction: Float = 0.5f) = bitmap.getPixel(
                (grid.left + cell * xFraction + step * column).toInt(),
                (grid.top + cell / 2 + step * row).toInt(),
            )
            return listOf(pixel(0, 0), pixel(0, 0, 1.04f), pixel(1, 0), pixel(1, 2), pixel(1, 3), pixel(0, 1))
        }
        val settled = listOf(Color.GREEN, Color.TRANSPARENT, Color.BLUE, Color.RED, Color.TRANSPARENT, Color.GRAY)
        assertEquals(settled, colorsAt(0))
        val leftCrest = colorsAt(443)
        assertEquals(Color.MAGENTA, leftCrest[0])
        assertEquals(Color.MAGENTA, leftCrest[1])
        assertTrue(leftCrest[5] != Color.GRAY)
        val rightCrest = colorsAt(656)
        assertEquals(Color.MAGENTA, rightCrest[3])
        assertEquals(Color.TRANSPARENT, rightCrest[4])
        assertEquals(settled, colorsAt(GraphPainter.REPLAY_DURATION_MS))
        assertEquals(settled, colorsAt(null))
    }

    @Test
    fun streakIgnoresQuietToday() {
        val s = Stats.from(SampleData.contributions)
        assertTrue(s.longestStreak >= s.currentStreak)
        assertEquals(12, s.months.size)
    }
}
