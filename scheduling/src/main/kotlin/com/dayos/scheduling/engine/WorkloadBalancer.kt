package com.dayos.scheduling.engine

import com.dayos.scheduling.model.BlockStatus
import com.dayos.scheduling.model.ItemKind
import com.dayos.scheduling.model.SchedulableItem
import com.dayos.scheduling.model.ScheduleBlock
import com.dayos.scheduling.model.SchedulingPreferences
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

enum class InsightSeverity { INFO, WARNING, CRITICAL }

enum class InsightCategory {
    OVERLOAD_WARNING,
    DEADLINE_RISK,
    GOAL_BEHIND_PACE,
    DEEP_WORK_OPPORTUNITY,
    WORKLOAD_BALANCED
}

data class ScheduleInsight(
    val category: InsightCategory,
    val severity: InsightSeverity,
    val title: String,
    val detail: String,
    val actionableHint: String
)

data class GoalPaceInput(
    val goalId: String,
    val goalName: String,
    val weeklyTargetMinutes: Int,
    val loggedMinutesThisWeek: Int
)

data class DayWorkloadSummary(
    val date: LocalDate,
    val plannedMinutes: Int,
    val capacityMinutes: Int,
    val utilizationRatio: Double
)

data class IntelligenceReport(
    val insights: List<ScheduleInsight>,
    val dailyWorkloads: List<DayWorkloadSummary>,
    val overallFocusScore: Int // 0..100
)

/**
 * Deterministic local intelligence engine for workload balancing, deadline risk analysis,
 * goal pacing, and deep-work quality scoring. Zero external AI API dependencies.
 */
class WorkloadBalancer {

