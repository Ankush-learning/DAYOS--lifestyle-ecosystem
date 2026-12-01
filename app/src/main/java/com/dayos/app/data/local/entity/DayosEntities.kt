package com.dayos.app.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(tableName = "goals")
data class GoalEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val name: String,
    val description: String = "",
    val category: String = "Personal",
    val priority: String = "HIGH",          // CRITICAL, HIGH, MEDIUM, LOW
    val importanceWeight: Double = 2.0,     // 0.5..3.0
    val targetDateIso: String? = null,      // yyyy-MM-dd
    val weeklyCommitmentMinutes: Int = 300,
    val completedMinutesTotal: Int = 0,
    val completionCriteria: String = "",
    val isArchived: Boolean = false,
    val createdAtEpochMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "goal_allocations",
    foreignKeys = [
        ForeignKey(
            entity = GoalEntity::class,
            parentColumns = ["id"],
            childColumns = ["goalId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("goalId")]
)
data class GoalAllocationEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val goalId: String,
    val trackName: String,
    val weeklyMinutes: Int,
    val preferredSessionMinutes: Int = 60,
    val energyPreference: String = "HIGH_FOCUS"
)

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val name: String,
    val colorHex: String = "#5B8DEF",
    val goalId: String? = null,
    val isArchived: Boolean = false,
    val createdAtEpochMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "tasks",
    indices = [Index("goalId"), Index("projectId"), Index("dueDateIso"), Index("isCompleted")]
)
data class TaskEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val title: String,
    val notes: String = "",
    val kind: String = "FLEXIBLE_TASK",      // FLEXIBLE_TASK, DEADLINE_DRIVEN, OPTIONAL_TASK
    val priority: String = "MEDIUM",         // CRITICAL, HIGH, MEDIUM, LOW
    val estimatedMinutes: Int = 45,
    val actualMinutesSpent: Int = 0,
    val dueDateIso: String? = null,          // yyyy-MM-dd
    val dueTimeIso: String? = null,          // HH:mm
    val recurrenceRule: String? = null,      // DAILY, WEEKLY, WEEKDAYS, CUSTOM
    val category: String = "Inbox",
    val tagsCsv: String = "",
    val dependencyIdsCsv: String = "",
    val goalId: String? = null,
    val projectId: String? = null,
    val linkedNoteId: String? = null,
    val energyPreference: String = "ANY",
    val isCompleted: Boolean = false,
    val completedAtEpochMs: Long? = null,
    val createdAtEpochMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "subtasks",
    foreignKeys = [
        ForeignKey(
            entity = TaskEntity::class,
            parentColumns = ["id"],
            childColumns = ["taskId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("taskId")]
)
data class SubtaskEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val taskId: String,
    val title: String,
    val isCompleted: Boolean = false,
    val sortOrder: Int = 0
)

@Entity(tableName = "habits", indices = [Index("goalId")])
data class HabitEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val name: String,
    val description: String = "",
    val category: String = "Health",
    val frequencyPerWeek: Int = 7,
    val daysOfWeekCsv: String = "MON,TUE,WED,THU,FRI,SAT,SUN",
    val estimatedMinutes: Int = 30,
    val preferredStartMinute: Int? = null,
    val reminderMinute: Int? = null,
    val goalId: String? = null,
    val isArchived: Boolean = false,
    val createdAtEpochMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "habit_logs",
    foreignKeys = [
        ForeignKey(
            entity = HabitEntity::class,
            parentColumns = ["id"],
            childColumns = ["habitId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("habitId"), Index(value = ["habitId", "dateIso"], unique = true)]
)
data class HabitLogEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val habitId: String,
    val dateIso: String,                     // yyyy-MM-dd
    val completed: Boolean = true,
    val verifiedSource: String = "MANUAL",   // MANUAL, WORKOUT, ALARM, FOCUS
    val loggedAtEpochMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "calendar_events",
    indices = [Index("googleEventId"), Index("dateIso")]
)
data class CalendarEventEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val googleEventId: String? = null,
    val calendarId: String = "primary",
    val title: String,
    val description: String = "",
    val dateIso: String,                     // yyyy-MM-dd
    val startMinute: Int,
    val endMinute: Int,
    val timeZoneId: String = "Asia/Kolkata",
    val isAllDay: Boolean = false,
    val isDayosManaged: Boolean = false,
    val isFixedCommitment: Boolean = true,
    val etag: String? = null,
    val syncStatus: String = "SYNCED",       // SYNCED, PENDING_CREATE, PENDING_UPDATE, PENDING_DELETE
    val updatedAtEpochMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "schedule_blocks",
    indices = [Index("dateIso"), Index("sourceItemId"), Index("calendarEventId")]
)
data class ScheduleBlockEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val dateIso: String,                     // yyyy-MM-dd
    val title: String,
    val kind: String,                        // FIXED_COMMITMENT, FLEXIBLE_TASK, RECURRING_HABIT, DEADLINE_DRIVEN, OPTIONAL_TASK
    val startMinute: Int,
    val endMinute: Int,
    val sourceItemId: String? = null,
    val goalId: String? = null,
    val calendarEventId: String? = null,
    val isDayosManaged: Boolean = true,
    val isLocked: Boolean = false,
    val status: String = "PLANNED",          // PLANNED, IN_PROGRESS, COMPLETED, SKIPPED
    val category: String = "General",
    val priorityScore: Double = 0.0
)

