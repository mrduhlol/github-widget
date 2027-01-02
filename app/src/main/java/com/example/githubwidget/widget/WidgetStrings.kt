package com.example.githubwidget.widget

import android.content.Context
import android.text.format.DateFormat
import com.example.githubwidget.R
import com.example.githubwidget.design.WidgetLayout
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

internal object WidgetStrings {
    fun layoutLabel(context: Context, layout: WidgetLayout): String = context.getString(
        when (layout) {
            WidgetLayout.CLASSIC -> R.string.widget_layout_classic
            WidgetLayout.GRAPH -> R.string.widget_layout_graph
            WidgetLayout.NUMBERS -> R.string.widget_layout_numbers
            WidgetLayout.STREAK -> R.string.widget_streak
            WidgetLayout.WEEKLY_GOAL -> R.string.widget_goal
            WidgetLayout.WEEKLY_GOAL_METER -> R.string.widget_goal_meter
            WidgetLayout.WEEKLY_GOAL_WEEK -> R.string.widget_goal_week
            WidgetLayout.WEEKLY_GOAL_ASCENT -> R.string.widget_goal_ascent
            WidgetLayout.PROFILE -> R.string.widget_layout_profile
            WidgetLayout.PR_INBOX -> R.string.widget_pr_inbox
            WidgetLayout.REVIEW_NEXT -> R.string.widget_review_next
            WidgetLayout.REVIEW_QUEUE -> R.string.widget_review_queue
        },
    )

    /**
     * Positive letter-spacing works well for Latin scripts, but breaks shaping
     * for complex scripts such as Devanagari and looks overly wide in CJK.
     */
    fun supportsTracking(text: String): Boolean = text.all { it.code < 0x0250 }

    fun monthDayPattern(locale: Locale): String =
        runCatching { DateFormat.getBestDateTimePattern(locale, "MMMd") }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?: "MMM d"

    fun formatMonthDay(date: LocalDate, locale: Locale): String {
        val pattern = monthDayPattern(locale)
        return runCatching { DateTimeFormatter.ofPattern(pattern, locale).format(date) }
            .getOrElse { DateTimeFormatter.ofPattern("MMM d", locale).format(date) }
    }

    fun formatWeekRange(monday: LocalDate, locale: Locale): String {
        val sunday = monday.plusDays(6)
        val pattern = monthDayPattern(locale)
        val formatter = runCatching { DateTimeFormatter.ofPattern(pattern, locale) }
            .getOrElse { DateTimeFormatter.ofPattern("MMM d", locale) }
        val start = formatter.format(monday)
        val end = if (monday.month == sunday.month && pattern.trimEnd().endsWith("d")) {
            NumberFormat.getIntegerInstance(locale).format(sunday.dayOfMonth)
        } else {
            formatter.format(sunday)
        }
        return "$start–$end"
    }
}
