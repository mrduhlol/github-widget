package com.example.githubwidget.wallpaper

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import com.example.githubwidget.data.Repository
import com.example.githubwidget.data.SampleData
import com.example.githubwidget.data.UserData
import com.example.githubwidget.design.Palettes
import com.example.githubwidget.design.WidgetDesign
import kotlin.math.ceil
import kotlin.math.sin

/**
 * OLED-friendly live wallpaper that turns the user's GitHub contribution heatmap
 * into a softly twinkling ambient matrix on their home/lock screen.
 */
class HeatmapWallpaperService : WallpaperService() {

    override fun onCreateEngine(): Engine = HeatmapEngine()

    private inner class HeatmapEngine : Engine() {

        private val handler = Handler(Looper.getMainLooper())
        private val frameDelayMs = 66L // ~15 fps: smooth twinkle, minimal battery
        private var visible = false
        private var surfaceW = 0
        private var surfaceH = 0
        private var startMs = SystemClock.uptimeMillis()

        private var lastDesign: WidgetDesign? = null
        private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val cellPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private var lastData: UserData? = null

        private val drawRunnable = object : Runnable {
            override fun run() {
                if (!visible) return
                drawFrame()
                handler.postDelayed(this, frameDelayMs)
            }
        }

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            Repository.init(applicationContext)
        }

        override fun onSurfaceChanged(
            holder: SurfaceHolder,
            format: Int,
            width: Int,
            height: Int,
        ) {
            super.onSurfaceChanged(holder, format, width, height)
            lastData = null
            surfaceW = width
            surfaceH = height
            if (visible) drawFrame()
        }

        override fun onVisibilityChanged(visible: Boolean) {
            this.visible = visible
            handler.removeCallbacks(drawRunnable)
            if (visible) {
                startMs = SystemClock.uptimeMillis()
                handler.post(drawRunnable)
            }
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            super.onSurfaceDestroyed(holder)
            visible = false
            handler.removeCallbacks(drawRunnable)
        }

        override fun onDestroy() {
            super.onDestroy()
            visible = false
            handler.removeCallbacks(drawRunnable)
        }

        private fun drawFrame() {
            if (surfaceW <= 0 || surfaceH <= 0) return
            val holder = surfaceHolder
            if (!holder.surface.isValid) return
            val canvas = holder.lockCanvas() ?: return
            try {
                render(canvas, surfaceW.toFloat(), surfaceH.toFloat())
            } finally {
                holder.unlockCanvasAndPost(canvas)
            }
        }

        private lateinit var levels: IntArray
        private var firstIndex = 0

        private fun render(canvas: Canvas, w: Float, h: Float) {
            val design = Repository.design.value
            val data = Repository.data.value ?: SampleData.userData
            val days = data.contributions.days
            val background = 0xFF06080B.toInt()
            // Wrap Sunday-first weeks, keeping the latest week at the bottom right.
            val columns = if (w > h) 28 else 14
            val pitch = w / columns
            val rows = ceil(h / pitch).toInt()
            if (lastData !== data || lastDesign !== design) {
                val palette = Palettes.colors(applicationContext, design, dark = true, cardOverride = background)
                levels = palette.levels
                val accent = palette.accent and 0x00FFFFFF
                glowPaint.shader = RadialGradient(
                    w / 2, h / 2, maxOf(w, h) * 0.58f,
                    accent or 0x19000000, accent, Shader.TileMode.CLAMP,
                )
                val trailing = days.lastOrNull()?.let { 6 - it.date.dayOfWeek.value % 7 } ?: 0
                firstIndex = days.size + trailing - rows * columns
                lastData = data
                lastDesign = design
            }

            canvas.drawColor(background)
            canvas.drawPaint(glowPaint)
            val seconds = (SystemClock.uptimeMillis() - startMs) / 1000.0
            val top = (h - rows * pitch) / 2
            val size = pitch * 0.78f
            val inset = (pitch - size) / 2
            val radius = size * 0.22f
            for (i in 0 until rows * columns) {
                val day = days.getOrNull(firstIndex + i)
                val level = day?.level?.coerceIn(0, 4) ?: 0
                cellPaint.color = levels[level]
                cellPaint.alpha = if (day == null || level == 0) {
                    90
                } else {
                    // Stable per-date phase and frequency survive refreshes and rotation.
                    val seed = day.date.hashCode() * 0x45D9F3B
                    val phase = (seed and 255) * (Math.PI / 128)
                    val speed = 0.65 + ((seed ushr 8) and 255) / 280.0
                    (196 + 49 * sin(seconds * speed + phase)).toInt()
                }
                val x = (i % columns) * pitch + inset
                val y = top + (i / columns) * pitch + inset
                canvas.drawRoundRect(x, y, x + size, y + size, radius, radius, cellPaint)
            }
        }
    }
}
