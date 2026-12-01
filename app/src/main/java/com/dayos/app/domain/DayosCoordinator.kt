package com.dayos.app.domain

import com.dayos.app.data.local.DayosDatabase
import com.dayos.app.data.local.UserPreferencesStore
import com.dayos.app.data.local.entity.*
import com.dayos.app.notifications.NotificationEngine
import com.dayos.app.sync.CalendarSyncResult
import com.dayos.app.sync.GoogleCalendarSyncEngine
import com.dayos.app.ui.theme.formatMinuteOfDay
import com.dayos.scheduling.engine.DynamicSchedulingEngine
import com.dayos.scheduling.engine.GoalTimeAllocator
import com.dayos.scheduling.model.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.UUID

@Serializable
private data class BlockSnapshotDto(
    val id: String,
    val dateIso: String,
    val title: String,
    val kind: String,
    val startMinute: Int,
    val endMinute: Int,
    val sourceItemId: String?,
    val goalId: String?,
    val calendarEventId: String?,
    val isDayosManaged: Boolean,
    val isLocked: Boolean,
    val status: String,
    val category: String,
    val priorityScore: Double
)

/**
 * Central cross-module coordinator for DAYOS.
 * Guarantees that any change in Tasks, Goals, Habits, Calendar, Focus, Workouts, or Constraints
 * propagates cleanly to the Scheduling Engine, Google Calendar sync queue, and Notification Engine.
 */
