package com.dayos.scheduling.model

import kotlinx.serialization.Serializable
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit

@Serializable
enum class SchedulingMode {
    AUTOMATIC,
    ASSISTED,
    MANUAL
}

@Serializable
enum class ItemKind {
    FIXED_COMMITMENT,
    FLEXIBLE_TASK,
    RECURRING_HABIT,
    DEADLINE_DRIVEN,
    OPTIONAL_TASK
}

@Serializable
enum class BlockStatus {
    PLANNED,
    IN_PROGRESS,
    COMPLETED,
    SKIPPED
}

@Serializable
enum class EnergyPreference {
    HIGH_FOCUS,
    MODERATE,
    LOW_ENERGY,
    PHYSICAL,
    ANY
}

@Serializable
enum class PriorityLevel(val weight: Double) {
    CRITICAL(4.0),
    HIGH(3.0),
    MEDIUM(2.0),
    LOW(1.0)
}

/**
 * A closed-open time interval [startMinute, endMinute) in minutes from midnight (0..1440).
 */
@Serializable
data class TimeWindow(
    val startMinute: Int,
    val endMinute: Int
) {
    init {
        require(startMinute in 0..1440) { "startMinute must be in 0..1440, got $startMinute" }
        require(endMinute in 0..1440) { "endMinute must be in 0..1440, got $endMinute" }
        require(endMinute > startMinute) { "endMinute ($endMinute) must be > startMinute ($startMinute)" }
    }

    val durationMinutes: Int get() = endMinute - startMinute

    fun overlaps(other: TimeWindow): Boolean =
        startMinute < other.endMinute && other.startMinute < endMinute

    fun contains(minute: Int): Boolean = minute in startMinute until endMinute

    fun toStartLocalTime(): LocalTime = LocalTime.of(startMinute / 60, startMinute % 60)

    fun toEndLocalTime(): LocalTime =
        if (endMinute == 1440) LocalTime.of(23, 59) else LocalTime.of(endMinute / 60, endMinute % 60)

    companion object {
        fun of(start: LocalTime, end: LocalTime): TimeWindow {
            val s = start.hour * 60 + start.minute
            val e = end.hour * 60 + end.minute
            return TimeWindow(s, if (e <= s) 1440 else e)
        }
    }
}

@Serializable
data class SchedulingPreferences(
    val mode: SchedulingMode = SchedulingMode.ASSISTED,
    val wakeUpMinute: Int = 7 * 60,          // 07:00
    val sleepMinute: Int = 23 * 60,          // 23:00
    val peakFocusWindows: List<TimeWindow> = listOf(
        TimeWindow(9 * 60, 12 * 60),         // 09:00 - 12:00
        TimeWindow(15 * 60, 18 * 60)         // 15:00 - 18:00
    ),
    val mealWindows: List<TimeWindow> = listOf(
        TimeWindow(8 * 60, 8 * 60 + 30),     // 08:00 - 08:30 Breakfast
        TimeWindow(13 * 60, 13 * 60 + 45),   // 13:00 - 13:45 Lunch
        TimeWindow(20 * 60, 20 * 60 + 45)    // 20:00 - 20:45 Dinner
    ),
    val minBreakMinutes: Int = 10,
    val deepWorkBreakMinutes: Int = 15,
    val maxDailyScheduledMinutes: Int = 9 * 60, // 9 hours realistic capacity
    val slotGranularityMinutes: Int = 15
)

/**
 * Input item to be placed on a day's schedule.
 */
data class SchedulableItem(
    val id: String,
    val title: String,
    val kind: ItemKind,
    val estimatedMinutes: Int,
    val minChunkMinutes: Int = minOf(30, estimatedMinutes),
    val priority: PriorityLevel = PriorityLevel.MEDIUM,
    val goalId: String? = null,
    val goalImportance: Double = 1.0, // 0.5..3.0
    val deadline: LocalDateTime? = null,
    val dependencyIds: Set<String> = emptySet(),
    val energyPreference: EnergyPreference = EnergyPreference.ANY,
    val preferredWindow: TimeWindow? = null,
    val allowSplitting: Boolean = false,
    val fixedWindow: TimeWindow? = null, // non-null for FIXED_COMMITMENT
    val isLocked: Boolean = false,
    val category: String = "General"
)

/**
 * A concrete scheduled block on a specific date.
 */
data class ScheduleBlock(
    val id: String,
    val date: LocalDate,
    val title: String,
    val kind: ItemKind,
    val window: TimeWindow,
    val sourceItemId: String? = null,
    val goalId: String? = null,
    val externalCalendarEventId: String? = null,
    val isDayosManaged: Boolean = true,
    val isLocked: Boolean = false,
    val status: BlockStatus = BlockStatus.PLANNED,
    val category: String = "General",
    val priorityScore: Double = 0.0
) {
    val isMovable: Boolean
        get() = isDayosManaged &&
            !isLocked &&
            kind != ItemKind.FIXED_COMMITMENT &&
            status == BlockStatus.PLANNED
}

@Serializable
enum class ChangeType {
    ADDED,
    MOVED,
    RESIZED,
    UNSCHEDULED,
    COMPLETED_EARLY_REALLOCATED,
    CONFLICT_DETECTED
}

data class ScheduleChange(
    val blockId: String,
    val title: String,
    val type: ChangeType,
    val previousWindow: TimeWindow?,
    val newWindow: TimeWindow?,
    val reason: String
)

data class UnscheduledItem(
    val item: SchedulableItem,
    val reason: String
)

data class SchedulePlan(
    val date: LocalDate,
    val modeApplied: SchedulingMode,
    val blocks: List<ScheduleBlock>,
    val previousBlocks: List<ScheduleBlock>,
    val changes: List<ScheduleChange>,
    val unscheduled: List<UnscheduledItem>,
    val totalScheduledMinutes: Int,
    val availableRemainingMinutes: Int,
    val requiresApproval: Boolean
)

data class FreeSlotRecommendation(
    val item: SchedulableItem,
    val score: Double,
    val suggestedWindow: TimeWindow,
    val rationale: String
)

data class GoalWeeklyTrack(
    val goalId: String,
    val goalName: String,
    val trackName: String,
    val weeklyMinutes: Int,
    val preferredSessionMinutes: Int = 60,
    val priority: PriorityLevel = PriorityLevel.HIGH,
    val goalImportance: Double = 2.0,
    val energyPreference: EnergyPreference = EnergyPreference.HIGH_FOCUS,
    val preferredDays: Set<DayOfWeek> = DayOfWeek.entries.toSet()
)

fun minutesBetween(from: LocalDateTime, to: LocalDateTime): Long =
    ChronoUnit.MINUTES.between(from, to)
