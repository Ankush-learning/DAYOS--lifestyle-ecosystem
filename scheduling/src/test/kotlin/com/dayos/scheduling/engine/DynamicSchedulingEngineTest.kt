package com.dayos.scheduling.engine

import com.dayos.scheduling.model.BlockStatus
import com.dayos.scheduling.model.ChangeType
import com.dayos.scheduling.model.EnergyPreference
import com.dayos.scheduling.model.GoalWeeklyTrack
import com.dayos.scheduling.model.ItemKind
import com.dayos.scheduling.model.PriorityLevel
import com.dayos.scheduling.model.SchedulableItem
import com.dayos.scheduling.model.ScheduleBlock
import com.dayos.scheduling.model.SchedulingMode
import com.dayos.scheduling.model.SchedulingPreferences
import com.dayos.scheduling.model.TimeWindow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class DynamicSchedulingEngineTest {

    private val engine = DynamicSchedulingEngine()
    private val today = LocalDate.of(2026, 12, 2)
    private val morningNow = LocalDateTime.of(today, LocalTime.of(8, 30))

    @Test
    fun `unexpected college class detects conflict and dynamically reschedules affected tasks`() {
        val initialBlocks = listOf(
            ScheduleBlock(
                id = "blk_dsa",
                date = today,
                title = "DSA",
                kind = ItemKind.FLEXIBLE_TASK,
                window = TimeWindow(9 * 60, 10 * 60),
                sourceItemId = "task_dsa"
            ),
            ScheduleBlock(
                id = "blk_proj",
                date = today,
                title = "Project development",
                kind = ItemKind.FLEXIBLE_TASK,
                window = TimeWindow(10 * 60, 11 * 60),
                sourceItemId = "task_proj"
            ),
            ScheduleBlock(
                id = "blk_workout",
                date = today,
                title = "Workout",
                kind = ItemKind.RECURRING_HABIT,
                window = TimeWindow(11 * 60, 12 * 60),
                sourceItemId = "habit_workout"
            )
        )

        val unexpectedClass = SchedulableItem(
            id = "unexpected_class",
            title = "Unexpected College Class",
            kind = ItemKind.FIXED_COMMITMENT,
            estimatedMinutes = 120,
            fixedWindow = TimeWindow(9 * 60 + 30, 11 * 60 + 30),
            category = "College"
        )

        val prefs = SchedulingPreferences(mode = SchedulingMode.AUTOMATIC)
        val plan = engine.insertUnexpectedCommitmentAndReplan(
            date = today,
            now = morningNow,
            existingBlocks = initialBlocks,
            unexpectedCommitment = unexpectedClass,
            allPendingItems = emptyList(),
            preferences = prefs
        )

        // Fixed class must be preserved at 09:30 - 11:30
        val classBlock = plan.blocks.firstOrNull { it.title == "Unexpected College Class" }
        assertNotNull(classBlock)
        assertEquals(TimeWindow(9 * 60 + 30, 11 * 60 + 30), classBlock!!.window)
        assertTrue(classBlock.isLocked)

        // All 3 displaced blocks should be moved without overlapping the class
        val movedTitles = plan.changes.filter { it.type == ChangeType.MOVED }.map { it.title }.toSet()
        assertTrue("DSA" in movedTitles)
        assertTrue("Project development" in movedTitles)
        assertTrue("Workout" in movedTitles)

        // Zero overlaps among final blocks
        for (i in plan.blocks.indices) {
            for (j in i + 1 until plan.blocks.size) {
                assertFalse(
                    "Blocks ${plan.blocks[i].title} and ${plan.blocks[j].title} overlap",
                    plan.blocks[i].window.overlaps(plan.blocks[j].window)
                )
            }
        }
    }

    @Test
    fun `completed and locked blocks are never moved automatically`() {
        val completedBlock = ScheduleBlock(
            id = "blk_done",
            date = today,
            title = "Morning Revision",
            kind = ItemKind.FLEXIBLE_TASK,
            window = TimeWindow(9 * 60, 10 * 60),
            sourceItemId = "t1",
            status = BlockStatus.COMPLETED
        )
        val lockedBlock = ScheduleBlock(
            id = "blk_locked",
            date = today,
            title = "Deep Coding",
            kind = ItemKind.FLEXIBLE_TASK,
            window = TimeWindow(10 * 60, 11 * 60),
            sourceItemId = "t2",
            isLocked = true
        )

        val plan = engine.generateDailySchedule(
            date = today,
            now = morningNow,
            existingBlocks = listOf(completedBlock, lockedBlock),
            pendingItems = listOf(
                SchedulableItem(
                    id = "t3",
                    title = "Interview Prep",
                    kind = ItemKind.DEADLINE_DRIVEN,
                    estimatedMinutes = 60,
                    priority = PriorityLevel.CRITICAL,
                    deadline = LocalDateTime.of(today, LocalTime.of(18, 0))
                )
            ),
            preferences = SchedulingPreferences(mode = SchedulingMode.AUTOMATIC)
        )

        assertEquals(TimeWindow(9 * 60, 10 * 60), plan.blocks.first { it.id == "blk_done" }.window)
        assertEquals(TimeWindow(10 * 60, 11 * 60), plan.blocks.first { it.id == "blk_locked" }.window)
        assertTrue(plan.blocks.any { it.title == "Interview Prep" })
    }

    @Test
    fun `task dependencies are respected in schedule order`() {
        val itemA = SchedulableItem(
            id = "task_design",
            title = "Design DB Schema",
            kind = ItemKind.FLEXIBLE_TASK,
            estimatedMinutes = 60,
            priority = PriorityLevel.MEDIUM
        )
        val itemB = SchedulableItem(
            id = "task_impl",
            title = "Implement Room DAOs",
            kind = ItemKind.DEADLINE_DRIVEN,
            estimatedMinutes = 60,
            priority = PriorityLevel.CRITICAL,
            dependencyIds = setOf("task_design")
        )

        val plan = engine.generateDailySchedule(
            date = today,
            now = morningNow,
            existingBlocks = emptyList(),
            pendingItems = listOf(itemB, itemA),
            preferences = SchedulingPreferences(mode = SchedulingMode.AUTOMATIC)
        )

        val blockA = plan.blocks.first { it.sourceItemId == "task_design" }
        val blockB = plan.blocks.first { it.sourceItemId == "task_impl" }
        assertTrue(
            "Dependent task B (${blockB.window.startMinute}) must start after A (${blockA.window.endMinute})",
            blockB.window.startMinute >= blockA.window.endMinute
        )
    }

    @Test
    fun `early completion trims block and recommends highest priority pending task`() {
        val existing = listOf(
            ScheduleBlock(
                id = "blk_dsa",
                date = today,
                title = "DSA Practice",
                kind = ItemKind.FLEXIBLE_TASK,
                window = TimeWindow(9 * 60, 10 * 60 + 30),
                sourceItemId = "t_dsa",
                status = BlockStatus.IN_PROGRESS
            )
        )
        val pending = listOf(
            SchedulableItem(
                id = "t_low",
                title = "Organize Bookmarks",
                kind = ItemKind.OPTIONAL_TASK,
                estimatedMinutes = 30,
                priority = PriorityLevel.LOW
            ),
            SchedulableItem(
                id = "t_urgent",
                title = "Submit Internship Application",
                kind = ItemKind.DEADLINE_DRIVEN,
                estimatedMinutes = 30,
                priority = PriorityLevel.CRITICAL,
                deadline = LocalDateTime.of(today, LocalTime.of(17, 0))
            )
        )

        val (updated, recs) = engine.handleEarlyCompletion(
            blockId = "blk_dsa",
            completedAt = LocalTime.of(9, 45),
            existingBlocks = existing,
            pendingItems = pending,
            preferences = SchedulingPreferences(),
            now = LocalDateTime.of(today, LocalTime.of(9, 45))
        )

        val completed = updated.first { it.id == "blk_dsa" }
        assertEquals(BlockStatus.COMPLETED, completed.status)
        assertEquals(9 * 60 + 45, completed.window.endMinute)
        assertTrue(recs.isNotEmpty())
        assertEquals("Submit Internship Application", recs.first().item.title)
    }

    @Test
    fun `goal time allocator distributes internship prep hours realistically across the week`() {
        val allocator = GoalTimeAllocator()
        val tracks = listOf(
            GoalWeeklyTrack("g1", "SWE Internships", "DSA", weeklyMinutes = 10 * 60, preferredSessionMinutes = 90),
            GoalWeeklyTrack("g1", "SWE Internships", "Development", weeklyMinutes = 6 * 60, preferredSessionMinutes = 90),
            GoalWeeklyTrack("g1", "SWE Internships", "CS Fundamentals", weeklyMinutes = 4 * 60, preferredSessionMinutes = 60),
            GoalWeeklyTrack("g1", "SWE Internships", "Interview Prep", weeklyMinutes = 2 * 60, preferredSessionMinutes = 60)
        )

        val weeklyPlan = allocator.generateWeeklySessions(
            weekStart = LocalDate.of(2026, 11, 30), // Monday
            tracks = tracks,
            maxGoalMinutesPerDay = 4 * 60
        )

        assertEquals(7, weeklyPlan.size)
        val totalAllocated = weeklyPlan.values.flatten().sumOf { it.estimatedMinutes }
        assertEquals(22 * 60, totalAllocated)
        // Verify no day exceeds max realistic cap
        weeklyPlan.values.forEach { dayItems ->
            assertTrue(dayItems.sumOf { it.estimatedMinutes } <= 4 * 60)
        }
    }
}
