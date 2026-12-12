package com.example.githubwidget.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import androidx.core.graphics.ColorUtils
import com.example.githubwidget.data.UserData
import com.example.githubwidget.design.NumberFont
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

internal object StreakWidgetPainter {
    const val SURFACE = 0xFF0D1117.toInt()
    const val BORDER = 0xFF30363D.toInt()
    const val ACTIVE = 0xFF3FB950.toInt()
    const val MUTED = 0xFF8B949E.toInt()

    enum class State(val label: String, val description: String) {
        ACTIVE("ACTIVE", "Contribution recorded today"),
        PENDING("PENDING", "No contribution today yet"),
        BROKEN("BROKEN", "The previous streak ended"),
        ZERO("NO STREAK", "No current contribution streak"),
        CHECKING("CHECKING", "Checking the contribution calendar"),
        FAILED("UPDATE FAILED", "Couldn't refresh the contribution calendar"),
        SETUP("SET UP", "Connect a GitHub profile"),
    }

    data class Snapshot(val state: State, val count: Int? = null, val lowerBound: Boolean = false) {
        fun description(): String {
            val days = count?.let { "${if (lowerBound) "At least " else ""}$it ${if (it == 1) "day" else "days"}." }
            return listOfNotNull("GitHub streak.", days, state.description + ".").joinToString(" ")
        }
    }

    /** The current run may end yesterday while today is still open on GitHub's UTC calendar. */
    fun snapshot(
        data: UserData?,
        placeholder: WidgetRenderer.Placeholder,
        today: LocalDate = LocalDate.now(ZoneOffset.UTC),
    ): Snapshot {
        val failed = placeholder == WidgetRenderer.Placeholder.FAILED
        val unknown = Snapshot(if (failed) State.FAILED else State.CHECKING)
        if (data == null) return if (placeholder == WidgetRenderer.Placeholder.SIGNED_OUT) Snapshot(State.SETUP) else unknown
        val counts = data.contributions.days.associate { it.date to it.count }
        val yesterday = today.minusDays(1)
        val todayCount = counts[today]
        val yesterdayCount = counts[yesterday]
        val active = (todayCount ?: 0) > 0
        if (!active && (yesterdayCount ?: 0) <= 0) {
            // Missing days or a cache from before rollover cannot establish a broken streak.
            val checkedDay = Instant.ofEpochMilli(data.fetchedAt).atOffset(ZoneOffset.UTC).toLocalDate()
            if (failed || todayCount == null || yesterdayCount == null || checkedDay.isBefore(today)) return unknown
            val hadStreak = counts.any { (date, count) -> date.isBefore(yesterday) && count > 0 }
            return Snapshot(if (hadStreak) State.BROKEN else State.ZERO, 0)
        }
        var day = if (active) today else yesterday
        var count = 0
        while ((counts[day] ?: 0) > 0) {
            count++
            day = day.minusDays(1)
        }
        val state = if (failed) State.FAILED else if (active) State.ACTIVE else State.PENDING
        return Snapshot(state, count, lowerBound = counts[day] == null)
    }

    fun draw(canvas: Canvas, area: RectF, scale: Float, context: Context, font: NumberFont,
             snapshot: Snapshot, widthDp: Float, heightDp: Float) {
        if (area.isEmpty) return
        val clip = canvas.save()
        canvas.clipRect(area)
        fun dp(value: Float) = scale * value
        val compact = heightDp < 100f
        val wide = widthDp >= 230f && heightDp < 210f
        val tall = heightDp >= 220f
        val accent = if (snapshot.state == State.ACTIVE) ACTIVE else MUTED
        val ink = Paint(Paint.ANTI_ALIAS_FLAG)
        val text = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.DEFAULT }
        fun caption(value: String, x: Float, centerY: Float, width: Float, size: Float, color: Int) {
            text.textSize = dp(size)
            text.color = color
            canvas.drawText(WidgetRenderer.ellipsize(value, text, width), x,
                centerY - (text.ascent() + text.descent()) / 2f, text)
        }

        // Keep the header and footer inside the content area even on short widgets.
        val inset = minOf(dp(if (compact) 2f else 3f), area.width() / 4f, area.height() / 4f)
        val left = area.left + inset
        val right = area.right - inset
        val contentWidth = (right - left).coerceAtLeast(0f)
        val markSize = minOf(dp(if (compact) 10f else 15f), area.height() / 4f, contentWidth)
        val headerSize = if (compact) 9f else 12f
        val footerSize = if (compact) 8.5f else 11f
        text.textSize = dp(headerSize)
        val headerHeight = maxOf(markSize, text.fontMetrics.run { descent - ascent })
        text.textSize = dp(footerSize)
        val footerHeight = maxOf(dp(if (compact) 4f else 5f), text.fontMetrics.run { descent - ascent })
        val headerY = area.top + inset + headerHeight / 2f
        val footerY = area.bottom - inset - footerHeight / 2f
        ProfileIcons.draw(canvas, "https://github.com", left + markSize / 2f, headerY, markSize, MUTED)
        val headerInset = markSize + dp(if (compact) 4f else 7f)
        caption(if (compact) "Streak" else "GitHub streak", left + headerInset, headerY,
            (contentWidth - headerInset).coerceAtLeast(0f), headerSize, MUTED)

