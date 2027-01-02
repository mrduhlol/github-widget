package com.example.githubwidget.ui.stats

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.core.graphics.ColorUtils

private const val STEP_X = 10.3f
private const val STEP_Y = 4.9f
private const val HALF_WIDTH = 9.55f
private const val HALF_DEPTH = 4.55f
private const val MOTION = .08f

internal fun drawSkylineArt(
    c: Canvas,
    bounds: RectF,
    counts: List<Int>,
    accent: Int,
    light: Boolean,
    config: ShareConfig,
    progress: Float,
) {
    if (bounds.isEmpty || counts.size != 17 * 7) return
    val peak = counts.maxOrNull() ?: 0
    val levels = FloatArray(counts.size)
    val bottom = 11 * STEP_Y + HALF_DEPTH + 2f
    var top = -bottom
    for (index in counts.indices) {
        val level = skylineHeight(counts[index], peak)
        levels[index] = level
        val ground = (index / 7 + index % 7 - 11) * STEP_Y
        // Reserve motion above each roof independently so the camera never moves.
        val height = if (level > 0f) (9f + 130f * level) * (1f + MOTION) else 3f
        top = minOf(top, ground - height - HALF_DEPTH - 2f)
    }
    val width = 2f * (11 * STEP_X + HALF_WIDTH + 2f)
    val scale = minOf(bounds.width() / width, bounds.height() / (bottom - top))
    val city = SkylinePainter(c, accent, light)
    val save = c.save()
    try {
        c.clipRect(bounds)
        c.translate(bounds.centerX(), bounds.centerY() - (top + bottom) * scale / 2f)
        c.scale(scale, scale)
        city.drawGrid()
        // Constant week + weekday is a row at one depth. Paint farthest first.
        for (depth in 0..22) {
            for (week in maxOf(0, depth - 6)..minOf(16, depth)) {
                val day = depth - week
                val index = week * 7 + day
                val level = levels[index]
                val motion = if (level > 0f) studioMotion(config, progress, index, levels.size) else 0f
                city.drawDay((week - day - 5) * STEP_X, (depth - 11) * STEP_Y, level, motion)
            }
        }
    } finally {
        c.restoreToCount(save)
    }
}