class DayosCoordinator(
    private val db: DayosDatabase,
    private val prefs: UserPreferencesStore,
    private val schedulingEngine: DynamicSchedulingEngine,
    private val goalTimeAllocator: GoalTimeAllocator,
    private val notificationEngine: NotificationEngine,
    private val calendarSyncEngine: GoogleCalendarSyncEngine
) {
    private val json = Json { ignoreUnknownKeys = true }

    private val _pendingProposal = MutableStateFlow<SchedulePlan?>(null)
    val pendingProposal: StateFlow<SchedulePlan?> = _pendingProposal.asStateFlow()

    private val _freeTimeRecommendations = MutableStateFlow<List<FreeSlotRecommendation>>(emptyList())
    val freeTimeRecommendations: StateFlow<List<FreeSlotRecommendation>> = _freeTimeRecommendations.asStateFlow()

    /**
     * Generates or refreshes today's schedule from active tasks, weekly goal allocations,
     * active habits, and synced Google Calendar events.
     */
    suspend fun replanDay(
        date: LocalDate = LocalDate.now(),
        forceApply: Boolean = false
    ): SchedulePlan {
        val dateIso = date.toString()
        val settings = prefs.settingsFlow.first()
        val existingBlocks = db.scheduleDao().getBlocksForDate(dateIso).map { it.toDomain() }
        val calendarEvents = db.calendarDao().getEventsForDate(dateIso)
        val pendingItems = buildSchedulableItemsForDate(date, calendarEvents)

        val plan = schedulingEngine.generateDailySchedule(
            date = date,
            now = LocalDateTime.now(),
            existingBlocks = existingBlocks,
            pendingItems = pendingItems,
            preferences = settings.toSchedulingPreferences(),
            forceManualRun = forceApply
        )

        if (plan.requiresApproval && !forceApply) {
            _pendingProposal.value = plan
        } else {
            commitSchedulePlan(plan, summary = "Schedule optimized (${plan.changes.size} updates)")
        }
        return plan
    }

    /**
     * Adds an unexpected fixed commitment (e.g., "Unexpected College Class 09:30 - 11:30"),
     * detects conflicts, and dynamically replans affected tasks.
     */
    suspend fun addUnexpectedCommitment(
        title: String,
        date: LocalDate,
        startMinute: Int,
        endMinute: Int,
        category: String = "Commitment"
    ): SchedulePlan {
        val dateIso = date.toString()
        val settings = prefs.settingsFlow.first()
        val existingBlocks = db.scheduleDao().getBlocksForDate(dateIso).map { it.toDomain() }
        val calendarEvents = db.calendarDao().getEventsForDate(dateIso)
        val pendingItems = buildSchedulableItemsForDate(date, calendarEvents)

        val commitmentId = "commit_${UUID.randomUUID().toString().take(8)}"
        val unexpected = SchedulableItem(
            id = commitmentId,
            title = title,
            kind = ItemKind.FIXED_COMMITMENT,
            estimatedMinutes = endMinute - startMinute,
            fixedWindow = TimeWindow(startMinute, endMinute),
            isLocked = true,
            category = category
        )

        // Queue fixed commitment to Google Calendar
        db.calendarDao().upsert(
            CalendarEventEntity(
                id = commitmentId,
                title = title,
                dateIso = dateIso,
                startMinute = startMinute,
                endMinute = endMinute,
                isDayosManaged = true,
                isFixedCommitment = true,
                syncStatus = "PENDING_CREATE"
            )
        )

        val plan = schedulingEngine.insertUnexpectedCommitmentAndReplan(
            date = date,
            now = LocalDateTime.now(),
            existingBlocks = existingBlocks,
            unexpectedCommitment = unexpected,
            allPendingItems = pendingItems,
            preferences = settings.toSchedulingPreferences()
        )

        if (plan.requiresApproval) {
            _pendingProposal.value = plan
        } else {
            commitSchedulePlan(plan, summary = "Replanned around '$title'")
            val moved = plan.changes.filter { it.type == ChangeType.MOVED }
            if (moved.isNotEmpty()) {
                val first = moved.first()
                notificationEngine.postRescheduleAlert(
                    title = "Schedule adapted for $title",
                    body = "${first.title} moved to ${formatMinuteOfDay(first.newWindow!!.startMinute)} (${moved.size} block(s) adjusted)."
                )
            }
        }
        return plan
    }

    suspend fun approvePendingProposal() {
        val proposal = _pendingProposal.value ?: return
        _pendingProposal.value = null
        commitSchedulePlan(proposal, summary = "Approved ${proposal.changes.size} schedule changes")
    }

    fun dismissPendingProposal() {
        _pendingProposal.value = null
    }

    /**
     * Evaluates pending tasks for an unexpected free window (e.g. "I have 2 free hours").
     */
    suspend fun evaluateFreeWindow(
        startMinute: Int,
        durationMinutes: Int,
        date: LocalDate = LocalDate.now()
    ): List<FreeSlotRecommendation> {
        val settings = prefs.settingsFlow.first()
        val endMinute = (startMinute + durationMinutes).coerceAtMost(1440)
        val pending = buildSchedulableItemsForDate(date, emptyList())
        val recs = schedulingEngine.suggestForFreeWindow(
            freeWindow = TimeWindow(startMinute, endMinute),
            now = LocalDateTime.now(),
            pendingItems = pending,
            preferences = settings.toSchedulingPreferences()
        )
        _freeTimeRecommendations.value = recs
        return recs
    }

    /**
     * Completes a schedule block, updates the linked task/goal/habit, and checks early completion.
     */
    suspend fun completeScheduleBlock(blockId: String) {
        val block = db.scheduleDao().getBlockById(blockId) ?: return
        db.scheduleDao().updateBlockStatus(blockId, BlockStatus.COMPLETED.name)
        db.notificationDao().cancelForBlock(blockId)

        val duration = block.endMinute - block.startMinute
        block.sourceItemId?.let { srcId ->
            val task = db.taskDao().getById(srcId)
            if (task != null && !task.isCompleted) {
                db.taskDao().setCompleted(task.id, true, System.currentTimeMillis())
                db.taskDao().addActualMinutes(task.id, duration)
            }
        }
        block.goalId?.let { goalId ->
            db.goalDao().addProgressMinutes(goalId, duration)
        }

        // Check early completion recommendations
        val nowTime = LocalTime.now()
        val nowMin = nowTime.hour * 60 + nowTime.minute
        if (block.dateIso == LocalDate.now().toString() && nowMin < block.endMinute - 20 && nowMin > block.startMinute) {
            val allBlocks = db.scheduleDao().getBlocksForDate(block.dateIso).map { it.toDomain() }
            val pending = buildSchedulableItemsForDate(LocalDate.now(), emptyList())
            val settings = prefs.settingsFlow.first()
            val (updated, recs) = schedulingEngine.handleEarlyCompletion(
                blockId = blockId,
                completedAt = nowTime,
                existingBlocks = allBlocks,
                pendingItems = pending,
                preferences = settings.toSchedulingPreferences(),
                now = LocalDateTime.now()
            )
            db.scheduleDao().upsertBlocks(updated.map { it.toEntity() })
            _freeTimeRecommendations.value = recs
        }

        resyncNotifications(LocalDate.parse(block.dateIso))
    }

    suspend fun toggleBlockLock(blockId: String) {
        val block = db.scheduleDao().getBlockById(blockId) ?: return
        db.scheduleDao().updateBlockLocked(blockId, !block.isLocked)
    }

    suspend fun skipScheduleBlock(blockId: String) {
        val block = db.scheduleDao().getBlockById(blockId) ?: return
        db.scheduleDao().updateBlockStatus(blockId, BlockStatus.SKIPPED.name)
        db.notificationDao().cancelForBlock(blockId)
    }

    /**
     * Undoes the most recent schedule change using its persisted snapshot.
     */
    suspend fun undoLastScheduleChange(date: LocalDate = LocalDate.now()): Boolean {
        val dateIso = date.toString()
        val latest = db.scheduleDao().getLatestChangeLog(dateIso) ?: return false
        val snapshot = runCatching {
            json.decodeFromString<List<BlockSnapshotDto>>(latest.previousSnapshotJson)
        }.getOrNull() ?: return false

        db.scheduleDao().deleteBlocksForDate(dateIso)
        db.scheduleDao().upsertBlocks(snapshot.map { it.toEntity() })
        db.scheduleDao().deleteChangeLog(latest.id)
        resyncNotifications(date)
        return true
    }

    suspend fun revertScheduleBlock(blockId: String) {
        val block = db.scheduleDao().getBlockById(blockId) ?: return
        if (block.status != BlockStatus.COMPLETED.name && block.status != BlockStatus.SKIPPED.name) return
        val wasCompleted = block.status == BlockStatus.COMPLETED.name
        db.scheduleDao().updateBlockStatus(blockId, BlockStatus.PLANNED.name)

        if (wasCompleted) {
            val duration = block.endMinute - block.startMinute
            block.sourceItemId?.let { srcId ->
                val task = db.taskDao().getById(srcId)
                if (task != null && task.isCompleted) {
                    db.taskDao().setCompleted(task.id, false, null)
                }
            }
            block.goalId?.let { goalId ->
                db.goalDao().addProgressMinutes(goalId, -duration)
            }
        }
        resyncNotifications(LocalDate.parse(block.dateIso))
    }

    /**
     * Completes or reverts a task directly from the Tasks/Today modules ->
     * updates Goal progress (adding or subtracting cleanly) & syncs matching Schedule block.
     */
    suspend fun toggleTaskCompletion(task: TaskEntity) {
        val newCompleted = !task.isCompleted
        db.taskDao().setCompleted(
            taskId = task.id,
            completed = newCompleted,
            completedAt = if (newCompleted) System.currentTimeMillis() else null
        )
        if (task.goalId != null) {
            val delta = if (newCompleted) task.estimatedMinutes else -task.estimatedMinutes
            db.goalDao().addProgressMinutes(task.goalId, delta)
        }
        // Sync matching schedule block for today
        val todayBlocks = db.scheduleDao().getBlocksForDate(LocalDate.now().toString())
        todayBlocks.firstOrNull { it.sourceItemId == task.id }?.let { blk ->
            db.scheduleDao().updateBlockStatus(
                blk.id,
                if (newCompleted) BlockStatus.COMPLETED.name else BlockStatus.PLANNED.name
            )
            if (newCompleted) db.notificationDao().cancelForBlock(blk.id)
        }
    }

    /**
     * Logs a completed Focus session -> updates linked Task actual time & Goal progress.
     */
    suspend fun recordFocusSession(
        label: String,
        plannedMinutes: Int,
        actualMinutes: Int,
        taskId: String?,
        goalId: String?,
        completed: Boolean
    ) {
        val now = System.currentTimeMillis()
        db.focusDao().upsert(
            FocusSessionEntity(
                dateIso = LocalDate.now().toString(),
                taskId = taskId,
                goalId = goalId,
                label = label,
                plannedMinutes = plannedMinutes,
                actualMinutes = actualMinutes,
                completed = completed,
                startedAtEpochMs = now - actualMinutes * 60_000L,
                endedAtEpochMs = now
            )
        )
        if (taskId != null) {
            db.taskDao().addActualMinutes(taskId, actualMinutes)
        }
        if (goalId != null) {
            db.goalDao().addProgressMinutes(goalId, actualMinutes)
        }
    }

    /**
     * Explicit habit completion toggle -> updates linked goal progress if completed.
     */
    suspend fun toggleHabitForDate(habit: HabitEntity, date: LocalDate, currentlyCompleted: Boolean) {
        val dateIso = date.toString()
        if (currentlyCompleted) {
            db.habitDao().deleteLog(habit.id, dateIso)
        } else {
            db.habitDao().upsertLog(
                HabitLogEntity(
                    habitId = habit.id,
                    dateIso = dateIso,
                    completed = true,
                    verifiedSource = "MANUAL"
                )
            )
            habit.goalId?.let { db.goalDao().addProgressMinutes(it, habit.estimatedMinutes) }
        }
    }

    /**
     * Completes a workout -> automatically verifies linked Fitness habit & Goal progress.
     */
    suspend fun completeWorkout(workout: WorkoutEntity) {
        db.fitnessDao().upsertWorkout(workout.copy(completed = true))
        workout.linkedHabitId?.let { habitId ->
            db.habitDao().upsertLog(
                HabitLogEntity(
                    habitId = habitId,
                    dateIso = workout.dateIso,
                    completed = true,
                    verifiedSource = "WORKOUT"
                )
            )
        }
        workout.linkedGoalId?.let { goalId ->
            db.goalDao().addProgressMinutes(goalId, maxOf(30, workout.durationMinutes))
        }
    }

    suspend fun syncGoogleCalendarNow(): CalendarSyncResult {
        val result = calendarSyncEngine.syncNow()
        if (result.error == null && result.pulledCount > 0) {
            replanDay(LocalDate.now(), forceApply = false)
        }
        return result
    }

    private suspend fun commitSchedulePlan(plan: SchedulePlan, summary: String) {
        val dateIso = plan.date.toString()
        val prevSnapshot = json.encodeToString(plan.previousBlocks.map { it.toEntity().toSnapshot() })
        db.scheduleDao().insertChangeLog(
            ScheduleChangeLogEntity(
                dateIso = dateIso,
                summary = summary,
                previousSnapshotJson = prevSnapshot
            )
        )
        db.scheduleDao().deleteBlocksForDate(dateIso)
        val entities = plan.blocks.map { it.toEntity() }
        db.scheduleDao().upsertBlocks(entities)
        resyncNotifications(plan.date)
    }

    private suspend fun resyncNotifications(date: LocalDate) {
        val settings = prefs.settingsFlow.first()
        val blocks = db.scheduleDao().getBlocksForDate(date.toString())
        notificationEngine.syncNotificationsForSchedule(
            blocks = blocks,
            notificationsEnabled = settings.notificationsEnabled,
            quietStartMinute = settings.quietHoursStartMinute,
            quietEndMinute = settings.quietHoursEndMinute
        )
    }

    private suspend fun buildSchedulableItemsForDate(
        date: LocalDate,
        calendarEvents: List<CalendarEventEntity>
    ): List<SchedulableItem> {
        val items = mutableListOf<SchedulableItem>()
        val goals = db.goalDao().observeActiveGoals().first().associateBy { it.id }

        // 1. Confirmed B1 College Timetable (protected classes, commute, lunch through 29 Dec 2026)
        items.addAll(B1TimetableProvider.toProtectedSchedulableItems(date))

        // 2. Fixed calendar events from Google Calendar / local calendar
        for (ev in calendarEvents) {
            if (ev.isFixedCommitment) {
                items.add(
                    SchedulableItem(
                        id = ev.id,
                        title = ev.title,
                        kind = ItemKind.FIXED_COMMITMENT,
                        estimatedMinutes = maxOf(15, ev.endMinute - ev.startMinute),
                        fixedWindow = TimeWindow(ev.startMinute, ev.endMinute.coerceAtMost(1440)),
                        isLocked = true,
                        category = "Calendar"
                    )
                )
            }
        }

        // 2. Active tasks due today, overdue, or unscheduled high-priority
        val activeTasks = db.taskDao().getActiveTasks()
        for (task in activeTasks) {
            val due = task.dueDateIso?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            val dueTime = task.dueTimeIso?.let { runCatching { LocalTime.parse(it) }.getOrNull() } ?: LocalTime.of(21, 0)
            val deadlineDt = due?.let { LocalDateTime.of(it, dueTime) }

            val goal = task.goalId?.let { goals[it] }
            items.add(
                SchedulableItem(
                    id = task.id,
                    title = task.title,
                    kind = runCatching { ItemKind.valueOf(task.kind) }.getOrDefault(ItemKind.FLEXIBLE_TASK),
                    estimatedMinutes = task.estimatedMinutes.coerceIn(15, 240),
                    priority = runCatching { PriorityLevel.valueOf(task.priority) }.getOrDefault(PriorityLevel.MEDIUM),
                    goalId = task.goalId,
                    goalImportance = goal?.importanceWeight ?: 1.0,
                    deadline = deadlineDt,
                    dependencyIds = task.dependencyIdsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet(),
                    energyPreference = runCatching { EnergyPreference.valueOf(task.energyPreference) }.getOrDefault(EnergyPreference.ANY),
                    category = task.category
                )
            )
        }

        // 3. Active habits scheduled for today's day of week
        val todayCode = date.dayOfWeek.name.take(3)
        val habits = db.habitDao().getActiveHabits()
        for (habit in habits) {
            if (habit.daysOfWeekCsv.contains(todayCode, ignoreCase = true)) {
                val prefWin = habit.preferredStartMinute?.let { s ->
                    TimeWindow(s, (s + habit.estimatedMinutes).coerceAtMost(1440))
                }
                items.add(
                    SchedulableItem(
                        id = "habit_${habit.id}",
                        title = habit.name,
                        kind = ItemKind.RECURRING_HABIT,
                        estimatedMinutes = habit.estimatedMinutes.coerceIn(15, 120),
                        priority = PriorityLevel.HIGH,
                        goalId = habit.goalId,
                        preferredWindow = prefWin,
                        energyPreference = if (habit.category.equals("Fitness", true)) EnergyPreference.PHYSICAL else EnergyPreference.ANY,
                        category = habit.category
                    )
                )
            }
        }

        // 4. Weekly goal allocation sessions for today
        val allocations = db.goalDao().getAllAllocations()
        val tracks = allocations.mapNotNull { alloc ->
            val goal = goals[alloc.goalId] ?: return@mapNotNull null
            GoalWeeklyTrack(
                goalId = goal.id,
                goalName = goal.name,
                trackName = alloc.trackName,
                weeklyMinutes = alloc.weeklyMinutes,
                preferredSessionMinutes = alloc.preferredSessionMinutes,
                priority = runCatching { PriorityLevel.valueOf(goal.priority) }.getOrDefault(PriorityLevel.HIGH),
                goalImportance = goal.importanceWeight,
                energyPreference = runCatching { EnergyPreference.valueOf(alloc.energyPreference) }.getOrDefault(EnergyPreference.HIGH_FOCUS)
            )
        }
        items.addAll(goalTimeAllocator.generateSessionsForDate(date, tracks))

        return items
    }
}

