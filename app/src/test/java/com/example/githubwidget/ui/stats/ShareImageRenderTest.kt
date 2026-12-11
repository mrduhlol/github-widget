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
}
