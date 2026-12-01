package com.dayos.scheduling.engine

import com.dayos.scheduling.model.EnergyPreference
import com.dayos.scheduling.model.ItemKind
import com.dayos.scheduling.model.SchedulableItem
import com.dayos.scheduling.model.SchedulingPreferences
import com.dayos.scheduling.model.TimeWindow
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import kotlin.math.exp

/**
 * Deterministic multi-factor priority scorer for weighted constraint scheduling.
 * Evaluates base priority, deadline urgency curve, item kind, goal importance,
 * and time-of-day energy alignment.
 */
class PriorityScorer {

    fun baseScore(
        item: SchedulableItem,
        referenceNow: LocalDateTime
    ): Double {
        // 1. Base priority weight (10..40)
        val priorityComponent = item.priority.weight * 10.0

        // 2. Kind multiplier / boost
        val kindComponent = when (item.kind) {
            ItemKind.FIXED_COMMITMENT -> 1000.0
            ItemKind.DEADLINE_DRIVEN -> 28.0
            ItemKind.RECURRING_HABIT -> 22.0
            ItemKind.FLEXIBLE_TASK -> 16.0
            ItemKind.OPTIONAL_TASK -> 4.0
        }

        // 3. Deadline urgency curve (exponential rise as deadline approaches)
        val deadlineComponent = item.deadline?.let { dl ->
            val hoursLeft = ChronoUnit.MINUTES.between(referenceNow, dl) / 60.0
            when {
                hoursLeft <= 0.0 -> 55.0 // Overdue!
                hoursLeft <= 6.0 -> 48.0
                hoursLeft <= 24.0 -> 36.0 * exp(-hoursLeft / 36.0) + 14.0
                hoursLeft <= 72.0 -> 22.0 * exp(-(hoursLeft - 24.0) / 48.0) + 6.0
                else -> 8.0 * exp(-(hoursLeft - 72.0) / 168.0)
            }
        } ?: 0.0

        // 4. Goal importance (0.5..3.0 -> 4..24)
        val goalComponent = item.goalImportance.coerceIn(0.5, 3.0) * 8.0

        return priorityComponent + kindComponent + deadlineComponent + goalComponent
    }

    /**
     * Evaluates how well a candidate time window fits an item given user energy preferences,
     * preferred window, and slot fragmentation penalty.
     */
    fun slotFitScore(
        item: SchedulableItem,
        candidateWindow: TimeWindow,
        enclosingSlot: TimeWindow,
        preferences: SchedulingPreferences
    ): Double {
        var score = 0.0

        // Preferred explicit window match
        item.preferredWindow?.let { pref ->
            if (pref.overlaps(candidateWindow)) {
                val overlapStart = maxOf(pref.startMinute, candidateWindow.startMinute)
                val overlapEnd = minOf(pref.endMinute, candidateWindow.endMinute)
                val ratio = (overlapEnd - overlapStart).toDouble() / candidateWindow.durationMinutes.toDouble()
                score += 25.0 * ratio
            }
        }

        // Energy alignment with peak focus windows
        val overlapsPeak = preferences.peakFocusWindows.any { it.overlaps(candidateWindow) }
        score += when (item.energyPreference) {
            EnergyPreference.HIGH_FOCUS -> if (overlapsPeak) 18.0 else -6.0
            EnergyPreference.MODERATE -> if (overlapsPeak) 6.0 else 6.0
            EnergyPreference.LOW_ENERGY -> if (overlapsPeak) -10.0 else 14.0
            EnergyPreference.PHYSICAL -> {
                // Physical workouts fit nicely late morning, late afternoon, or early evening
                val mid = (candidateWindow.startMinute + candidateWindow.endMinute) / 2
                if (mid in (6 * 60)..(8 * 60 + 30) || mid in (16 * 60)..(19 * 60 + 30)) 14.0 else 2.0
            }
            EnergyPreference.ANY -> 4.0
        }

        // Tight-fit bonus: prefer slots that don't leave unusable tiny scraps (< 20 min)
        val leftover = enclosingSlot.durationMinutes - candidateWindow.durationMinutes
        if (leftover == 0) {
            score += 8.0
        } else if (leftover in 1..19) {
            score -= 5.0
        }

        // Slight earlier-in-day preference for high-priority/deadline items to reduce slippage risk
        val dayProgress = (candidateWindow.startMinute - preferences.wakeUpMinute).toDouble() /
            maxOf(1, preferences.sleepMinute - preferences.wakeUpMinute).toDouble()
        if (item.kind == ItemKind.DEADLINE_DRIVEN || item.priority.weight >= 3.0) {
            score += (1.0 - dayProgress.coerceIn(0.0, 1.0)) * 8.0
        }

        return score
    }
}
