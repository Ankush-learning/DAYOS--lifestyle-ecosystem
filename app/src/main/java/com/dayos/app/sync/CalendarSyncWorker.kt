package com.dayos.app.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.dayos.app.DayosApplication
import java.util.concurrent.TimeUnit

class CalendarSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? DayosApplication ?: return Result.failure()
        val syncResult = app.calendarSyncEngine.syncNow()
        return if (syncResult.error == null) Result.success() else Result.retry()
    }

    companion object {
        private const val WORK_NAME = "dayos_calendar_periodic_sync"

        fun schedulePeriodic(context: Context) {
            val request = PeriodicWorkRequestBuilder<CalendarSyncWorker>(30, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}
