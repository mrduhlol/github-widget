package com.example.githubwidget.ui.stats

import com.example.githubwidget.data.Day
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class StudioContributionsTest {
    private val today = LocalDate.of(2024, 3, 1)

    @Test fun unorderedDaysFillCalendarSlotsAndExcludeBothOutsideDates() {
        val days = listOf(
            Day(today, 12, 4),
            Day(today.minusDays(119), 99, 4),
            Day(today.minusDays(2), 7, 3),
            Day(today.plusDays(1), 88, 4),
            Day(today.minusDays(118), 3, 1),
        )
        assertEquals(listOf(3) + List(115) { 0 } + listOf(7, 0, 12), studioCounts(days, today))
    }

    @Test fun staleDataLeavesTrailingDaysEmpty() {
        val days = listOf(Day(today.minusDays(3), 8, 2))
        assertEquals(List(115) { 0 } + listOf(8, 0, 0, 0), studioCounts(days, today))
    }

    @Test fun emptyHistoryProducesAFlatSkyline() {
        assertEquals(List(119) { 0 }, studioCounts(emptyList(), today))
        assertEquals(0f, skylineHeight(0, 0), 0f)
        assertEquals(0f, skylineHeight(0, 280), 0f)
    }

    @Test fun heightIncreasesUpToThePeakAndStaysBounded() {
        val heights = (0..280).map { skylineHeight(it, 280) }
        assertTrue(heights.zipWithNext().all { (a, b) -> a < b })
        assertEquals(1f, heights.last(), 0f)
        assertEquals(1f, skylineHeight(281, 280), 0f)
    }

    @Test fun aSpikeKeepsSmallCountsVisibleAtTheMockScale() {
        assertEquals(0.13152948f, skylineHeight(1, 280), 0.000001f)
        assertEquals(0.13152948f, skylineHeight(10, 2800), 0.000001f)
    }
}
