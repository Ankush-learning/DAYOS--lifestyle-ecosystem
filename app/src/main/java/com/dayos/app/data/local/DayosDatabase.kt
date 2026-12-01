package com.dayos.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.dayos.app.data.local.dao.*
import com.dayos.app.data.local.entity.*

@Database(
    entities = [
        GoalEntity::class,
        GoalAllocationEntity::class,
        ProjectEntity::class,
        TaskEntity::class,
        SubtaskEntity::class,
        HabitEntity::class,
        HabitLogEntity::class,
        CalendarEventEntity::class,
        ScheduleBlockEntity::class,
        ScheduleChangeLogEntity::class,
        FocusSessionEntity::class,
        WorkoutEntity::class,
        ExerciseEntity::class,
        WorkoutSetEntity::class,
        TransactionEntity::class,
        BudgetEntity::class,
        NoteEntity::class,
        AlarmEntity::class,
        NotificationRecordEntity::class,
        SyncStateEntity::class,
        FileRuleEntity::class,
        ImportedFileEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class DayosDatabase : RoomDatabase() {
    abstract fun goalDao(): GoalDao
    abstract fun taskDao(): TaskDao
    abstract fun projectDao(): ProjectDao
    abstract fun scheduleDao(): ScheduleDao
    abstract fun calendarDao(): CalendarDao
    abstract fun habitDao(): HabitDao
    abstract fun focusDao(): FocusDao
    abstract fun financeDao(): FinanceDao
    abstract fun fitnessDao(): FitnessDao
    abstract fun knowledgeDao(): KnowledgeDao
    abstract fun alarmDao(): AlarmDao
    abstract fun notificationDao(): NotificationDao
    abstract fun fileOrganizerDao(): FileOrganizerDao

    companion object {
        @Volatile
        private var INSTANCE: DayosDatabase? = null

        fun getInstance(context: Context): DayosDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    DayosDatabase::class.java,
                    "dayos_core.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