    fun analyze(
        today: LocalDate,
        now: LocalDateTime,
        todayBlocks: List<ScheduleBlock>,
        pendingItems: List<SchedulableItem>,
        goalPaces: List<GoalPaceInput>,
        preferences: SchedulingPreferences
    ): IntelligenceReport {
        val insights = mutableListOf<ScheduleInsight>()
        val activeBlocks = todayBlocks.filter { it.status != BlockStatus.SKIPPED }
        val plannedToday = activeBlocks.sumOf { it.window.durationMinutes }
        val capacity = maxOf(60, preferences.maxDailyScheduledMinutes)
        val utilToday = plannedToday.toDouble() / capacity.toDouble()

        // 1. Overload detection
        if (utilToday > 1.0) {
            val excess = plannedToday - capacity
            insights.add(
                ScheduleInsight(
                    category = InsightCategory.OVERLOAD_WARNING,
                    severity = InsightSeverity.CRITICAL,
                    title = "Today is overloaded by ${excess}m",
                    detail = "Planned ${plannedToday / 60}h ${plannedToday % 60}m exceeds your realistic ${capacity / 60}h capacity.",
                    actionableHint = "Defer low-priority or optional blocks to tomorrow to protect focus and breaks."
                )
            )
        } else if (utilToday > 0.85) {
            insights.add(
                ScheduleInsight(
                    category = InsightCategory.OVERLOAD_WARNING,
                    severity = InsightSeverity.WARNING,
                    title = "Tight schedule (${(utilToday * 100).toInt()}% capacity)",
                    detail = "Little buffer remains if an unexpected commitment arises today.",
                    actionableHint = "Keep 45–60m unscheduled as buffer or enable Assisted rescheduling."
                )
            )
        }

        // 2. Deadline risk detection
        val urgentUnscheduled = pendingItems.filter { item ->
            item.deadline != null &&
                item.kind != ItemKind.FIXED_COMMITMENT &&
                activeBlocks.none { it.sourceItemId == item.id }
        }.filter { item ->
            val hoursLeft = ChronoUnit.HOURS.between(now, item.deadline)
            hoursLeft in -24..36
        }

        if (urgentUnscheduled.isNotEmpty()) {
            val top = urgentUnscheduled.minByOrNull { it.deadline!! }!!
            val hoursLeft = ChronoUnit.HOURS.between(now, top.deadline)
            val timing = if (hoursLeft <= 0) "overdue" else "due in ${hoursLeft}h"
            insights.add(
                ScheduleInsight(
                    category = InsightCategory.DEADLINE_RISK,
                    severity = InsightSeverity.CRITICAL,
                    title = "Unscheduled deadline: ${top.title}",
                    detail = "'${top.title}' (${top.estimatedMinutes}m) is $timing and not yet on today's timeline.",
                    actionableHint = "Tap Replan on Schedule to slot it into your next available high-focus window."
                )
            )
        }

        // 3. Goal pacing check (dayOfWeek 1=Mon..7=Sun)
        val weekProgress = today.dayOfWeek.value.toDouble() / 7.0
        for (goal in goalPaces) {
            if (goal.weeklyTargetMinutes <= 0) continue
            val expectedSoFar = (goal.weeklyTargetMinutes * weekProgress).toInt()
            val deficit = expectedSoFar - goal.loggedMinutesThisWeek
            if (deficit >= 90) {
                insights.add(
                    ScheduleInsight(
                        category = InsightCategory.GOAL_BEHIND_PACE,
                        severity = InsightSeverity.WARNING,
                        title = "${goal.goalName} is behind weekly pace",
                        detail = "Logged ${goal.loggedMinutesThisWeek / 60}h of ${goal.weeklyTargetMinutes / 60}h target (deficit ~${deficit / 60}h ${deficit % 60}m).",
                        actionableHint = "Allocate an extra 60m session in your next free window."
                    )
                )
            }
        }

        // 4. Deep-work continuity check
        val deepBlocks = activeBlocks.count { it.window.durationMinutes >= 60 && it.kind != ItemKind.FIXED_COMMITMENT }
        if (activeBlocks.size >= 3 && deepBlocks == 0) {
            insights.add(
                ScheduleInsight(
                    category = InsightCategory.DEEP_WORK_OPPORTUNITY,
                    severity = InsightSeverity.INFO,
                    title = "Schedule is fragmented into short blocks",
                    detail = "None of today's flexible blocks are 60m+ deep-work sessions.",
                    actionableHint = "Batch similar DSA or project tasks into a 60–90m uninterrupted block."
                )
            )
        }

        if (insights.isEmpty()) {
            insights.add(
                ScheduleInsight(
                    category = InsightCategory.WORKLOAD_BALANCED,
                    severity = InsightSeverity.INFO,
                    title = "Workload is balanced",
                    detail = "Your schedule fits within your realistic daily capacity with no urgent unscheduled deadlines.",
                    actionableHint = "Focus on your active block and log sessions as you complete them."
                )
            )
        }

        // 5. Build 5-day workload projection (today + next 4 days based on deadlines)
        val dailyWorkloads = (0L..4L).map { offset ->
            val d = today.plusDays(offset)
            val mins = if (offset == 0L) {
                plannedToday
            } else {
                pendingItems
                    .filter { it.deadline?.toLocalDate() == d }
                    .sumOf { it.estimatedMinutes }
            }
            DayWorkloadSummary(
                date = d,
                plannedMinutes = mins,
                capacityMinutes = capacity,
                utilizationRatio = (mins.toDouble() / capacity.toDouble()).coerceIn(0.0, 1.5)
            )
        }

        // 6. Focus score (0..100)
        val completedMins = activeBlocks.filter { it.status == BlockStatus.COMPLETED }.sumOf { it.window.durationMinutes }
        val completionBonus = if (plannedToday > 0) ((completedMins.toDouble() / plannedToday) * 40.0).toInt() else 20
        val balanceScore = when {
            utilToday in 0.45..0.90 -> 45
            utilToday in 0.20..1.0 -> 35
            utilToday > 1.0 -> 15
            else -> 25
        }
        val deadlinePenalty = urgentUnscheduled.size * 12
        val overallScore = (balanceScore + completionBonus + 15 - deadlinePenalty).coerceIn(10, 100)

        return IntelligenceReport(
            insights = insights.sortedByDescending { it.severity.ordinal },
            dailyWorkloads = dailyWorkloads,
            overallFocusScore = overallScore
        )
    }
}
