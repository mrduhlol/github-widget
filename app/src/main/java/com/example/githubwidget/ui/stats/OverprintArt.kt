package com.example.githubwidget.ui.stats

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private const val STRIPES = 36
private const val SEGMENTS = 110

// Keep the paper texture fixed across animation frames and export resolutions.
private val printGrain = Random(45).let { random ->
    FloatArray(2 * 10_000) { random.nextFloat() * if (it % 2 == 0) 360f else 225f }
}

@Suppress("UNUSED_PARAMETER")
internal fun drawOverprintArt(
    c: Canvas,
    bounds: RectF,
    counts: List<Int>,
    accent: Int,
    light: Boolean,
    config: ShareConfig,
    progress: Float,
) {
    if (bounds.isEmpty) return
    val width = bounds.width()
    val height = bounds.height()
    val scale = minOf(height / 220f, width / 270f)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val clip = c.save()
    c.clipRect(bounds)

    val artwork = c.save()
    c.translate(bounds.centerX(), bounds.top + height * .585f)
    c.scale(scale, scale)
    val tilt = Math.toDegrees(-.19).toFloat()
    val disc = c.save()
    c.rotate(tilt)
    paint.color = accent
    c.drawCircle(72f, -26f, 87f, paint)
    c.restoreToCount(disc)

    // Let the lines bleed off both edges of shallow crops while keeping the disc round.
    c.scale(maxOf(1f, width / (420f * scale)), 1f)
    c.rotate(tilt)
    paint.style = Paint.Style.STROKE
    paint.color = if (light) 0xFF171613.toInt() else 0xFFF6F1E5.toInt()
    val phase = .4f * studioMotion(config, progress, 0, STRIPES)
    val path = Path()
    for (i in 0 until STRIPES) {
        path.rewind()
        val baseline = 19f + (i - 17) * 3.35f
        for (j in 0..SEGMENTS) {
            val f = j.toFloat() / SEGMENTS
            val x = -250f + f * 500f
            val y = baseline + cos(f * 10f + phase + i * .035f) * 39f +
                sin(f * 7f + i * .115f) * 22f
            if (j == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        paint.strokeWidth = 2.1f + .9f * cos(i * .155f)
        c.drawPath(path, paint)
    }
    c.restoreToCount(artwork)

    c.translate(bounds.left, bounds.top)
    c.scale(width / 360f, height / 225f)
    paint.color = if (light) 0x0B1E1A14 else 0x0BF6F1E5
    paint.strokeWidth = .8f
    c.drawPoints(printGrain, paint)
    c.restoreToCount(clip)
}
