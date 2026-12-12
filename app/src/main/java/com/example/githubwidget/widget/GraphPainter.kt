package com.example.githubwidget.widget

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import androidx.core.graphics.ColorUtils
import com.example.githubwidget.data.Day
import java.time.DayOfWeek
import java.time.LocalDate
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
    )

    /** First day of the week containing [date]. */
    fun weekStart(date: LocalDate, monday: Boolean): LocalDate {
        val first = if (monday) DayOfWeek.MONDAY else DayOfWeek.SUNDAY
        val offset = (date.dayOfWeek.value - first.value + 7) % 7
        return date.minusDays(offset.toLong())
    }

    /** Cell size that fits 7 rows into [height]. */
    fun cellForHeight(height: Float) = height / (7 + 6 * GAP)

    /** How many weeks of cells of size [cell] fit across [width]. */
    fun weeksForWidth(width: Float, cell: Float) =
        ((width + cell * GAP) / (cell * (1 + GAP))).toInt().coerceIn(1, 53)

    /** Draws into [area]; returns the rect the grid actually occupies. */
    fun draw(canvas: Canvas, area: RectF, days: List<Day>, spec: Spec): RectF {
        val labelH = if (spec.monthLabelPaint != null) spec.monthLabelHeightPx else 0f
        val gridH = area.height() - labelH
        if (area.width() <= 0f || gridH <= 0f) return RectF(area.left, area.top, area.left, area.top)
        var cell = cellForHeight(gridH)
        val weeks: Int
        if (spec.weeks != null) {
            weeks = spec.weeks.coerceIn(1, 53)
            cell = minOf(cell, area.width() / (weeks + (weeks - 1) * GAP))
        } else {
            cell = minOf(cell, spec.maxCellPx)
            weeks = weeksForWidth(area.width(), cell)
            // Stretch slightly so the grid fills the width edge to edge.
            cell = minOf(cellForHeight(gridH), area.width() / (weeks + (weeks - 1) * GAP))
        }
        val gap = cell * GAP
        val gridW = weeks * cell + (weeks - 1) * gap
        val totalH = labelH + 7 * cell + 6 * gap
        val left = area.left + (area.width() - gridW) / 2f
        val top = area.top + (area.height() - totalH) / 2f
        val gridTop = top + labelH

        val byDate = HashMap<LocalDate, Day>(days.size * 2)
        days.forEach { byDate[it.date] = it }
        val today = days.lastOrNull()?.date ?: LocalDate.now()
        val firstWeek = weekStart(today, spec.weekStartsMonday).minusWeeks((weeks - 1).toLong())
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        val radius = cell * spec.radiusFraction
        val rect = RectF()

        val replayTime = spec.replayElapsedMs ?: -1L
        val waveWidth = maxOf(1.2, weeks * 0.077)
        val margin = waveWidth * 3
        val waveHead = -margin + (weeks + 2 * margin + 2) * replayTime / REPLAY_DURATION_MS

        var lastLabelEnd = -Float.MAX_VALUE
        var prevMonth = -1
        for (col in 0 until weeks) {
            val colStart = firstWeek.plusWeeks(col.toLong())
            val x = left + col * (cell + gap)

            spec.monthLabelPaint?.let { p ->
                // Like GitHub: label the first week that starts in a new month.
                val month = colStart.monthValue
                if (month != prevMonth) {
                    if (prevMonth != -1 || colStart.dayOfMonth <= 7) {
                        val label = colStart.month.getDisplayName(TextStyle.SHORT, Locale.getDefault())
                        val w = p.measureText(label)
                        if (x > lastLabelEnd + cell && x + w <= left + gridW + cell) {
                            canvas.drawText(label, x, top + labelH * 0.66f, p)
                            lastLabelEnd = x + w
                        }
                    }
                    prevMonth = month
                }
            }

            for (row in 0..6) {
                val date = colStart.plusDays(row.toLong())
                if (date.isAfter(today)) break
                val level = (byDate[date]?.level ?: 0).coerceIn(0, 4)
                val y = gridTop + row * (cell + gap)
                rect.set(x, y, x + cell, y + cell)
                var displayLevel = level
                var displayRadius = radius
                if (replayTime in 0 until REPLAY_DURATION_MS) {
                    val distance = (col + row * 0.36 - waveHead) / waveWidth
                    val energy = exp(-distance * distance * 0.62)
                    val phase = (col * 7 + row) * 2.39996
                    val sparkle = if (energy > 0.17 && sin(replayTime * 0.025 + phase) > 0.94) 1 else 0
                    displayLevel = (level + (energy * 4 + sparkle).roundToInt()).coerceAtMost(4)
                    if (energy > 0.08) {
                        val lift = energy.toFloat()
                        val scale = 1f + 0.18f * lift
                        val inset = cell * (1f - scale) / 2f
                        rect.inset(inset, inset)
                        rect.offset(0f, -0.14f * cell * lift)
                        displayRadius *= scale
                    }
                }
                var color = spec.levels[displayLevel]
                val glow = spec.cellGlow?.invoke(col, row, weeks, level)?.coerceIn(0f, 1f) ?: 0f
                if (glow > 0.01f) {
                    color = ColorUtils.blendARGB(color, spec.cellGlowColor, glow * 0.58f)
                    val scale = 1f + 0.12f * glow
                    val inset = cell * (1f - scale) / 2f
                    rect.inset(inset, inset)
                    displayRadius *= scale
                }
                fill.color = color
                canvas.drawRoundRect(rect, displayRadius, displayRadius, fill)
            }
        }
        return RectF(left, top, left + gridW, top + totalH)
    }
}
