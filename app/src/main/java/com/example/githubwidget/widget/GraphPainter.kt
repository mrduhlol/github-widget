package com.example.githubwidget.widget

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import androidx.core.graphics.ColorUtils
import com.example.githubwidget.data.Day
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Draws the contribution grid: 7 rows (days) by N columns (weeks), newest week
 * on the right. Shared by the widget, the in-app preview and the share image.
 */
object GraphPainter {

    /** Gap between cells as a fraction of the cell size. */
    const val GAP = 0.22f
    internal const val REPLAY_DURATION_MS = 1380L

    data class Spec(
        val levels: IntArray,
        val radiusFraction: Float,
        val weekStartsMonday: Boolean,
        /** Fixed number of weeks, or null to fit as many as the space allows. */
        val weeks: Int?,
        /** Upper bound for the cell size in px when fitting. */
        val maxCellPx: Float,
        val monthLabelPaint: Paint? = null,
        val monthLabelHeightPx: Float = 0f,
        val replayElapsedMs: Long? = null,
        /** Optional per-cell glow intensity in [0f, 1f] for Share Studio animations. */
        val cellGlow: ((col: Int, row: Int, weeks: Int, level: Int) -> Float)? = null,
        val cellGlowColor: Int = Color.WHITE,
        val calendarYearThrough: LocalDate? = null,
        val locale: Locale = Locale.getDefault(),
    )

    /** First day of the week containing [date]. */
    fun weekStart(date: LocalDate, monday: Boolean): LocalDate {
        val first = if (monday) DayOfWeek.MONDAY else DayOfWeek.SUNDAY
        val offset = (date.dayOfWeek.value - first.value + 7) % 7
        return date.minusDays(offset.toLong())
    }

    private const val ROWS = 7
    private const val REPLAY_EXPANSION = 0.18f
    private const val REPLAY_LIFT = 0.14f
    private const val GLOW_EXPANSION = 0.12f
    private val stride = 1.0 + GAP

    private fun span(cells: Int) = 1.0 + (cells - 1) * stride

    /** Cell size that fits 7 rows into [height]. */
    fun cellForHeight(height: Float) = (height / span(ROWS)).toFloat()

    /** How many weeks of cells of size [cell] fit across [width]. */
    fun weeksForWidth(width: Float, cell: Float) =
        weeksForWidth(width.toDouble(), cell.toDouble())

    private fun weeksForWidth(width: Double, cell: Double) =
        (1.0 + (width / cell - 1.0) / stride).toInt().coerceIn(1, 53)