private class SkylinePainter(private val canvas: Canvas, accent: Int, light: Boolean) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeJoin = Paint.Join.ROUND }
    private val path = Path()
    private val matrix = Matrix()
    private val bright = ColorUtils.setAlphaComponent(accent, 255)
    private val mid = when (bright) {
        0xFF72FFBC.toInt(), 0xFF64FFAE.toInt() -> 0xFF19C396.toInt()
        0xFF85EDFF.toInt() -> 0xFF408DFF.toInt()
        0xFFFFD49A.toInt() -> 0xFFFF722D.toInt()
        0xFFF3BCFF.toInt() -> 0xFFAA76FF.toInt()
        else -> ColorUtils.blendARGB(bright, Color.BLACK, .24f)
    }
    private val shade = when (mid) {
        0xFF19C396.toInt() -> 0xFF004B40.toInt()
        0xFF408DFF.toInt() -> 0xFF133991.toInt()
        0xFFFF722D.toInt() -> 0xFFA22E12.toInt()
        0xFFAA76FF.toInt() -> 0xFF512497.toInt()
        else -> ColorUtils.blendARGB(mid, Color.BLACK, .55f)
    }
    private val base = ColorUtils.blendARGB(shade, 0xFF080D10.toInt(), .85f)
    private val tile = ColorUtils.blendARGB(mid, if (light) Color.WHITE else base, .84f)
    private val tileSide = if (light) ColorUtils.blendARGB(tile, shade, .30f)
        else ColorUtils.blendARGB(tile, base, .55f)
    private val tileEdge = ColorUtils.setAlphaComponent(if (light) shade else mid, 0x55)
    private val edge = ColorUtils.setAlphaComponent(if (light) shade else bright, 0xAE)
    private val rim = if (light) shade else ColorUtils.blendARGB(bright, Color.WHITE, .80f)
    private val roof = ColorUtils.blendARGB(bright, Color.WHITE, .88f)
    private val left = wall(mid, shade)
    private val right = wall(bright, mid, shade)
    private val dimRight = wall(mid, mid, shade)
    private val halo = glow(bright, 0x40)
    private val haze = glow(mid, 0x38)

    fun drawGrid() {
        light(25f, -34f, 153f, haze)
        light(74f, -72f, 85f, halo, 0x70)
        path.rewind()
        for (j in -9..26) {
            path.moveTo(-60f - (j - 6) * STEP_X, (j - 6) * STEP_Y - 37f)
            path.lineTo(260f - j * STEP_X, (j + 25) * STEP_Y - 37f)
            path.moveTo((j + 6) * STEP_X, (j - 6) * STEP_Y - 37f)
            path.lineTo((j - 25) * STEP_X, (j + 25) * STEP_Y - 37f)
        }
        stroke(ColorUtils.setAlphaComponent(mid, 0x24), .55f)
    }

    fun drawDay(x: Float, y: Float, level: Float, motion: Float) {
        val active = level > 0f
        val hot = level > .25f
        val h = if (active) (9f + 130f * level) * (1f + MOTION * motion) else 3f
        val outline = if (active) edge else tileEdge
        canvas.save()
        canvas.translate(x, y - h)
        if (active) {
            light(0f, 0f, if (hot) 32f else 13f, halo, if (hot) 255 else 128)
            matrix.setScale(1f, h + HALF_DEPTH)
        }
        face(-HALF_WIDTH, h, if (hot) left else null, if (active) shade else tileSide, outline)
        val lit = if (hot) right else if (active) dimRight else null
        face(HALF_WIDTH, h, lit, tileSide, outline)
        if (active) {
            path.rewind()
            var floor = 6f
            while (floor < h) {
                path.moveTo(-HALF_WIDTH, floor)
                path.lineTo(0f, floor + HALF_DEPTH)
                path.lineTo(HALF_WIDTH, floor)
                floor += 4f
            }
            stroke(ColorUtils.setAlphaComponent(base, 0x85), .6f)
            paint.style = Paint.Style.FILL
            paint.color = ColorUtils.setAlphaComponent(bright, 0x92)
            canvas.drawRect(-1f, HALF_DEPTH, 0f, h + HALF_DEPTH, paint)
            paint.color = mid
            canvas.drawRect(2f - HALF_WIDTH, 1f, 2.5f - HALF_WIDTH, h + 1f, paint)
        }
        diamond(HALF_WIDTH, HALF_DEPTH, if (hot) bright else if (active) mid else tile)
        stroke(if (hot) rim else outline, .85f)
        if (hot) diamond(6f, 2.8f, roof)
        canvas.restore()
    }

    private fun face(x: Float, h: Float, shader: Shader?, color: Int, outline: Int) {
        path.rewind()
        path.moveTo(x, 0f)
        path.lineTo(0f, HALF_DEPTH)
        path.lineTo(0f, h + HALF_DEPTH)
        path.lineTo(x, h)
        path.close()
        shader?.setLocalMatrix(matrix)
        paint.style = Paint.Style.FILL
        paint.color = color
        paint.shader = shader
        canvas.drawPath(path, paint)
        paint.shader = null
        stroke(outline, .55f)
    }

    private fun diamond(w: Float, d: Float, color: Int) {
        path.rewind()
        path.moveTo(-w, 0f)
        path.lineTo(0f, -d)
        path.lineTo(w, 0f)
        path.lineTo(0f, d)
        path.close()
        paint.style = Paint.Style.FILL
        paint.color = color
        canvas.drawPath(path, paint)
    }

    private fun stroke(color: Int, width: Float) {
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = width
        paint.color = color
        canvas.drawPath(path, paint)
    }

    private fun light(x: Float, y: Float, radius: Float, shader: Shader, alpha: Int = 255) {
        canvas.save()
        canvas.translate(x, y)
        canvas.scale(radius, radius)
        paint.style = Paint.Style.FILL
        paint.alpha = alpha
        paint.shader = shader
        canvas.drawCircle(0f, 0f, 1f, paint)
        paint.shader = null
        canvas.restore()
    }

    private fun glow(color: Int, alpha: Int) = RadialGradient(
        0f, 0f, 1f, ColorUtils.setAlphaComponent(color, alpha),
        ColorUtils.setAlphaComponent(color, 0), Shader.TileMode.CLAMP,
    )

    private fun wall(vararg colors: Int) = LinearGradient(
        0f, 0f, 0f, 1f, colors, if (colors.size == 3) floatArrayOf(0f, .42f, 1f) else null,
        Shader.TileMode.CLAMP,
    )
}
