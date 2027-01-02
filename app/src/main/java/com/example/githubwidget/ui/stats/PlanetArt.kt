package com.example.githubwidget.ui.stats

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.core.graphics.ColorUtils
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

private const val ORBIT_DAYS = 92
private const val PLANET_RADIUS = 95f

internal fun drawPlanetArt(
    c: Canvas,
    bounds: RectF,
    counts: List<Int>,
    accent: Int,
    light: Boolean,
    config: ShareConfig,
    progress: Float,
) {
    if (bounds.isEmpty) return
    // At -0.33 radians the outer dust ellipse reaches ±199 horizontally and ±88 vertically.
    val scale = minOf(bounds.width() / 402f, bounds.height() / 198f)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    val lilac = ColorUtils.blendARGB(0xFFF3BCFF.toInt(), accent, 0.38f)
    val violet = ColorUtils.blendARGB(0xFFAA76FF.toInt(), accent, 0.16f)
    val bright = if (light) ColorUtils.blendARGB(lilac, 0xFF512497.toInt(), 0.7f) else lilac
    val save = c.save()
    c.clipRect(bounds)
    c.translate(bounds.centerX(), bounds.centerY())
    c.scale(scale, scale)

    // Let the halo fade to transparent even on shallow landscape cards.
    c.save()
    c.scale(1f, minOf(1f, bounds.height() / (402f * scale)))
    paint.shader = RadialGradient(
        0f, 0f, 201f, ColorUtils.setAlphaComponent(violet, if (light) 82 else 144),
        ColorUtils.setAlphaComponent(violet, 0), Shader.TileMode.CLAMP,
    )
    c.drawCircle(0f, 0f, 201f, paint)
    paint.shader = null
    c.restore()
    c.rotate(Math.toDegrees(-0.33).toFloat())

    fun rings(front: Boolean) {
        val random = Random(558)
        c.save()
        c.scale(1f, 0.27f)
        paint.style = Paint.Style.STROKE
        repeat(16) { i ->
            val radius = 121f + i * 3f + random.nextFloat() * 2f
            paint.strokeWidth = if (i == 5) 3f else 0.45f + random.nextFloat() * 2f
            paint.color = when {
                i == 5 -> 0xFFFFFEFD.toInt()
                i % 3 == 0 -> ColorUtils.setAlphaComponent(bright, 204)
                else -> ColorUtils.setAlphaComponent(violet, 153)
            }
            c.drawArc(-radius, -radius, radius, radius, if (front) 0f else 180f, 180f, false, paint)
        }
        paint.style = Paint.Style.FILL
        c.restore()
    }

    rings(front = false)
    paint.color = Color.WHITE
    c.drawBitmap(PlanetSurface.get(lilac, violet), null, RectF(-96f, -96f, 96f, 96f), paint)
    rings(front = true)

    paint.color = ColorUtils.setAlphaComponent(bright, 175)
    paint.strokeWidth = 1f
    c.drawPoints(orbitDust, paint)
    val start = counts.size - ORBIT_DAYS
    repeat(ORBIT_DAYS) { i ->
        val count = counts.getOrNull(start + i) ?: 0
        val angle = PI * i / (ORBIT_DAYS - 1)
        val x = 185f * cos(angle).toFloat()
        val y = 52f * sin(angle).toFloat()
        if (count <= 0) {
            paint.color = 0xFF8B79B1.toInt()
            c.drawCircle(x, y, 0.7f, paint)
        } else {
            val motion = studioMotion(config, progress, i, ORBIT_DAYS)
            val radius = (1.25f + count.toFloat().pow(0.32f) * 0.7f).coerceAtMost(4f)
            paint.color = ColorUtils.blendARGB(bright, Color.WHITE, motion.coerceAtLeast(0f) * 0.6f)
            c.drawCircle(x, y, radius * (1f + 0.24f * motion), paint)
        }
    }
    paint.color = Color.WHITE
    paint.shader = RadialGradient(-59f, -74f, 34f, 0xBAFFFFFF.toInt(), 0x00FFFFFF, Shader.TileMode.CLAMP)
    c.drawCircle(-59f, -74f, 34f, paint)
    c.restoreToCount(save)
}

private val orbitDust: FloatArray by lazy {
    val random = Random(559)
    FloatArray(150 * 2).also { points ->
        repeat(150) { i ->
            val radius = 174f + random.nextFloat() * 35f
            points[i * 2] = radius * cos(i * 0.072f)
            points[i * 2 + 1] = radius * 0.28f * sin(i * 0.072f)
        }
    }
}

// Keep one 4x texture across export frames. Only the orbit needs to animate.
private object PlanetSurface {
    private var cached: Bitmap? = null
    private var highlight = 0
    private var midtone = 0

    @Synchronized
    fun get(lilac: Int, violet: Int): Bitmap {
        cached?.let { if (highlight == lilac && midtone == violet) return it }
        val bitmap = Bitmap.createBitmap(768, 768, Bitmap.Config.ARGB_8888)
        val c = Canvas(bitmap)
        c.translate(384f, 384f)
        c.scale(4f, 4f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
        paint.shader = LinearGradient(
            -40f, -96f, 35f, 95f,
            intArrayOf(0xFFFFFAFF.toInt(), lilac, violet, 0xFF512497.toInt(), 0xFF080721.toInt()),
            null, Shader.TileMode.CLAMP,
        )
        c.drawCircle(0f, 0f, PLANET_RADIUS, paint)
        paint.shader = null
        val path = Path()
        path.addCircle(0f, 0f, PLANET_RADIUS, Path.Direction.CW)
        c.clipPath(path)
        val random = Random(558)
        paint.style = Paint.Style.STROKE
        repeat(480) {
            val v = random.nextFloat() * 210f - 105f
            path.rewind()
            for (x in -96..96 step 3) {
                val y = v - 0.00175f * x * x + 1.6f * sin(x * 0.075f + v / 22f) +
                    3f * sin(x * 0.043f + v / 13f)
                if (x == -96) path.moveTo(x.toFloat(), y) else path.lineTo(x.toFloat(), y)
            }
            paint.color = if (random.nextFloat() > 0.4f) 0x26FFE3FF else 0x2A1A0749
            paint.strokeWidth = random.nextFloat().pow(6) * 3f + 0.22f
            c.drawPath(path, paint)
        }
        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
        paint.shader = RadialGradient(
            -43f, -65f, 169f,
            intArrayOf(0x00100E32, 0x00100E32, 0xC4100E32.toInt(), 0xE6100924.toInt()),
            floatArrayOf(0f, 0.09f, 0.84f, 1f), Shader.TileMode.CLAMP,
        )
        c.drawRect(-96f, -96f, 96f, 96f, paint)
        paint.shader = null
        paint.color = 0x33FFFFFF
        paint.strokeWidth = 0.62f
        c.drawPoints(FloatArray(6000 * 2) { random.nextFloat() * 192f - 96f }, paint)
        highlight = lilac
        midtone = violet
        cached = bitmap
        return bitmap
    }
}
