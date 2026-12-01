package com.dayos.app.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context

object DayosNotificationChannels {
    const val CHANNEL_SCHEDULE = "dayos_schedule"
    const val CHANNEL_RESCHEDULE = "dayos_reschedule"
    const val CHANNEL_HABITS = "dayos_habits"
    const val CHANNEL_FOCUS = "dayos_focus"
    const val CHANNEL_ALARMS = "dayos_alarms"

    fun ensureCreated(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channels = listOf(
            NotificationChannel(
                CHANNEL_SCHEDULE,
                "Daily Schedule",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Upcoming, start, and wrap-up cues for your scheduled blocks."
            },
            NotificationChannel(
                CHANNEL_RESCHEDULE,
                "Dynamic Rescheduling",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Alerts when DAYOS adjusts your schedule due to conflicts or free time."
            },
            NotificationChannel(
                CHANNEL_HABITS,
                "Habits",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Gentle reminders for recurring habits."
            },
            NotificationChannel(
                CHANNEL_FOCUS,
                "Focus Sessions",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Active focus and Pomodoro session updates."
            },
            NotificationChannel(
                CHANNEL_ALARMS,
                "Puzzle Alarms",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Wake-up alarms with puzzle dismissal."
                enableVibration(true)
                setBypassDnd(true)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            }
        )
        channels.forEach { manager.createNotificationChannel(it) }
    }
}
