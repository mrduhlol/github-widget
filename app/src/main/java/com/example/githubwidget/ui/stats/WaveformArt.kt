package com.example.githubwidget.ui.stats

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.core.graphics.ColorUtils
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

private const val WAVE_LINES = 60

// Expand sin(x + phase) so the Gaussian envelope and spatial terms are shared across frames.
private class WaveSample(val x: Float) {
    private val envelope = exp(-x * x / 11500f)
    val lift = 59f * envelope
    val sine = 67f * envelope * sin(x * .04f)
    val cosine = 67f * envelope * cos(x * .04f)
}

private val waveSamples = Array(201) { WaveSample(it * 2f - 200f) }

internal fun drawWaveformArt(
    c: Canvas,
    bounds: RectF,
    counts: List<Int>,
    accent: Int,
    light: Boolean,
    config: ShareConfig,
    progress: Float,
) {
    if (bounds.isEmpty) return
    val scale = min(bounds.width() / 404f, bounds.height() / 256f)
    val peak = (counts.maxOrNull() ?: 0).coerceAtLeast(1)
    val phase = .2f * studioMotion(config, progress, 0, WAVE_LINES)
    val highlight = if (light) ColorUtils.blendARGB(accent, Color.BLACK, .56f)
        else ColorUtils.blendARGB(accent, 0xFF72FFBC.toInt(), .45f)
    val body = if (light) ColorUtils.blendARGB(accent, 0xFF004B40.toInt(), .62f)
        else ColorUtils.blendARGB(accent, 0xFF19C396.toInt(), .64f)
    val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
    }
    val path = Path()
    val saved = c.save()
    try {
        c.clipRect(bounds)
        c.translate(bounds.centerX(), bounds.centerY() + 9f * scale)
        c.scale(scale, scale)
        for (line in 0 until WAVE_LINES) {
            val angle = line * .084f + phase
            val sinPhase = sin(angle)
            val cosPhase = cos(angle)
            val baseline = line * 2.1f - 17f
            path.rewind()
            waveSamples.forEachIndexed { index, sample ->
                val y = baseline - sample.lift - sample.sine * cosPhase - sample.cosine * sinPhase
                if (index == 0) path.moveTo(sample.x, y) else path.lineTo(sample.x, y)
            }

            val bright = line % 6 == 0
            stroke.color = if (bright) highlight else body
            if (bright && !light) {
                stroke.strokeWidth = 3.6f
                stroke.alpha = 30
                c.drawPath(path, stroke)
            }
            val day = line * counts.lastIndex / (WAVE_LINES - 1)
            val count = counts.getOrNull(day)?.coerceAtLeast(0) ?: 0
            stroke.alpha = if (bright) 255 else 200 + (55f * sqrt(count.toFloat() / peak)).toInt()
            stroke.strokeWidth = .95f
            c.drawPath(path, stroke)
        }
    } finally {
        c.restoreToCount(saved)
    }
}
