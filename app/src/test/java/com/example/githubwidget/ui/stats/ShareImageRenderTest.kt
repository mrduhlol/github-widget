package com.example.githubwidget.ui.stats

import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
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

/** Renders the "Share your year" picture to build/share-renders/ for a visual check. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "xxhdpi")
class ShareImageRenderTest {
    @Test
    fun renderStudioPosters() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val out = File("build/share-renders").apply { mkdirs() }
        for (template in listOf(
            ShareTemplate.ALPINE, ShareTemplate.ORBIT, ShareTemplate.SPEEDWAY,
            ShareTemplate.VINYL, ShareTemplate.LETTERPRESS, ShareTemplate.PULSE,
        )) {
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
            for (template in listOf(
                ShareTemplate.EDITORIAL_DARK, ShareTemplate.STORY_RIBBON, ShareTemplate.VINYL,
                ShareTemplate.ALPINE, ShareTemplate.ORBIT, ShareTemplate.SPEEDWAY,
            )) {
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