    /** Draws into [area] and returns the bounds of the grid and its label band. */
    fun draw(canvas: Canvas, area: RectF, days: List<Day>, spec: Spec): RectF {
        val labelH = if (spec.monthLabelPaint != null) spec.monthLabelHeightPx.coerceAtLeast(0f) else 0f
        val width = area.right.toDouble() - area.left
        val height = area.bottom.toDouble() - area.top - labelH
        if (width <= 0.0 || height <= 0.0) return RectF(area.left, area.top, area.left, area.top)

        val heightFit = height / span(ROWS)
        val today = spec.calendarYearThrough ?: days.lastOrNull()?.date ?: LocalDate.now()
        val yearStart = spec.calendarYearThrough?.withDayOfYear(1)
        val currentWeek = weekStart(today, spec.weekStartsMonday)
        val weeks = if (yearStart == null) {
            spec.weeks?.coerceIn(1, 53)
                ?: weeksForWidth(width, minOf(heightFit, spec.maxCellPx.toDouble()))
        } else {
            val yearWeeks = ChronoUnit.WEEKS.between(weekStart(yearStart, spec.weekStartsMonday), currentWeek).toInt() + 1
            minOf(yearWeeks, spec.weeks?.takeIf { it < 53 } ?: yearWeeks)
        }
        val widthFit = width / span(weeks)
        val cellSize = minOf(heightFit, widthFit, if (yearStart != null) spec.maxCellPx.toDouble() else Double.MAX_VALUE)
        val cell = cellSize.toFloat()
        val pitch = cellSize * stride
        val insetX = if (yearStart != null) 0.0 else (width - cellSize * span(weeks)) / 2
        val insetY = (height - cellSize * span(ROWS)) / 2
        val left = area.left + insetX
        val right = left + cellSize * span(weeks)
        val top = area.top + insetY
        val bottom = area.bottom - insetY
        val gridTop = top + labelH
        val labelPaint = spec.monthLabelPaint?.let {
            if (it.textAlign == Paint.Align.LEFT) it else Paint(it).apply { textAlign = Paint.Align.LEFT }
        }
        val labelBounds = Rect()

        val byDate = HashMap<LocalDate, Day>(days.size * 2)
        days.forEach { byDate[it.date] = it }
        val firstWeek = currentWeek.minusWeeks((weeks - 1).toLong())
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        val radius = cell * spec.radiusFraction
        val rect = RectF()

        val replayTime = spec.replayElapsedMs ?: -1L
        val replayActive = replayTime in 0 until REPLAY_DURATION_MS
        val waveWidth = maxOf(1.2, weeks * 0.077)
        val margin = waveWidth * 3
        val waveHead = -margin + (weeks + 2 * margin + 2) * replayTime / REPLAY_DURATION_MS
        val replayOverhang = if (replayActive) cell * (REPLAY_LIFT + REPLAY_EXPANSION / 2f) else 0f
        val glowOverhang = if (spec.cellGlow != null) cell * GLOW_EXPANSION / 2f else 0f
        val labelBottom = gridTop - replayOverhang - glowOverhang
        val baseline = labelPaint?.fontMetrics?.let {
            ((top + labelBottom - it.top - it.bottom) / 2.0).toFloat()
        }

        var lastLabelEnd = -Float.MAX_VALUE
        var prevMonth = -1
        for (col in 0 until weeks) {
            val colStart = firstWeek.plusWeeks(col.toLong())
            val columnLeft = left + col * pitch
            val x = columnLeft.toFloat()
            val cellRight = (if (col == weeks - 1) right else columnLeft + cellSize).toFloat()

            if (labelPaint != null && baseline != null && labelH > 0f) {
                // Like GitHub: label the first week that starts in a new month.
                val labelDate = if (yearStart != null) maxOf(colStart, yearStart) else colStart
                val month = labelDate.monthValue
                if (month != prevMonth) {
                    if (prevMonth != -1 || labelDate.dayOfMonth <= 7) {
                        val label = labelDate.month.getDisplayName(TextStyle.SHORT, spec.locale)
                        labelPaint.getTextBounds(label, 0, label.length, labelBounds)
                        val labelLeft = x + minOf(0, labelBounds.left)
                        val labelRight = x + maxOf(labelPaint.measureText(label), labelBounds.right.toFloat())
                        if (labelLeft >= area.left && labelRight <= area.right &&
                            labelLeft >= lastLabelEnd + cell &&
                            baseline + labelBounds.top >= top && baseline + labelBounds.bottom <= labelBottom
                        ) {
                            canvas.drawText(label, x, baseline, labelPaint)
                            lastLabelEnd = labelRight
                        }
                    }
                    prevMonth = month
                }
            }

            for (row in 0 until ROWS) {
                val date = colStart.plusDays(row.toLong())
                if (date.isAfter(today)) break
                if (yearStart != null && date.isBefore(yearStart)) continue
                val level = (byDate[date]?.level ?: 0).coerceIn(0, 4)
                val rowTop = gridTop + row * pitch
                val cellBottom = if (row == ROWS - 1) bottom else rowTop + cellSize
                rect.set(x, rowTop.toFloat(), cellRight, cellBottom.toFloat())
                var displayLevel = level
                var displayRadius = radius
                if (replayActive) {
                    val distance = (col + row * 0.36 - waveHead) / waveWidth
                    val energy = exp(-distance * distance * 0.62)
                    val phase = (col * 7 + row) * 2.39996
                    val sparkle = if (energy > 0.17 && sin(replayTime * 0.025 + phase) > 0.94) 1 else 0
                    displayLevel = (level + (energy * 4 + sparkle).roundToInt()).coerceAtMost(4)
                    if (energy > 0.08) {
                        val lift = energy.toFloat()
                        val scale = 1f + REPLAY_EXPANSION * lift
                        val inset = cell * (1f - scale) / 2f
                        rect.inset(inset, inset)
                        rect.offset(0f, -REPLAY_LIFT * cell * lift)
                        displayRadius *= scale
                    }
                }
                var color = spec.levels[displayLevel]
                val glow = spec.cellGlow?.invoke(col, row, weeks, level)?.coerceIn(0f, 1f) ?: 0f
                if (glow > 0.01f) {
                    color = ColorUtils.blendARGB(color, spec.cellGlowColor, glow * 0.58f)
                    val scale = 1f + GLOW_EXPANSION * glow
                    val inset = cell * (1f - scale) / 2f
                    rect.inset(inset, inset)
                    displayRadius *= scale
                }
                fill.color = color
                canvas.drawRoundRect(rect, displayRadius, displayRadius, fill)
            }
        }
        return RectF(left.toFloat(), top.toFloat(), right.toFloat(), bottom.toFloat())
    }
}
