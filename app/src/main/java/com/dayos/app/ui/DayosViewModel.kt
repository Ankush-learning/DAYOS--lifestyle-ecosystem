package com.dayos.app.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.dayos.app.DayosApplication
import com.dayos.app.data.local.DayosUserSettings
import com.dayos.app.data.local.ThemeMode
import com.dayos.app.data.local.entity.*
import com.dayos.app.domain.toDomain
import com.dayos.app.organizer.FileCategorizer
import com.dayos.app.organizer.FileImportResult
import com.dayos.app.organizer.IncomingFileItem
import com.dayos.app.sync.CalendarSyncResult
import com.dayos.scheduling.engine.GoalPaceInput
import com.dayos.scheduling.engine.IntelligenceReport
import com.dayos.scheduling.engine.WorkloadBalancer
import com.dayos.scheduling.model.FreeSlotRecommendation
import com.dayos.scheduling.model.ItemKind
import com.dayos.scheduling.model.PriorityLevel
import com.dayos.scheduling.model.SchedulableItem
import com.dayos.scheduling.model.SchedulePlan
import com.dayos.scheduling.model.SchedulingMode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

data class DayosSnackbarEvent(
    val message: String,
    val actionLabel: String? = null,
    val onAction: (() -> Unit)? = null
)

class DayosViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as DayosApplication
    private val db = app.database
    val coordinator = app.coordinator
    val oauthManager = app.oauthManager

    private val todayIso: String = LocalDate.now().toString()

    val settings: StateFlow<DayosUserSettings> = app.preferencesStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DayosUserSettings())

    private val _selectedScheduleDate = MutableStateFlow(LocalDate.now())
    val selectedScheduleDate: StateFlow<LocalDate> = _selectedScheduleDate.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val selectedDateBlocks: StateFlow<List<ScheduleBlockEntity>> = _selectedScheduleDate
        .flatMapLatest { date -> db.scheduleDao().observeBlocksForDate(date.toString()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun selectScheduleDate(date: LocalDate) {
        _selectedScheduleDate.value = date
    }

    val todayBlocks: StateFlow<List<ScheduleBlockEntity>> = db.scheduleDao()
        .observeBlocksForDate(todayIso)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val scheduleChangeLogs: StateFlow<List<ScheduleChangeLogEntity>> = db.scheduleDao()
        .observeChangeLogs(todayIso)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeTasks: StateFlow<List<TaskEntity>> = db.taskDao()
        .observeActiveTasks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val completedTasks: StateFlow<List<TaskEntity>> = db.taskDao()
        .observeCompletedTasks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeGoals: StateFlow<List<GoalEntity>> = db.goalDao()
        .observeActiveGoals()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val goalAllocations: StateFlow<List<GoalAllocationEntity>> = db.goalDao()
        .observeAllAllocations()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeHabits: StateFlow<List<HabitEntity>> = db.habitDao()
        .observeActiveHabits()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val todayHabitLogs: StateFlow<List<HabitLogEntity>> = db.habitDao()
        .observeLogsForDate(todayIso)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val dailyFocusMinutes: StateFlow<Int> = db.focusDao()
        .observeDailyFocusMinutes(todayIso)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val allFocusSessions: StateFlow<List<FocusSessionEntity>> = db.focusDao()
        .observeAllSessions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        recalculateGoalProgressFromRealData()
    }

    /**
     * Recomputes every goal's completedMinutesTotal strictly from real completed tasks,
     * logged focus sessions, and completed workouts — eliminating any stale/ghost minutes.
     */
    fun recalculateGoalProgressFromRealData() = viewModelScope.launch {
        val goals = db.goalDao().getActiveGoalsList()
        val doneTasks = db.taskDao().getCompletedTasksList()
        val sessions = db.focusDao().getAllSessionsList()
        val doneWorkouts = db.fitnessDao().getCompletedWorkoutsList()

        for (goal in goals) {
            val taskMins = doneTasks.filter { it.goalId == goal.id }.sumOf {
                if (it.actualMinutesSpent > 0) it.actualMinutesSpent else it.estimatedMinutes
            }
            val focusMins = sessions.filter { it.goalId == goal.id }.sumOf { it.actualMinutes }
            val workoutMins = doneWorkouts.filter { it.linkedGoalId == goal.id }.sumOf { maxOf(30, it.durationMinutes) }
            val exactTotal = taskMins + focusMins + workoutMins
            if (goal.completedMinutesTotal != exactTotal) {
                db.goalDao().setProgressMinutes(goal.id, exactTotal)
            }
        }
    }

    val syncState: StateFlow<SyncStateEntity?> = db.calendarDao()
        .observeSyncState()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val pendingProposal: StateFlow<SchedulePlan?> = coordinator.pendingProposal
    val freeTimeRecommendations: StateFlow<List<FreeSlotRecommendation>> = coordinator.freeTimeRecommendations

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _snackbarEvent = MutableStateFlow<DayosSnackbarEvent?>(null)
    val snackbarEvent: StateFlow<DayosSnackbarEvent?> = _snackbarEvent.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    fun clearBanner() {
        _statusBanner.value = null
    }

    fun clearSnackbarEvent() {
        _snackbarEvent.value = null
    }

    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch {
        app.preferencesStore.setThemeMode(mode)
    }

    fun setSchedulingMode(mode: SchedulingMode) = viewModelScope.launch {
        app.preferencesStore.setSchedulingMode(mode)
        _statusBanner.value = "Scheduling mode set to ${mode.name.lowercase().replaceFirstChar { it.uppercase() }}"
    }

    fun addTask(
        title: String,
        priority: String,
        estimatedMinutes: Int,
        dueDateIso: String?,
        category: String,
        goalId: String?,
        kind: String = if (dueDateIso != null) "DEADLINE_DRIVEN" else "FLEXIBLE_TASK"
    ) = viewModelScope.launch {
        if (title.isBlank()) return@launch
        db.taskDao().upsert(
            TaskEntity(
                title = title.trim(),
                priority = priority,
                estimatedMinutes = estimatedMinutes.coerceIn(15, 240),
                dueDateIso = dueDateIso,
                category = category.ifBlank { "Inbox" },
                goalId = goalId,
                kind = kind
            )
        )
        if (settings.value.schedulingMode == SchedulingMode.AUTOMATIC) {
            coordinator.replanDay(LocalDate.now(), forceApply = true)
        }
        _statusBanner.value = "Task added: ${title.trim()}"
    }

    fun toggleTaskCompletion(task: TaskEntity) = viewModelScope.launch {
        val markingDone = !task.isCompleted
        coordinator.toggleTaskCompletion(task)
        if (markingDone) {
            _snackbarEvent.value = DayosSnackbarEvent(
                message = "Completed '${task.title}'",
                actionLabel = "Revert",
                onAction = {
                    viewModelScope.launch {
                        coordinator.toggleTaskCompletion(task.copy(isCompleted = true))
                        _statusBanner.value = "Reverted '${task.title}' to active"
                    }
                }
            )
        } else {
            _statusBanner.value = "Reverted '${task.title}' to active"
        }
    }

    fun deleteTask(taskId: String) = viewModelScope.launch {
        db.taskDao().deleteById(taskId)
    }

    fun addGoal(
        name: String,
        category: String,
        priority: String,
        weeklyHours: Int,
        tracks: List<Pair<String, Int>>
    ) = viewModelScope.launch {
        if (name.isBlank()) return@launch
        val goal = GoalEntity(
            name = name.trim(),
            category = category.ifBlank { "Personal" },
            priority = priority,
            importanceWeight = when (priority) {
                "CRITICAL" -> 3.0
                "HIGH" -> 2.4
                "MEDIUM" -> 1.6
                else -> 1.0
            },
            weeklyCommitmentMinutes = weeklyHours.coerceAtLeast(1) * 60
        )
        db.goalDao().upsert(goal)
        tracks.forEach { (trackName, hours) ->
            if (trackName.isNotBlank() && hours > 0) {
                db.goalDao().upsertAllocation(
                    GoalAllocationEntity(
                        goalId = goal.id,
                        trackName = trackName.trim(),
                        weeklyMinutes = hours * 60,
                        preferredSessionMinutes = 60
                    )
                )
            }
        }
        _statusBanner.value = "Goal created: ${goal.name}"
    }

    fun deleteGoal(goalId: String) = viewModelScope.launch {
        db.goalDao().deleteById(goalId)
    }

    fun addHabit(name: String, category: String, frequencyPerWeek: Int, estimatedMinutes: Int, goalId: String?) =
        viewModelScope.launch {
            if (name.isBlank()) return@launch
            db.habitDao().upsertHabit(
                HabitEntity(
                    name = name.trim(),
                    category = category.ifBlank { "Personal" },
                    frequencyPerWeek = frequencyPerWeek.coerceIn(1, 7),
                    estimatedMinutes = estimatedMinutes.coerceIn(10, 120),
                    goalId = goalId
                )
            )
        }

    fun toggleHabitToday(habit: HabitEntity, currentlyCompleted: Boolean) = viewModelScope.launch {
        coordinator.toggleHabitForDate(habit, LocalDate.now(), currentlyCompleted)
    }

    fun generateOrOptimizeToday(forceApply: Boolean = false) = viewModelScope.launch {
        val targetDate = _selectedScheduleDate.value
        val plan = coordinator.replanDay(targetDate, forceApply = forceApply)
        _statusBanner.value = if (plan.requiresApproval && !forceApply) {
            "Proposed ${plan.changes.size} schedule updates — review to apply."
        } else {
            "Schedule updated (${plan.blocks.size} blocks, ${plan.totalScheduledMinutes / 60}h ${plan.totalScheduledMinutes % 60}m planned)"
        }
    }

    fun addUnexpectedCommitment(title: String, startMinute: Int, endMinute: Int) = viewModelScope.launch {
        if (title.isBlank() || endMinute <= startMinute) return@launch
        val plan = coordinator.addUnexpectedCommitment(
            title = title.trim(),
            date = _selectedScheduleDate.value,
            startMinute = startMinute,
            endMinute = endMinute
        )
        val movedCount = plan.changes.count { it.type.name == "MOVED" }
        _statusBanner.value = if (plan.requiresApproval) {
            "Conflict detected: $movedCount block(s) need moving — approve below."
        } else {
            "Added '${title.trim()}' and adapted $movedCount block(s)."
        }
    }

    fun approveProposal() = viewModelScope.launch {
        coordinator.approvePendingProposal()
        _statusBanner.value = "Schedule changes applied."
    }

    fun dismissProposal() {
        coordinator.dismissPendingProposal()
    }

    fun completeBlock(blockId: String) = viewModelScope.launch {
        val blk = db.scheduleDao().getBlockById(blockId)
        coordinator.completeScheduleBlock(blockId)
        if (blk != null) {
            _snackbarEvent.value = DayosSnackbarEvent(
                message = "Completed '${blk.title}'",
                actionLabel = "Revert",
                onAction = { revertBlock(blockId) }
            )
        }
    }

    fun revertBlock(blockId: String) = viewModelScope.launch {
        coordinator.revertScheduleBlock(blockId)
        _statusBanner.value = "Block reverted to planned"
    }

    fun toggleBlockLock(blockId: String) = viewModelScope.launch {
        coordinator.toggleBlockLock(blockId)
    }

    fun skipBlock(blockId: String) = viewModelScope.launch {
        coordinator.skipScheduleBlock(blockId)
    }

    fun addCustomScheduleBlock(
        date: LocalDate,
        title: String,
        startMinute: Int,
        endMinute: Int,
        category: String,
        isFixed: Boolean
    ) = viewModelScope.launch {
        if (title.isBlank() || endMinute <= startMinute) return@launch
        if (isFixed) {
            coordinator.addUnexpectedCommitment(
                title = title.trim(),
                date = date,
                startMinute = startMinute,
                endMinute = endMinute,
                category = category.ifBlank { "Commitment" }
            )
            _statusBanner.value = "Added fixed block '${title.trim()}' on $date"
        } else {
            db.scheduleDao().upsertBlock(
                ScheduleBlockEntity(
                    dateIso = date.toString(),
                    title = title.trim(),
                    kind = ItemKind.FLEXIBLE_TASK.name,
                    startMinute = startMinute,
                    endMinute = endMinute,
                    isDayosManaged = true,
                    isLocked = false,
                    status = com.dayos.scheduling.model.BlockStatus.PLANNED.name,
                    category = category.ifBlank { "Personal" }
                )
            )
            _statusBanner.value = "Added '${title.trim()}' to $date"
        }
    }

    fun updateScheduleBlock(
        block: ScheduleBlockEntity,
        newTitle: String,
        newDate: LocalDate,
        newStartMinute: Int,
        newEndMinute: Int,
        newCategory: String
    ) = viewModelScope.launch {
        if (newTitle.isBlank() || newEndMinute <= newStartMinute) return@launch
        db.scheduleDao().upsertBlock(
            block.copy(
                title = newTitle.trim(),
                dateIso = newDate.toString(),
                startMinute = newStartMinute,
                endMinute = newEndMinute,
                category = newCategory.ifBlank { block.category }
            )
        )
        _statusBanner.value = if (newDate.toString() != block.dateIso) {
            "Moved '${newTitle.trim()}' to $newDate"
        } else {
            "Updated '${newTitle.trim()}'"
        }
    }

    fun deleteScheduleBlock(block: ScheduleBlockEntity) = viewModelScope.launch {
        if (block.kind == ItemKind.FIXED_COMMITMENT.name && block.category in setOf("College", "College Lab", "Commute", "Break")) {
            _statusBanner.value = "Protected college timetable block cannot be deleted."
            return@launch
        }
        db.scheduleDao().deleteBlockById(block.id)
        db.notificationDao().cancelForBlock(block.id)
        _statusBanner.value = "Removed '${block.title}'"
    }

    /**
     * Carries over all unfinished non-college blocks from the previous day (e.g. 1 Dec)
     * into [targetDate] (e.g. 2 Dec) while keeping all college classes fixed & untouched.
     */
    fun carryOverUnfinishedFromPreviousDay(targetDate: LocalDate) = viewModelScope.launch {
        val prevDate = targetDate.minusDays(1)
        val prevBlocks = db.scheduleDao().getBlocksForDate(prevDate.toString())
        val carryOverCandidates = prevBlocks.filter { blk ->
            blk.kind != ItemKind.FIXED_COMMITMENT.name &&
                blk.status == com.dayos.scheduling.model.BlockStatus.PLANNED.name
        }
        if (carryOverCandidates.isEmpty()) {
            _statusBanner.value = "No unfinished extra blocks on ${prevDate.dayOfMonth} ${prevDate.month.name.take(3)}."
            return@launch
        }

        val targetBlocks = db.scheduleDao().getBlocksForDate(targetDate.toString())
        // Find free slot after the last block or inside evening window (never overlapping fixed college classes)
        val occupied = targetBlocks.map { com.dayos.scheduling.model.TimeWindow(it.startMinute, it.endMinute) }.toMutableList()
        val devWin = com.dayos.app.domain.B1TimetableProvider.getPersonalDevProfile(targetDate.dayOfWeek).preferredWindow
        val searchBounds = com.dayos.scheduling.model.TimeWindow(
            devWin?.startMinute ?: (16 * 60),
            23 * 60
        )

        var movedCount = 0
        for (blk in carryOverCandidates) {
            val dur = (blk.endMinute - blk.startMinute).coerceIn(20, 120)
            val freeSlots = com.dayos.scheduling.engine.IntervalAllocator.subtract(searchBounds, occupied)
            val chosen = freeSlots.firstOrNull { it.durationMinutes >= dur }
            val startMin = chosen?.startMinute ?: (20 * 60 + movedCount * 45).coerceAtMost(22 * 60)
            val endMin = (startMin + dur).coerceAtMost(23 * 60 + 30)

            db.scheduleDao().upsertBlock(
                blk.copy(
                    dateIso = targetDate.toString(),
                    startMinute = startMin,
                    endMinute = endMin
                )
            )
            occupied.add(com.dayos.scheduling.model.TimeWindow(startMin, endMin))
            movedCount++
        }
        _statusBanner.value = "Carried over $movedCount unfinished block(s) from ${prevDate.dayOfMonth} ${prevDate.month.name.take(3)} → ${targetDate.dayOfMonth} ${targetDate.month.name.take(3)}"
    }

    fun undoLastScheduleChange() = viewModelScope.launch {
        val ok = coordinator.undoLastScheduleChange(LocalDate.now())
        _statusBanner.value = if (ok) "Reverted last schedule change." else "Nothing to undo."
    }

    fun evaluateFreeTime(startMinute: Int, durationMinutes: Int) = viewModelScope.launch {
        val recs = coordinator.evaluateFreeWindow(startMinute, durationMinutes)
        if (recs.isEmpty()) {
            _statusBanner.value = "No pending tasks fit that ${durationMinutes}m window."
        }
    }

    fun recordFocusSession(label: String, plannedMinutes: Int, actualMinutes: Int, taskId: String?, goalId: String?) =
        viewModelScope.launch {
            coordinator.recordFocusSession(label, plannedMinutes, actualMinutes, taskId, goalId, true)
            _statusBanner.value = "Logged ${actualMinutes}m focus session."
        }

    fun syncCalendarNow() = viewModelScope.launch {
        _isSyncing.value = true
        val res: CalendarSyncResult = coordinator.syncGoogleCalendarNow()
        _isSyncing.value = false
        _statusBanner.value = res.error ?: "Synced Google Calendar (pulled ${res.pulledCount}, pushed ${res.pushedCount})"
    }

    fun saveGoogleClientId(clientId: String) {
        oauthManager.saveCustomClientId(clientId)
        _statusBanner.value = "Google OAuth Client ID saved securely."
    }

    // ==================== PHASE 4: FINANCE ====================
    val transactions: StateFlow<List<TransactionEntity>> = db.financeDao()
        .observeTransactions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val budgets: StateFlow<List<BudgetEntity>> = db.financeDao()
        .observeBudgets()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun addTransaction(type: String, amount: Double, category: String, note: String) = viewModelScope.launch {
        if (amount <= 0.0) return@launch
        db.financeDao().upsertTransaction(
            TransactionEntity(
                dateIso = LocalDate.now().toString(),
                type = type,
                amount = amount,
                category = category.ifBlank { "General" },
                note = note.trim()
            )
        )
        _statusBanner.value = "Recorded ${type.lowercase()}: $category"
    }

    fun deleteTransaction(id: String) = viewModelScope.launch {
        db.financeDao().deleteTransaction(id)
    }

    fun setBudget(category: String, monthlyLimit: Double) = viewModelScope.launch {
        if (category.isBlank() || monthlyLimit <= 0.0) return@launch
        db.financeDao().upsertBudget(BudgetEntity(category.trim(), monthlyLimit))
    }

    // ==================== PHASE 4: FITNESS ====================
    val workouts: StateFlow<List<WorkoutEntity>> = db.fitnessDao()
        .observeWorkouts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val exercises: StateFlow<List<ExerciseEntity>> = db.fitnessDao()
        .observeExercises()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun observeSetsForWorkout(workoutId: String): Flow<List<WorkoutSetEntity>> =
        db.fitnessDao().observeSetsForWorkout(workoutId)

    fun createWorkout(name: String, linkedHabitId: String?, linkedGoalId: String?) = viewModelScope.launch {
        if (name.isBlank()) return@launch
        db.fitnessDao().upsertWorkout(
            WorkoutEntity(
                dateIso = LocalDate.now().toString(),
                name = name.trim(),
                linkedHabitId = linkedHabitId,
                linkedGoalId = linkedGoalId
            )
        )
        _statusBanner.value = "Workout started: ${name.trim()}"
    }

    fun addWorkoutSet(workoutId: String, exerciseName: String, setNumber: Int, reps: Int, weightKg: Double) =
        viewModelScope.launch {
            if (exerciseName.isBlank() || reps <= 0) return@launch
            db.fitnessDao().upsertSet(
                WorkoutSetEntity(
                    workoutId = workoutId,
                    exerciseName = exerciseName.trim(),
                    setNumber = setNumber,
                    reps = reps,
                    weightKg = weightKg,
                    isPersonalRecord = weightKg >= 60.0 && reps >= 5
                )
            )
        }

    fun completeWorkout(workout: WorkoutEntity, durationMinutes: Int) = viewModelScope.launch {
        coordinator.completeWorkout(workout.copy(durationMinutes = durationMinutes.coerceAtLeast(15)))
        _statusBanner.value = "Workout completed — synced with habits & goals."
    }

    fun addCustomExercise(name: String, muscleGroup: String) = viewModelScope.launch {
        if (name.isBlank()) return@launch
        db.fitnessDao().upsertExercise(
            ExerciseEntity(name = name.trim(), muscleGroup = muscleGroup.ifBlank { "Full Body" }, isCustom = true)
        )
    }

    // ==================== PHASE 4: KNOWLEDGE ====================
    val notes: StateFlow<List<NoteEntity>> = db.knowledgeDao()
        .observeNotes()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun upsertNote(
        id: String? = null,
        title: String,
        contentMarkdown: String,
        folder: String,
        tagsCsv: String,
        linkedGoalId: String? = null,
        isDailyNote: Boolean = false
    ) = viewModelScope.launch {
        if (title.isBlank()) return@launch
        db.knowledgeDao().upsertNote(
            NoteEntity(
                id = id ?: java.util.UUID.randomUUID().toString(),
                title = title.trim(),
                contentMarkdown = contentMarkdown,
                folder = folder.ifBlank { "Inbox" },
                tagsCsv = tagsCsv,
                isDailyNote = isDailyNote,
                linkedGoalId = linkedGoalId,
                updatedAtEpochMs = System.currentTimeMillis()
            )
        )
    }

    fun createDailyNote() = viewModelScope.launch {
        val today = LocalDate.now().toString()
        val existing = notes.value.firstOrNull { it.isDailyNote && it.title == today }
        if (existing != null) return@launch
        db.knowledgeDao().upsertNote(
            NoteEntity(
                title = today,
                contentMarkdown = "# $today\n\n## Priorities\n- \n\n## Learning Notes\n- \n\n## Reflections\n- ",
                folder = "Journal",
                tagsCsv = "daily",
                isDailyNote = true
            )
        )
        _statusBanner.value = "Daily note created: $today"
    }

    fun deleteNote(id: String) = viewModelScope.launch {
        db.knowledgeDao().deleteNote(id)
    }

    // ==================== PHASE 4: PUZZLE ALARMS ====================
    val alarms: StateFlow<List<AlarmEntity>> = db.alarmDao()
        .observeAlarms()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun saveAlarm(
        label: String,
        hour: Int,
        minute: Int,
        puzzleType: String,
        difficulty: String,
        puzzleCount: Int,
        snoozeMinutes: Int,
        linkedWakeHabitId: String?
    ) = viewModelScope.launch {
        val alarm = AlarmEntity(
            label = label.ifBlank { "Wake Up" },
            hour = hour.coerceIn(0, 23),
            minute = minute.coerceIn(0, 59),
            isEnabled = true,
            puzzleType = puzzleType,
            difficulty = difficulty,
            puzzleCount = puzzleCount.coerceIn(1, 5),
            snoozeMinutes = snoozeMinutes.coerceIn(1, 15),
            linkedWakeHabitId = linkedWakeHabitId
        )
        db.alarmDao().upsertAlarm(alarm)
        app.alarmScheduler.scheduleAlarm(alarm)
        _statusBanner.value = "Alarm set for %02d:%02d (%s)".format(alarm.hour, alarm.minute, alarm.puzzleType)
    }

    fun toggleAlarm(alarm: AlarmEntity) = viewModelScope.launch {
        val updated = alarm.copy(isEnabled = !alarm.isEnabled)
        db.alarmDao().upsertAlarm(updated)
        if (updated.isEnabled) app.alarmScheduler.scheduleAlarm(updated)
        else app.alarmScheduler.cancelAlarm(updated.id)
    }

    fun deleteAlarm(alarm: AlarmEntity) = viewModelScope.launch {
        app.alarmScheduler.cancelAlarm(alarm.id)
        db.alarmDao().deleteAlarm(alarm.id)
    }

    fun setCustomAlarmMedia(uri: Uri?) = viewModelScope.launch {
        if (uri == null) {
            app.preferencesStore.setAlarmMedia(
                uri = null,
                label = "Shuzo Matsuoka — You Are The Sun (Default Video)",
                isVideo = true
            )
            _statusBanner.value = "Reset alarm to default Shuzo Matsuoka video."
            return@launch
        }
        val (name, _, mime) = app.obsidianVaultManager.inspectUri(uri)
        val isVideo = mime.startsWith("video/", ignoreCase = true) ||
            name.endsWith(".mp4", true) || name.endsWith(".mkv", true) || name.endsWith(".webm", true)
        app.preferencesStore.setAlarmMedia(uri.toString(), name, isVideo)
        _statusBanner.value = "Alarm media set to: $name"
    }

    // ==================== PHASE 4: SMART FILE ORGANIZER & OBSIDIAN ====================
    val fileRules: StateFlow<List<FileRuleEntity>> = db.fileOrganizerDao()
        .observeRules()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val importedFiles: StateFlow<List<ImportedFileEntity>> = db.fileOrganizerDao()
        .observeImportedFiles()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _incomingFiles = MutableStateFlow<List<IncomingFileItem>>(emptyList())
    val incomingFiles: StateFlow<List<IncomingFileItem>> = _incomingFiles.asStateFlow()

    fun setObsidianVaultUri(uri: String?) = viewModelScope.launch {
        app.preferencesStore.setObsidianVaultUri(uri)
        _statusBanner.value = if (uri != null) "Obsidian vault connected via SAF." else "Obsidian vault disconnected."
    }

    fun setSourceFolderUri(uri: String?) = viewModelScope.launch {
        app.preferencesStore.setSourceFolderUri(uri)
        if (uri != null) {
            _statusBanner.value = "Source folder linked — scanning for documents..."
            scanLinkedSourceFolder(Uri.parse(uri))
        }
    }

    fun scanLinkedSourceFolder(overrideUri: Uri? = null) = viewModelScope.launch {
        val uri = overrideUri ?: settings.value.sourceFolderTreeUri?.let { Uri.parse(it) }
        if (uri == null) {
            _statusBanner.value = "Link a source folder (e.g. Downloads) first."
            return@launch
        }
        val scanned = app.obsidianVaultManager.scanSourceFolder(uri)
        if (scanned.isEmpty()) {
            _statusBanner.value = "No new supported documents found in linked folder."
            return@launch
        }
        val rules = db.fileOrganizerDao().getEnabledRules()
        val existingQueuedUris = _incomingFiles.value.map { it.uri.toString() }.toSet()
        val newItems = scanned
            .filter { it.first.toString() !in existingQueuedUris }
            .map { (fileUri, name, size) ->
                val mime = app.contentResolver.getType(fileUri) ?: "application/octet-stream"
                val classification = FileCategorizer.classify(name, rules, confirmedSourceLabel = "Linked source folder")
                IncomingFileItem(fileUri, name, size, mime, classification)
            }
        _incomingFiles.value = newItems + _incomingFiles.value
        _statusBanner.value = "Found ${newItems.size} document(s) ready for review."
    }

    fun enqueueIncomingFileUris(uris: List<Uri>, confirmedSourceLabel: String? = null) = viewModelScope.launch {
        val rules = db.fileOrganizerDao().getEnabledRules()
        val newItems = uris.map { uri ->
            val (name, size, mime) = app.obsidianVaultManager.inspectUri(uri)
            val classification = FileCategorizer.classify(name, rules, confirmedSourceLabel)
            IncomingFileItem(uri, name, size, mime, classification)
        }
        _incomingFiles.value = _incomingFiles.value + newItems
    }

    fun importIncomingFile(
        item: IncomingFileItem,
        overrideRelativePath: String? = null,
        createMarkdownIndex: Boolean = item.classification.createMarkdownIndex
    ) = viewModelScope.launch {
        val vaultStr = settings.value.obsidianVaultTreeUri
        if (vaultStr.isNullOrBlank()) {
            _statusBanner.value = "Connect your Obsidian vault first."
            return@launch
        }
        val destPath = overrideRelativePath?.ifBlank { null } ?: item.classification.suggestedRelativePath
        val result = app.obsidianVaultManager.copyIntoVault(
            vaultTreeUri = Uri.parse(vaultStr),
            sourceUri = item.uri,
            displayName = item.displayName,
            mimeType = item.mimeType,
            sizeBytes = item.sizeBytes,
            relativeFolderPath = destPath,
            matchedRuleName = item.classification.matchedRuleName,
            sourceLabel = "Selected / Shared file",
            createMarkdownIndex = createMarkdownIndex
        )
        when (result) {
            is FileImportResult.Success -> {
                _incomingFiles.value = _incomingFiles.value.filterNot { it.uri == item.uri }
                _statusBanner.value = "Copied '${result.record.originalName}' -> $destPath"
            }
            is FileImportResult.Duplicate -> {
                _incomingFiles.value = _incomingFiles.value.filterNot { it.uri == item.uri }
                _statusBanner.value = "Skipped duplicate (already in ${result.existing.destinationRelativePath})"
            }
            is FileImportResult.Error -> {
                _statusBanner.value = result.message
            }
        }
    }

    fun dismissIncomingFile(uri: Uri) {
        _incomingFiles.value = _incomingFiles.value.filterNot { it.uri == uri }
    }

    fun undoImportedFile(record: ImportedFileEntity) = viewModelScope.launch {
        val ok = app.obsidianVaultManager.undoImport(record)
        _statusBanner.value = if (ok) "Undone copy of '${record.originalName}' (original untouched)." else "Could not undo import."
    }

    fun addFileRule(name: String, keywords: String, extensions: String, destinationPath: String, createIndex: Boolean) =
        viewModelScope.launch {
            if (name.isBlank() || keywords.isBlank() || destinationPath.isBlank()) return@launch
            db.fileOrganizerDao().upsertRule(
                FileRuleEntity(
                    name = name.trim(),
                    keywordPattern = keywords.trim(),
                    fileExtensionsCsv = extensions.ifBlank { "pdf,pptx,docx" },
                    destinationRelativePath = destinationPath.trim(),
                    createMarkdownIndex = createIndex
                )
            )
            _statusBanner.value = "Rule saved: $name -> $destinationPath"
        }

    fun deleteFileRule(id: String) = viewModelScope.launch {
        db.fileOrganizerDao().deleteRule(id)
    }

    // ==================== PHASE 5: INTELLIGENCE, ANALYTICS & BACKUP ====================
    private val workloadBalancer = WorkloadBalancer()

    val allHabitLogs: StateFlow<List<HabitLogEntity>> = db.habitDao()
        .observeAllLogs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val intelligenceReport: StateFlow<IntelligenceReport> = combine(
        todayBlocks,
        activeTasks,
        activeGoals,
        settings
    ) { blocks, tasks, goals, userSettings ->
        val domainBlocks = blocks.map { it.toDomain() }
        val schedulableTasks = tasks.map { t ->
            val due = t.dueDateIso?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            SchedulableItem(
                id = t.id,
                title = t.title,
                kind = runCatching { ItemKind.valueOf(t.kind) }.getOrDefault(ItemKind.FLEXIBLE_TASK),
                estimatedMinutes = t.estimatedMinutes,
                priority = runCatching { PriorityLevel.valueOf(t.priority) }.getOrDefault(PriorityLevel.MEDIUM),
                goalId = t.goalId,
                deadline = due?.let { LocalDateTime.of(it, LocalTime.of(21, 0)) },
                category = t.category
            )
        }
        val goalPaces = goals.map { g ->
            GoalPaceInput(
                goalId = g.id,
                goalName = g.name,
                weeklyTargetMinutes = g.weeklyCommitmentMinutes,
                loggedMinutesThisWeek = g.completedMinutesTotal
            )
        }
        workloadBalancer.analyze(
            today = LocalDate.now(),
            now = LocalDateTime.now(),
            todayBlocks = domainBlocks,
            pendingItems = schedulableTasks,
            goalPaces = goalPaces,
            preferences = userSettings.toSchedulingPreferences()
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        IntelligenceReport(emptyList(), emptyList(), 80)
    )

    fun exportBackup(uri: Uri) = viewModelScope.launch {
        val result = app.dataExportManager.exportBackupToUri(uri)
        _statusBanner.value = result.fold(
            onSuccess = { count -> "Exported $count records to JSON backup." },
            onFailure = { err -> "Backup failed: ${err.message}" }
        )
    }
}
