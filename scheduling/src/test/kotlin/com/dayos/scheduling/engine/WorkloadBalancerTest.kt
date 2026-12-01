package com.dayos.scheduling.engine

import com.dayos.scheduling.model.ItemKind
import com.dayos.scheduling.model.PriorityLevel
import com.dayos.scheduling.model.SchedulableItem
import com.dayos.scheduling.model.ScheduleBlock
import com.dayos.scheduling.model.SchedulingPreferences
import com.dayos.scheduling.model.TimeWindow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class WorkloadBalancerTest {

    private val balancer = WorkloadBalancer()
    private val today = LocalDate.of(2026, 12, 2) // Wednesday
    private val now = LocalDateTime.of(today, LocalTime.of(10, 0))

    @Test
    fun `detects overload and unscheduled deadline risk accurately`() {
        val overloadedBlocks = listOf(
            ScheduleBlock("b1", today, "Block 1", ItemKind.FLEXIBLE_TASK, TimeWindow(8 * 60, 13 * 60)),
            ScheduleBlock("b2", today, "Block 2", ItemKind.FLEXIBLE_TASK, TimeWindow(14 * 60, 19 * 60))
        ) // 10 hours vs 8 hour cap

        val urgentTask = SchedulableItem(
            id = "t_due",
            title = "DBMS Lab Submission",
            kind = ItemKind.DEADLINE_DRIVEN,
            estimatedMinutes = 60,
            priority = PriorityLevel.CRITICAL,
            deadline = LocalDateTime.of(today, LocalTime.of(20, 0))
        )

        val report = balancer.analyze(
            today = today,
            now = now,
            todayBlocks = overloadedBlocks,
            pendingItems = listOf(urgentTask),
            goalPaces = listOf(GoalPaceInput("g1", "SWE Prep", 12 * 60, 60)),
            preferences = SchedulingPreferences(maxDailyScheduledMinutes = 8 * 60)
        )

        val categories = report.insights.map { it.category }.toSet()
        assertTrue(InsightCategory.OVERLOAD_WARNING in categories)
        assertTrue(InsightCategory.DEADLINE_RISK in categories)
        assertTrue(InsightCategory.GOAL_BEHIND_PACE in categories)
        assertEquals(5, report.dailyWorkloads.size)
    }

    @Test
    fun `habit analytics computes streak, longest streak, and 14-day heatmap`() {
        val dates = setOf(
            today,
            today.minusDays(1),
            today.minusDays(2),
            today.minusDays(5),
            today.minusDays(6),
            today.minusDays(7),
            today.minusDays(8)
        )
        val stats = HabitAnalytics.computeStats("h1", dates, today)
        assertEquals(3, stats.currentStreak)
        assertEquals(4, stats.longestStreak)
        assertEquals(14, stats.last14DaysCompleted.size)
        assertTrue(stats.last14DaysCompleted.last())
    }
}
