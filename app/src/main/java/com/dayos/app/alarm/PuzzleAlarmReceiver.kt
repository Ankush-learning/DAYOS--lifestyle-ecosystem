package com.dayos.app.alarm

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.dayos.app.notifications.DayosNotificationChannels
import kotlin.math.abs

class PuzzleAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_ALARM_RING) return
        DayosNotificationChannels.ensureCreated(context)

        val alarmId = intent.getStringExtra(EXTRA_ALARM_ID) ?: "alarm"
        val label = intent.getStringExtra(EXTRA_ALARM_LABEL) ?: "Wake Up"

        val fullScreenIntent = Intent(context, PuzzleAlarmActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtras(intent)
        }

        val fullScreenPi = PendingIntent.getActivity(
            context,
            abs(alarmId.hashCode()),
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, DayosNotificationChannels.CHANNEL_ALARMS)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("DAYOS Alarm: $label")
            .setContentText("Solve puzzle to dismiss alarm and start your day.")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setOngoing(true)
            .setFullScreenIntent(fullScreenPi, true)
            .setContentIntent(fullScreenPi)
            .build()

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(ALARM_NOTIFICATION_ID, notification)

        runCatching { context.startActivity(fullScreenIntent) }
    }

    companion object {
        const val ACTION_ALARM_RING = "com.dayos.app.ACTION_ALARM_RING"
        const val EXTRA_ALARM_ID = "extra_alarm_id"
        const val EXTRA_ALARM_LABEL = "extra_alarm_label"
        const val EXTRA_PUZZLE_TYPE = "extra_puzzle_type"
        const val EXTRA_DIFFICULTY = "extra_difficulty"
        const val EXTRA_PUZZLE_COUNT = "extra_puzzle_count"
        const val EXTRA_SNOOZE_MINUTES = "extra_snooze_minutes"
        const val EXTRA_LINKED_HABIT_ID = "extra_linked_habit_id"
        const val ALARM_NOTIFICATION_ID = 77701
    }
}