        val gap = dp(if (compact) 2f else 5f)
        val dividerY = footerY - footerHeight / 2f - gap
        val numberTop = headerY + headerHeight / 2f + gap
        val numberBottom = dividerY - if (compact) 0f else gap
        val numberHeight = numberBottom - numberTop
        val digits = snapshot.count?.let {
            NumberFormat.getIntegerInstance().format(it) + if (snapshot.lowerBound) "+" else ""
        } ?: "?"
        if (numberHeight > 0f && contentWidth > 0f) {
            val preferredSize = when {
                compact -> 35f
                wide -> 82f
                tall && widthDp >= 230f -> 118f
                tall -> 90f
                else -> 67f
            }
            val number = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = NumberFont.typeface(context, if (font == NumberFont.DOT_MATRIX) NumberFont.SYSTEM else font, 700)
                color = Color.WHITE
                textSize = dp(preferredSize)
            }
            val unit = if (snapshot.count == 1) "day" else "days"
            text.textSize = dp(13f)
            val unitWidth = if (snapshot.count != null && !compact) text.measureText(unit) else 0f
            val unitGap = if (unitWidth > 0f) dp(6f) else 0f
            val numberWidth = (contentWidth - unitWidth - unitGap).coerceAtLeast(0f)
            val metrics = number.fontMetrics
            val measuredWidth = number.measureText(digits)
            val measuredHeight = metrics.descent - metrics.ascent
            if (measuredWidth > 0f && measuredHeight > 0f && numberWidth > 0f) {
                number.textSize *= minOf(1f, numberWidth / measuredWidth, numberHeight / measuredHeight)
                val numberMetrics = number.fontMetrics
                val baseline = (numberTop + numberBottom - numberMetrics.ascent - numberMetrics.descent) / 2f
                canvas.drawText(digits, left, baseline, number)
                if (unitWidth > 0f && numberHeight >= text.fontMetrics.run { descent - ascent }) {
                    val unitX = left + number.measureText(digits) + unitGap
                    val unitMetrics = text.fontMetrics
                    val unitCenter = (baseline + numberMetrics.descent -
                        (unitMetrics.descent - unitMetrics.ascent) / 2f)
                        .coerceIn(numberTop + (unitMetrics.descent - unitMetrics.ascent) / 2f,
                            numberBottom - (unitMetrics.descent - unitMetrics.ascent) / 2f)
                    caption(unit, unitX, unitCenter, (right - unitX).coerceAtLeast(0f), 13f, MUTED)
                }
            }
        }

        if (!compact && dividerY >= numberTop && dividerY <= area.bottom) {
            ink.color = BORDER
            ink.strokeWidth = dp(.75f)
            canvas.drawLine(left, dividerY, right, dividerY, ink)
        }
        val status = when (snapshot.state) {
            State.ACTIVE -> "Active today"
            State.PENDING -> if (compact) "Pending" else "No activity today"
            State.BROKEN -> "Streak ended"
            State.ZERO -> "No streak yet"
            State.CHECKING -> "Checking?"
            State.FAILED -> "Update failed"
            State.SETUP -> "Set up GitHub"
        }
        ink.color = accent
        val dot = minOf(dp(if (compact) 2f else 2.5f), contentWidth / 2f)
        canvas.drawCircle(left + dot, footerY, dot, ink)
        val statusInset = dp(if (compact) 9f else 12f)
        val footer = if (compact && snapshot.count != null) {
            val unit = if (snapshot.count == 1) "day" else "days"
            "$unit ? $status"
        } else status
        caption(footer, left + statusInset, footerY, (contentWidth - statusInset).coerceAtLeast(0f),
            footerSize, if (snapshot.state == State.ACTIVE) ACTIVE else MUTED)
        canvas.restoreToCount(clip)
    }

    fun drawSurface(canvas: Canvas, area: RectF, radius: Float, scale: Float, opacity: Int) {
        val alpha = opacity * 255 / 100
        val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ColorUtils.setAlphaComponent(SURFACE, alpha)
        }
        canvas.drawRoundRect(area, radius, radius, ink)
        if (opacity < 30) return
        val stroke = scale
        val edge = RectF(area).apply { inset(stroke / 2f, stroke / 2f) }
        ink.color = ColorUtils.setAlphaComponent(BORDER, alpha)
        ink.style = Paint.Style.STROKE
        ink.strokeWidth = stroke
        canvas.drawRoundRect(edge, radius - stroke / 2f, radius - stroke / 2f, ink)
    }
}