@Entity(tableName = "schedule_change_logs", indices = [Index("dateIso")])
data class ScheduleChangeLogEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val dateIso: String,
    val summary: String,
    val previousSnapshotJson: String,
    val createdAtEpochMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "focus_sessions", indices = [Index("taskId"), Index("goalId"), Index("dateIso")])
data class FocusSessionEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val dateIso: String,
    val taskId: String? = null,
    val goalId: String? = null,
    val label: String,
    val plannedMinutes: Int,
    val actualMinutes: Int,
    val completed: Boolean = false,
    val startedAtEpochMs: Long = System.currentTimeMillis(),
    val endedAtEpochMs: Long? = null
)

@Entity(tableName = "workouts", indices = [Index("dateIso")])
data class WorkoutEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val dateIso: String,
    val name: String,
    val durationMinutes: Int = 0,
    val notes: String = "",
    val linkedHabitId: String? = null,
    val linkedGoalId: String? = null,
    val completed: Boolean = false,
    val createdAtEpochMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "exercises")
data class ExerciseEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val name: String,
    val muscleGroup: String,
    val isCustom: Boolean = false
)

@Entity(
    tableName = "workout_sets",
    foreignKeys = [
        ForeignKey(
            entity = WorkoutEntity::class,
            parentColumns = ["id"],
            childColumns = ["workoutId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("workoutId")]
)
data class WorkoutSetEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val workoutId: String,
    val exerciseName: String,
    val setNumber: Int,
    val reps: Int,
    val weightKg: Double,
    val isPersonalRecord: Boolean = false
)

@Entity(tableName = "transactions", indices = [Index("dateIso"), Index("category")])
data class TransactionEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val dateIso: String,
    val type: String,                        // EXPENSE, INCOME
    val amount: Double,
    val category: String,
    val note: String = "",
    val isRecurring: Boolean = false,
    val createdAtEpochMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "budgets")
data class BudgetEntity(
    @PrimaryKey val category: String,
    val monthlyLimit: Double
)

@Entity(tableName = "notes", indices = [Index("folder")])
data class NoteEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val title: String,
    val contentMarkdown: String,
    val folder: String = "Inbox",
    val tagsCsv: String = "",
    val isDailyNote: Boolean = false,
    val linkedTaskId: String? = null,
    val linkedGoalId: String? = null,
    val updatedAtEpochMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "alarms")
data class AlarmEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val label: String,
    val hour: Int,
    val minute: Int,
    val daysOfWeekCsv: String = "MON,TUE,WED,THU,FRI",
    val isEnabled: Boolean = true,
    val puzzleType: String = "ARITHMETIC",   // ARITHMETIC, MEMORY, PATTERN
    val difficulty: String = "MEDIUM",       // EASY, MEDIUM, HARD
    val puzzleCount: Int = 2,
    val snoozeMinutes: Int = 5,
    val vibrate: Boolean = true,
    val linkedWakeHabitId: String? = null
)

@Entity(tableName = "notification_records", indices = [Index("blockId")])
data class NotificationRecordEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val requestCode: Int,
    val blockId: String?,
    val category: String,                    // SCHEDULE_UPCOMING, SCHEDULE_START, SCHEDULE_END, RESCHEDULE, HABIT, FREE_TIME
    val title: String,
    val body: String,
    val triggerAtEpochMs: Long,
    val isCancelled: Boolean = false
)

@Entity(tableName = "sync_state")
data class SyncStateEntity(
    @PrimaryKey val calendarId: String = "primary",
    val accountEmail: String? = null,
    val syncToken: String? = null,
    val lastSyncedAtEpochMs: Long = 0L,
    val lastError: String? = null
)

@Entity(tableName = "file_rules")
data class FileRuleEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val name: String,
    val keywordPattern: String,
    val fileExtensionsCsv: String = "pdf,pptx,docx",
    val destinationRelativePath: String,
    val createMarkdownIndex: Boolean = true,
    val isEnabled: Boolean = true
)

@Entity(tableName = "imported_files", indices = [Index("sha256Hash")])
data class ImportedFileEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val originalName: String,
    val sourceUri: String,
    val destinationUri: String,
    val destinationRelativePath: String,
    val markdownIndexUri: String? = null,
    val sha256Hash: String,
    val sizeBytes: Long,
    val matchedRuleName: String?,
    val isUndone: Boolean = false,
    val importedAtEpochMs: Long = System.currentTimeMillis()
)
