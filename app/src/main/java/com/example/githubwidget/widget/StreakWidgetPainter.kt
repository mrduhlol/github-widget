package com.example.githubwidget.widget

import android.content.Context
import com.example.githubwidget.R
import com.example.githubwidget.data.AppLocale
import com.example.githubwidget.data.UserData
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

internal object StreakWidgetPainter {
    const val SURFACE = 0xFF0D1117.toInt()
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

        fun description(context: Context): String {
            val localized = AppLocale.wrap(context)
            val locale = AppLocale.activeLocale(localized)
            val nf = NumberFormat.getIntegerInstance(locale)
            val days = count?.let {
                when {
                    lowerBound && it == 1 -> localized.getString(R.string.widget_streak_cd_at_least_one)
                    lowerBound -> localized.getString(R.string.widget_streak_cd_at_least_many, nf.format(it))
                    it == 1 -> localized.getString(R.string.widget_streak_cd_days_one)
                    else -> localized.getString(R.string.widget_streak_cd_days_many, nf.format(it))
                }
            }
            val stateDesc = localized.getString(
                when (state) {
                    State.ACTIVE -> R.string.widget_streak_state_active_desc
                    State.PENDING -> R.string.widget_streak_state_pending_desc
                    State.BROKEN -> R.string.widget_streak_state_broken_desc
                    State.ZERO -> R.string.widget_streak_state_zero_desc
                    State.CHECKING -> R.string.widget_streak_state_checking_desc
                    State.FAILED -> R.string.widget_streak_state_failed_desc
                    State.SETUP -> R.string.widget_streak_state_setup_desc
                },
            )
            return listOfNotNull(
                localized.getString(R.string.widget_streak_cd_title),
                days,
                stateDesc,
            ).joinToString(" ")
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
}
