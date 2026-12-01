package com.dayos.app

import android.app.Application
import com.dayos.app.alarm.AlarmScheduler
import com.dayos.app.data.local.DayosDatabase
import com.dayos.app.data.local.UserPreferencesStore
import com.dayos.app.domain.AnkushProfileSeeder
import com.dayos.app.domain.DataExportManager
import com.dayos.app.domain.DayosCoordinator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import com.dayos.app.notifications.DayosNotificationChannels
import com.dayos.app.notifications.NotificationEngine
import com.dayos.app.organizer.ObsidianVaultManager
import com.dayos.app.sync.CalendarSyncWorker
import com.dayos.app.sync.GoogleCalendarSyncEngine
import com.dayos.app.sync.GoogleOAuthManager
import com.dayos.scheduling.engine.DynamicSchedulingEngine
import com.dayos.scheduling.engine.GoalTimeAllocator

class DayosApplication : Application() {

    lateinit var database: DayosDatabase
        private set
    lateinit var preferencesStore: UserPreferencesStore
        private set
    lateinit var schedulingEngine: DynamicSchedulingEngine
        private set
    lateinit var goalTimeAllocator: GoalTimeAllocator
        private set
    lateinit var notificationEngine: NotificationEngine
        private set
    lateinit var oauthManager: GoogleOAuthManager
        private set
    lateinit var calendarSyncEngine: GoogleCalendarSyncEngine
        private set
    lateinit var coordinator: DayosCoordinator
        private set
    lateinit var obsidianVaultManager: ObsidianVaultManager
        private set
    lateinit var alarmScheduler: AlarmScheduler
        private set
    lateinit var dataExportManager: DataExportManager
        private set

    override fun onCreate() {
        super.onCreate()
        DayosNotificationChannels.ensureCreated(this)

        database = DayosDatabase.getInstance(this)
        preferencesStore = UserPreferencesStore(this)
        schedulingEngine = DynamicSchedulingEngine()
        goalTimeAllocator = GoalTimeAllocator()
        notificationEngine = NotificationEngine(this, database.notificationDao())
        oauthManager = GoogleOAuthManager(this)
        calendarSyncEngine = GoogleCalendarSyncEngine(oauthManager, database.calendarDao())
        obsidianVaultManager = ObsidianVaultManager(this, database.fileOrganizerDao())
        alarmScheduler = AlarmScheduler(this)
        dataExportManager = DataExportManager(this, database)
        coordinator = DayosCoordinator(
            db = database,
            prefs = preferencesStore,
            schedulingEngine = schedulingEngine,
            goalTimeAllocator = goalTimeAllocator,
            notificationEngine = notificationEngine,
            calendarSyncEngine = calendarSyncEngine
        )

        CalendarSyncWorker.schedulePeriodic(this)

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            AnkushProfileSeeder.seedIfNeeded(database, preferencesStore)
        }
    }
}
