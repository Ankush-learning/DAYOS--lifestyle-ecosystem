package com.dayos.app.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.dayos.app.data.local.entity.*
import kotlinx.coroutines.flow.Flow

@Dao
interface GoalDao {
    @Query("SELECT * FROM goals WHERE isArchived = 0 ORDER BY importanceWeight DESC, createdAtEpochMs ASC")
    fun observeActiveGoals(): Flow<List<GoalEntity>>

    @Query("SELECT * FROM goals WHERE id = :id")
    suspend fun getById(id: String): GoalEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(goal: GoalEntity)

    @Query("UPDATE goals SET completedMinutesTotal = MAX(0, completedMinutesTotal + :deltaMinutes) WHERE id = :goalId")
    suspend fun addProgressMinutes(goalId: String, deltaMinutes: Int)

    @Query("UPDATE goals SET completedMinutesTotal = :minutes WHERE id = :goalId")
    suspend fun setProgressMinutes(goalId: String, minutes: Int)

    @Query("SELECT * FROM goals WHERE isArchived = 0")
    suspend fun getActiveGoalsList(): List<GoalEntity>

    @Query("SELECT * FROM goal_allocations WHERE goalId = :goalId")
    fun observeAllocations(goalId: String): Flow<List<GoalAllocationEntity>>

    @Query("SELECT * FROM goal_allocations")
    fun observeAllAllocations(): Flow<List<GoalAllocationEntity>>

    @Query("SELECT * FROM goal_allocations")
    suspend fun getAllAllocations(): List<GoalAllocationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAllocation(allocation: GoalAllocationEntity)

    @Delete
    suspend fun deleteAllocation(allocation: GoalAllocationEntity)

