package com.dayos.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.dayos.app.DayosApplication
import com.dayos.app.data.local.DayosUserSettings
import com.dayos.app.data.local.ThemeMode
import com.dayos.app.data.local.entity.*
import com.dayos.app.sync.CalendarSyncResult
import com.dayos.scheduling.model.FreeSlotRecommendation
import com.dayos.scheduling.model.SchedulePlan
import com.dayos.scheduling.model.SchedulingMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

class DayosViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as DayosApplication
    private val db = app.database
    val coordinator = app.coordinator
    val oauthManager = app.oauthManager

    private val todayIso: String = LocalDate.now().toString()

    val settings: StateFlow<DayosUserSettings> = app.preferencesStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DayosUserSettings())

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

    val syncState: StateFlow<SyncStateEntity?> = db.calendarDao()
        .observeSyncState()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val pendingProposal: StateFlow<SchedulePlan?> = coordinator.pendingProposal
    val freeTimeRecommendations: StateFlow<List<FreeSlotRecommendation>> = coordinator.freeTimeRecommendations

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    fun clearBanner() {
        _statusBanner.value = null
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
        coordinator.toggleTaskCompletion(task)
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
        val plan = coordinator.replanDay(LocalDate.now(), forceApply = forceApply)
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
            date = LocalDate.now(),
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
        coordinator.completeScheduleBlock(blockId)
    }

    fun toggleBlockLock(blockId: String) = viewModelScope.launch {
        coordinator.toggleBlockLock(blockId)
    }

    fun skipBlock(blockId: String) = viewModelScope.launch {
        coordinator.skipScheduleBlock(blockId)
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
}
