package com.example.githubwidget.ui.stats

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StudioMotionTest {
    @Test
    fun stillPostersAndDisabledMotionStayAtRest() {
        for (animation in DotAnimation.entries) {
            val config = ShareConfig(dotAnimation = animation)
            assertEquals(0f, studioMotion(config, 1f, 3, 8), 0f)
            assertEquals(0f, studioMotion(config, 1.1f, 3, 8), 0f)
            val off = config.copy(twinkleSpeed = TwinkleSpeed.OFF)
            assertEquals(0f, studioMotion(off, 0.37f, 3, 8), 0f)
        }
    }

    @Test
    fun animationsHaveDistinctBoundedMotionAcrossElementsAndTime() {
        val patterns = DotAnimation.entries.map { animation ->
            val config = ShareConfig(dotAnimation = animation, twinkleSpeed = TwinkleSpeed.SLOW)
            val tracks = List(8) { index ->
                List(64) { frame -> studioMotion(config, frame / 64f, index, 8) }.also { samples ->
                    assertTrue(samples.all { it in -1f..1f })
                    assertTrue(samples.min() < 0f && samples.max() > 0f)
                }
            }
            assertTrue(tracks.distinct().size > 1)
            tracks
        }
        assertEquals(patterns.size, patterns.distinct().size)
    }

    @Test
    fun previewAndExportsRepeatTheSameCycleAtEachSpeed() {
        for (animation in DotAnimation.entries) {
            val preview = ShareConfig(dotAnimation = animation, twinkleSpeed = TwinkleSpeed.SLOW)
            val expected = studioMotion(preview, 0.125f, 3, 8)
            for (speed in TwinkleSpeed.entries.filter { it != TwinkleSpeed.OFF }) {
                for (type in ExportType.entries) {
                    val config = preview.copy(twinkleSpeed = speed, exportType = type)
                    repeat(speed.cycles.toInt()) { cycle ->
                        val progress = (cycle + 0.125f) / speed.cycles
                        assertEquals(expected, studioMotion(config, progress, 3, 8), 0.00001f)
                    }
                    val first = studioMotion(config, 0f, 3, 8)
                    assertEquals(first, studioMotion(config, 0.999999f, 3, 8), 0.0001f)
                }
            }
        }
    }
}
