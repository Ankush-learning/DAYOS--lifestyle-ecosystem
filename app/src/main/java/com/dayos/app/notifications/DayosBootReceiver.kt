package com.dayos.app.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.dayos.app.DayosApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * Restores active DAYOS schedule notifications after device reboot or app update.
 */
class DayosBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED &&
            intent.action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) return

        val app = context.applicationContext as? DayosApplication ?: return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val todayIso = LocalDate.now().toString()
                val blocks = app.database.scheduleDao().getBlocksForDate(todayIso)
                val settings = app.preferencesStore.settingsFlow.first()
                app.notificationEngine.syncNotificationsForSchedule(
                    blocks = blocks,
                    notificationsEnabled = settings.notificationsEnabled,
                    quietStartMinute = settings.quietHoursStartMinute,
                    quietEndMinute = settings.quietHoursEndMinute
                )
                // Re-register enabled puzzle alarms after reboot
                val enabledAlarms = app.database.alarmDao().getEnabledAlarms()
                enabledAlarms.forEach { app.alarmScheduler.scheduleAlarm(it) }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
