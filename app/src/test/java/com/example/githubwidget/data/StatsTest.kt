package com.example.githubwidget.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class StatsTest {
    @Test
    fun cachedContributionsAgeAcrossMidnightAndMonthBoundaries() {
        val lastDay = LocalDate.of(2026, 11, 30)
        val days = listOf(Day(lastDay.minusDays(1), 3, 1), Day(lastDay, 4, 1))
        val cache = Contributions("octocat", 7, days)

        assertEquals(4, Stats.from(cache, lastDay).today)

        val yesterday = Stats.from(cache, lastDay.plusDays(1))
        assertEquals(0, yesterday.today)
        assertEquals(2, yesterday.currentStreak)
        assertEquals(0, yesterday.thisMonth)
        assertEquals(YearMonth.of(2026, 12) to 0, yesterday.months.last())

        val older = Stats.from(cache, lastDay.plusDays(30))
        assertEquals(0, older.currentStreak)
        assertEquals(0, older.last30)
        assertEquals(2, older.longestStreak)
        assertEquals(7, older.total)
    }

    @Test
    fun missingCalendarDayBreaksAStreak() {
        val today = LocalDate.of(2026, 11, 30)
        val cache = Contributions("octocat", 7, listOf(
            Day(today.minusDays(2), 3, 1),
            Day(today, 4, 1),
        ))

        val stats = Stats.from(cache, today)
        assertEquals(1, stats.currentStreak)
        assertEquals(1, stats.longestStreak)
    }
}