fun ScheduleBlockEntity.toDomain(): ScheduleBlock = ScheduleBlock(
    id = id,
    date = LocalDate.parse(dateIso),
    title = title,
    kind = runCatching { ItemKind.valueOf(kind) }.getOrDefault(ItemKind.FLEXIBLE_TASK),
    window = TimeWindow(startMinute, endMinute),
    sourceItemId = sourceItemId,
    goalId = goalId,
    externalCalendarEventId = calendarEventId,
    isDayosManaged = isDayosManaged,
    isLocked = isLocked,
    status = runCatching { BlockStatus.valueOf(status) }.getOrDefault(BlockStatus.PLANNED),
    category = category,
    priorityScore = priorityScore
)

fun ScheduleBlock.toEntity(): ScheduleBlockEntity = ScheduleBlockEntity(
    id = id,
    dateIso = date.toString(),
    title = title,
    kind = kind.name,
    startMinute = window.startMinute,
    endMinute = window.endMinute,
    sourceItemId = sourceItemId,
    goalId = goalId,
    calendarEventId = externalCalendarEventId,
    isDayosManaged = isDayosManaged,
    isLocked = isLocked,
    status = status.name,
    category = category,
    priorityScore = priorityScore
)

private fun ScheduleBlockEntity.toSnapshot() = BlockSnapshotDto(
    id = id,
    dateIso = dateIso,
    title = title,
    kind = kind,
    startMinute = startMinute,
    endMinute = endMinute,
    sourceItemId = sourceItemId,
    goalId = goalId,
    calendarEventId = calendarEventId,
    isDayosManaged = isDayosManaged,
    isLocked = isLocked,
    status = status,
    category = category,
    priorityScore = priorityScore
)

private fun BlockSnapshotDto.toEntity() = ScheduleBlockEntity(
    id = id,
    dateIso = dateIso,
    title = title,
    kind = kind,
    startMinute = startMinute,
    endMinute = endMinute,
    sourceItemId = sourceItemId,
    goalId = goalId,
    calendarEventId = calendarEventId,
    isDayosManaged = isDayosManaged,
    isLocked = isLocked,
    status = status,
    category = category,
    priorityScore = priorityScore
)
