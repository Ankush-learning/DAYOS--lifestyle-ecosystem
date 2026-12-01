package com.dayos.scheduling.engine

import java.time.LocalDate

data class HabitStats(
    val habitId: String,
    val currentStreak: Int,
    val longestStreak: Int,
    val consistency30DaysPercent: Int,
    val last14DaysCompleted: List<Boolean> // oldest -> today
)

/**
 * Deterministic streak and consistency calculator for Loop-style habit analytics.
 */
object HabitAnalytics {

    fun computeStats(
        habitId: String,
        completedDates: Set<LocalDate>,
        today: LocalDate = LocalDate.now()
    ): HabitStats {
        // Current streak: consecutive days ending today (or yesterday if today not yet logged)
        var currentStreak = 0
        var cursor = if (today in completedDates) today else today.minusDays(1)
        while (cursor in completedDates) {
            currentStreak++
            cursor = cursor.minusDays(1)
        }

        // Longest streak across all logged dates
        val sorted = completedDates.sorted()
        var longest = 0
        var run = 0
        var prev: LocalDate? = null
        for (d in sorted) {
            if (prev != null && prev.plusDays(1) == d) {
                run++
            } else {
                run = 1
            }
            if (run > longest) longest = run
            prev = d
        }

        // 30-day consistency %
        var hits30 = 0
        for (i in 0L until 30L) {
            if (today.minusDays(i) in completedDates) hits30++
        }
        val consistency = ((hits30.toDouble() / 30.0) * 100.0).toInt()

        // 14-day heatmap (oldest -> today)
        val heatmap = (13L downTo 0L).map { offset ->
            today.minusDays(offset) in completedDates
        }

        return HabitStats(
            habitId = habitId,
            currentStreak = currentStreak,
            longestStreak = longest,
            consistency30DaysPercent = consistency,
            last14DaysCompleted = heatmap
        )
    }
}
