package com.dayos.scheduling.engine

import com.dayos.scheduling.model.GoalWeeklyTrack
import com.dayos.scheduling.model.ItemKind
import com.dayos.scheduling.model.SchedulableItem
import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.math.ceil

/**
 * Distributes weekly goal commitments (e.g., DSA 10h, Dev 6h, CS 4h, Interview Prep 2h)
 * into balanced daily [SchedulableItem] sessions across the week without creating impossible days.
 */
class GoalTimeAllocator {

    fun generateWeeklySessions(
        weekStart: LocalDate,
        tracks: List<GoalWeeklyTrack>,
        maxGoalMinutesPerDay: Int = 5 * 60
    ): Map<LocalDate, List<SchedulableItem>> {
        val days = (0..6).map { weekStart.plusDays(it.toLong()) }
        val dayBuckets = days.associateWith { mutableListOf<SchedulableItem>() }.toMutableMap()
        val dayLoad = days.associateWith { 0 }.toMutableMap()

        // Process higher priority / larger tracks first
        val sortedTracks = tracks.sortedWith(
            compareByDescending<GoalWeeklyTrack> { it.priority.weight }
                .thenByDescending { it.goalImportance }
                .thenByDescending { it.weeklyMinutes }
        )

        for (track in sortedTracks) {
            if (track.weeklyMinutes <= 0) continue
            val sessionLen = track.preferredSessionMinutes.coerceIn(25, 120)
            val totalSessions = ceil(track.weeklyMinutes.toDouble() / sessionLen.toDouble()).toInt()
            var remainingMinutes = track.weeklyMinutes

            val eligibleDays = days.filter { it.dayOfWeek in track.preferredDays }.ifEmpty { days }

            for (sessionIndex in 1..totalSessions) {
                val thisDuration = minOf(sessionLen, remainingMinutes)
                if (thisDuration < 15) break

                // Pick the eligible day with lowest current load (and prefer days that don't already have this track)
                val chosenDay = eligibleDays.minWithOrNull(
                    compareBy<LocalDate> { day ->
                        val sameTrackCount = dayBuckets[day]!!.count { it.id.startsWith("goal_${track.goalId}_${track.trackName}_") }
                        sameTrackCount * 180 + (dayLoad[day] ?: 0)
                    }
                ) ?: break

                val currentLoad = dayLoad[chosenDay] ?: 0
                if (currentLoad + thisDuration > maxGoalMinutesPerDay && eligibleDays.all { (dayLoad[it] ?: 0) + thisDuration > maxGoalMinutesPerDay }) {
                    // Cap reached across all eligible days; avoid creating impossible schedules
                    break
                }

                val item = SchedulableItem(
                    id = "goal_${track.goalId}_${track.trackName}_${chosenDay}_$sessionIndex",
                    title = "${track.trackName} (${track.goalName})",
                    kind = ItemKind.FLEXIBLE_TASK,
                    estimatedMinutes = thisDuration,
                    minChunkMinutes = minOf(30, thisDuration),
                    priority = track.priority,
                    goalId = track.goalId,
                    goalImportance = track.goalImportance,
                    energyPreference = track.energyPreference,
                    allowSplitting = false,
                    category = track.goalName
                )
                dayBuckets[chosenDay]!!.add(item)
                dayLoad[chosenDay] = currentLoad + thisDuration
                remainingMinutes -= thisDuration
            }
        }

        return dayBuckets
    }

    /**
     * Computes today's proportional sessions for a single day given active weekly tracks.
     */
    fun generateSessionsForDate(
        date: LocalDate,
        tracks: List<GoalWeeklyTrack>,
        maxGoalMinutesPerDay: Int = 5 * 60
    ): List<SchedulableItem> {
        val monday = date.with(DayOfWeek.MONDAY)
        return generateWeeklySessions(monday, tracks, maxGoalMinutesPerDay)[date].orEmpty()
    }
}