    @Query("DELETE FROM goals WHERE id = :goalId")
    suspend fun deleteById(goalId: String)
}

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks WHERE isCompleted = 0 ORDER BY dueDateIso IS NULL, dueDateIso ASC, createdAtEpochMs DESC")
    fun observeActiveTasks(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks WHERE isCompleted = 1 ORDER BY completedAtEpochMs DESC LIMIT 100")
    fun observeCompletedTasks(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks WHERE isCompleted = 0")
    suspend fun getActiveTasks(): List<TaskEntity>

    @Query("SELECT * FROM tasks WHERE isCompleted = 1")
    suspend fun getCompletedTasksList(): List<TaskEntity>

    @Query("SELECT * FROM tasks WHERE id = :id")
    suspend fun getById(id: String): TaskEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(task: TaskEntity)

    @Query("UPDATE tasks SET isCompleted = :completed, completedAtEpochMs = :completedAt WHERE id = :taskId")
    suspend fun setCompleted(taskId: String, completed: Boolean, completedAt: Long?)

    @Query("UPDATE tasks SET actualMinutesSpent = actualMinutesSpent + :minutes WHERE id = :taskId")
    suspend fun addActualMinutes(taskId: String, minutes: Int)

    @Query("DELETE FROM tasks WHERE id = :taskId")
    suspend fun deleteById(taskId: String)

    @Query("SELECT * FROM subtasks WHERE taskId = :taskId ORDER BY sortOrder ASC")
    fun observeSubtasks(taskId: String): Flow<List<SubtaskEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSubtask(subtask: SubtaskEntity)

    @Query("UPDATE subtasks SET isCompleted = :completed WHERE id = :id")
    suspend fun setSubtaskCompleted(id: String, completed: Boolean)
}

@Dao
interface ProjectDao {
    @Query("SELECT * FROM projects WHERE isArchived = 0 ORDER BY name ASC")
    fun observeProjects(): Flow<List<ProjectEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(project: ProjectEntity)
}

@Dao
interface ScheduleDao {
    @Query("SELECT * FROM schedule_blocks WHERE dateIso = :dateIso ORDER BY startMinute ASC")
    fun observeBlocksForDate(dateIso: String): Flow<List<ScheduleBlockEntity>>

    @Query("SELECT * FROM schedule_blocks WHERE dateIso = :dateIso ORDER BY startMinute ASC")
    suspend fun getBlocksForDate(dateIso: String): List<ScheduleBlockEntity>

    @Query("SELECT * FROM schedule_blocks WHERE id = :id")
    suspend fun getBlockById(id: String): ScheduleBlockEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBlocks(blocks: List<ScheduleBlockEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBlock(block: ScheduleBlockEntity)

    @Query("DELETE FROM schedule_blocks WHERE dateIso = :dateIso")
    suspend fun deleteBlocksForDate(dateIso: String)

    @Query("DELETE FROM schedule_blocks WHERE id = :id")
    suspend fun deleteBlockById(id: String)

    @Query("UPDATE schedule_blocks SET status = :status WHERE id = :id")
    suspend fun updateBlockStatus(id: String, status: String)

    @Query("UPDATE schedule_blocks SET isLocked = :locked WHERE id = :id")
    suspend fun updateBlockLocked(id: String, locked: Boolean)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChangeLog(log: ScheduleChangeLogEntity)

    @Query("SELECT * FROM schedule_change_logs WHERE dateIso = :dateIso ORDER BY createdAtEpochMs DESC LIMIT 20")
    fun observeChangeLogs(dateIso: String): Flow<List<ScheduleChangeLogEntity>>

    @Query("SELECT * FROM schedule_change_logs WHERE dateIso = :dateIso ORDER BY createdAtEpochMs DESC LIMIT 1")
    suspend fun getLatestChangeLog(dateIso: String): ScheduleChangeLogEntity?

    @Query("DELETE FROM schedule_change_logs WHERE id = :id")
    suspend fun deleteChangeLog(id: String)
}

@Dao
interface CalendarDao {
    @Query("SELECT * FROM calendar_events WHERE dateIso = :dateIso ORDER BY startMinute ASC")
    fun observeEventsForDate(dateIso: String): Flow<List<CalendarEventEntity>>

    @Query("SELECT * FROM calendar_events WHERE dateIso = :dateIso ORDER BY startMinute ASC")
    suspend fun getEventsForDate(dateIso: String): List<CalendarEventEntity>

    @Query("SELECT * FROM calendar_events WHERE syncStatus != 'SYNCED'")
    suspend fun getPendingSyncEvents(): List<CalendarEventEntity>

    @Query("SELECT * FROM calendar_events WHERE googleEventId = :googleEventId LIMIT 1")
    suspend fun getByGoogleEventId(googleEventId: String): CalendarEventEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(event: CalendarEventEntity)

    @Query("DELETE FROM calendar_events WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT * FROM sync_state WHERE calendarId = :calendarId")
    fun observeSyncState(calendarId: String = "primary"): Flow<SyncStateEntity?>

    @Query("SELECT * FROM sync_state WHERE calendarId = :calendarId")
    suspend fun getSyncState(calendarId: String = "primary"): SyncStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSyncState(state: SyncStateEntity)
}

@Dao
interface HabitDao {
    @Query("SELECT * FROM habits WHERE isArchived = 0 ORDER BY createdAtEpochMs ASC")
    fun observeActiveHabits(): Flow<List<HabitEntity>>

    @Query("SELECT * FROM habits WHERE isArchived = 0")
    suspend fun getActiveHabits(): List<HabitEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHabit(habit: HabitEntity)

    @Query("DELETE FROM habits WHERE id = :id")
    suspend fun deleteHabit(id: String)

    @Query("SELECT * FROM habit_logs WHERE dateIso = :dateIso")
    fun observeLogsForDate(dateIso: String): Flow<List<HabitLogEntity>>

    @Query("SELECT * FROM habit_logs WHERE habitId = :habitId ORDER BY dateIso DESC")
    fun observeLogsForHabit(habitId: String): Flow<List<HabitLogEntity>>

    @Query("SELECT * FROM habit_logs ORDER BY dateIso DESC")
    fun observeAllLogs(): Flow<List<HabitLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLog(log: HabitLogEntity)

    @Query("DELETE FROM habit_logs WHERE habitId = :habitId AND dateIso = :dateIso")
    suspend fun deleteLog(habitId: String, dateIso: String)
}

@Dao
interface FocusDao {
    @Query("SELECT * FROM focus_sessions WHERE dateIso = :dateIso ORDER BY startedAtEpochMs DESC")
    fun observeSessionsForDate(dateIso: String): Flow<List<FocusSessionEntity>>

    @Query("SELECT * FROM focus_sessions ORDER BY startedAtEpochMs DESC")
    fun observeAllSessions(): Flow<List<FocusSessionEntity>>

    @Query("SELECT * FROM focus_sessions")
    suspend fun getAllSessionsList(): List<FocusSessionEntity>

    @Query("SELECT COALESCE(SUM(actualMinutes), 0) FROM focus_sessions WHERE dateIso = :dateIso")
    fun observeDailyFocusMinutes(dateIso: String): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(session: FocusSessionEntity)
}

@Dao
interface FinanceDao {
    @Query("SELECT * FROM transactions ORDER BY dateIso DESC, createdAtEpochMs DESC")
    fun observeTransactions(): Flow<List<TransactionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTransaction(tx: TransactionEntity)

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteTransaction(id: String)

    @Query("SELECT * FROM budgets ORDER BY category ASC")
    fun observeBudgets(): Flow<List<BudgetEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBudget(budget: BudgetEntity)
}

@Dao
interface FitnessDao {
    @Query("SELECT * FROM workouts ORDER BY dateIso DESC, createdAtEpochMs DESC")
    fun observeWorkouts(): Flow<List<WorkoutEntity>>

    @Query("SELECT * FROM workouts WHERE completed = 1")
    suspend fun getCompletedWorkoutsList(): List<WorkoutEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWorkout(workout: WorkoutEntity)

    @Query("SELECT * FROM workout_sets WHERE workoutId = :workoutId ORDER BY setNumber ASC")
    fun observeSetsForWorkout(workoutId: String): Flow<List<WorkoutSetEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSet(set: WorkoutSetEntity)

    @Query("SELECT * FROM exercises ORDER BY muscleGroup ASC, name ASC")
    fun observeExercises(): Flow<List<ExerciseEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExercise(exercise: ExerciseEntity)
}

@Dao
interface KnowledgeDao {
    @Query("SELECT * FROM notes ORDER BY updatedAtEpochMs DESC")
    fun observeNotes(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE title LIKE '%' || :query || '%' OR contentMarkdown LIKE '%' || :query || '%' OR tagsCsv LIKE '%' || :query || '%' ORDER BY updatedAtEpochMs DESC")
    fun searchNotes(query: String): Flow<List<NoteEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNote(note: NoteEntity)

    @Query("DELETE FROM notes WHERE id = :id")
    suspend fun deleteNote(id: String)
}

@Dao
interface AlarmDao {
    @Query("SELECT * FROM alarms ORDER BY hour ASC, minute ASC")
    fun observeAlarms(): Flow<List<AlarmEntity>>

    @Query("SELECT * FROM alarms WHERE isEnabled = 1")
    suspend fun getEnabledAlarms(): List<AlarmEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAlarm(alarm: AlarmEntity)

    @Query("DELETE FROM alarms WHERE id = :id")
    suspend fun deleteAlarm(id: String)
}

@Dao
interface NotificationDao {
    @Query("SELECT * FROM notification_records WHERE isCancelled = 0")
    suspend fun getActiveNotifications(): List<NotificationRecordEntity>

    @Query("SELECT * FROM notification_records WHERE blockId = :blockId AND isCancelled = 0")
    suspend fun getActiveForBlock(blockId: String): List<NotificationRecordEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(record: NotificationRecordEntity)

    @Query("UPDATE notification_records SET isCancelled = 1 WHERE id = :id")
    suspend fun markCancelled(id: String)

    @Query("UPDATE notification_records SET isCancelled = 1 WHERE blockId = :blockId")
    suspend fun cancelForBlock(blockId: String)
}

@Dao
interface FileOrganizerDao {
    @Query("SELECT * FROM file_rules ORDER BY name ASC")
    fun observeRules(): Flow<List<FileRuleEntity>>

    @Query("SELECT * FROM file_rules WHERE isEnabled = 1")
    suspend fun getEnabledRules(): List<FileRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRule(rule: FileRuleEntity)

    @Query("DELETE FROM file_rules WHERE id = :id")
    suspend fun deleteRule(id: String)

    @Query("SELECT * FROM imported_files ORDER BY importedAtEpochMs DESC")
    fun observeImportedFiles(): Flow<List<ImportedFileEntity>>

    @Query("SELECT * FROM imported_files WHERE sha256Hash = :hash AND isUndone = 0 LIMIT 1")
    suspend fun findByHash(hash: String): ImportedFileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertImportedFile(file: ImportedFileEntity)

    @Query("UPDATE imported_files SET isUndone = 1 WHERE id = :id")
    suspend fun markUndone(id: String)
}
