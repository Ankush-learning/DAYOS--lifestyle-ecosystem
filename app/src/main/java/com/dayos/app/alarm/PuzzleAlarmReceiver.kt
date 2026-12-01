package com.dayos.app.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager

class PuzzleAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_ALARM_RING) return

        // Acquire immediate WakeLock so CPU does not re-enter Doze before foreground service starts
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val wakeLock = pm.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "dayos:alarm_receiver_wakelock"
        ).apply {
            acquire(15_000L)
        }

        try {
            // 1. Start persistent high-volume foreground playback + full-screen alarm notification
            AlarmPlaybackService.start(context, intent)

            // 2. Also attempt direct activity launch (when app is foreground or exempt)
            val fullScreenIntent = Intent(context, PuzzleAlarmActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtras(intent)
            }
            runCatching { context.startActivity(fullScreenIntent) }
        } finally {
            if (wakeLock.isHeld) {
                runCatching { wakeLock.release() }
            }
        }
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
