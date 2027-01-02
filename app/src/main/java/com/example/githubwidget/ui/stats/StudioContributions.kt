package com.example.githubwidget.ui.stats

import com.example.githubwidget.data.Day
import java.time.LocalDate
import kotlin.math.pow

private const val SKYLINE_DAYS = 17 * 7

internal fun studioCounts(days: List<Day>, today: LocalDate = LocalDate.now()): List<Int> {
    val counts = MutableList(SKYLINE_DAYS) { 0 }
    val first = today.toEpochDay() - counts.lastIndex
    for (day in days) {
        val index = day.date.toEpochDay() - first
        if (index in 0L until SKYLINE_DAYS.toLong()) counts[index.toInt()] = day.count
    }
    return counts
}

internal fun skylineHeight(count: Int, peak: Int): Float {
    if (count <= 0 || peak <= 0) return 0f
    return (count.toDouble() / peak).coerceAtMost(1.0).pow(0.36).toFloat()
}
