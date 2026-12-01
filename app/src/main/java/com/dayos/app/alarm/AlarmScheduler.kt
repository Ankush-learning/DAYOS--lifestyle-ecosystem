package com.dayos.app.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.dayos.app.MainActivity
import com.dayos.app.data.local.entity.AlarmEntity
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.abs

/**
 * Native Android AlarmManager scheduler using setAlarmClock for reliable wake-up delivery.
 */
class AlarmScheduler(private val context: Context) {

    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    fun scheduleAlarm(alarm: AlarmEntity) {
        if (!alarm.isEnabled) {
            cancelAlarm(alarm.id)
            return
        }
        val triggerMs = computeNextTriggerEpochMs(alarm)
        val reqCode = abs(alarm.id.hashCode())
        val triggerIntent = Intent(context, PuzzleAlarmReceiver::class.java).apply {
            action = PuzzleAlarmReceiver.ACTION_ALARM_RING
            putExtra(PuzzleAlarmReceiver.EXTRA_ALARM_ID, alarm.id)
            putExtra(PuzzleAlarmReceiver.EXTRA_ALARM_LABEL, alarm.label)
            putExtra(PuzzleAlarmReceiver.EXTRA_PUZZLE_TYPE, alarm.puzzleType)
            putExtra(PuzzleAlarmReceiver.EXTRA_DIFFICULTY, alarm.difficulty)
            putExtra(PuzzleAlarmReceiver.EXTRA_PUZZLE_COUNT, alarm.puzzleCount)
            putExtra(PuzzleAlarmReceiver.EXTRA_SNOOZE_MINUTES, alarm.snoozeMinutes)
            putExtra(PuzzleAlarmReceiver.EXTRA_LINKED_HABIT_ID, alarm.linkedWakeHabitId)
        }
        val operation = PendingIntent.getBroadcast(
            context,
            reqCode,
            triggerIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val showIntent = PendingIntent.getActivity(
            context,
            reqCode + 1,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        runCatching {
            alarmManager.setAlarmClock(AlarmManager.AlarmClockInfo(triggerMs, showIntent), operation)
        }.onFailure {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, operation)
        }
    }

    fun scheduleSnooze(
        alarmId: String,
        label: String,
        puzzleType: String,
        difficulty: String,
        puzzleCount: Int,
        snoozeMinutes: Int,
        linkedHabitId: String?
    ) {
        val triggerMs = System.currentTimeMillis() + snoozeMinutes.coerceAtLeast(1) * 60_000L
        val reqCode = abs((alarmId + "_snooze").hashCode())
        val intent = Intent(context, PuzzleAlarmReceiver::class.java).apply {
            action = PuzzleAlarmReceiver.ACTION_ALARM_RING
            putExtra(PuzzleAlarmReceiver.EXTRA_ALARM_ID, alarmId)
            putExtra(PuzzleAlarmReceiver.EXTRA_ALARM_LABEL, "$label (Snoozed)")
            putExtra(PuzzleAlarmReceiver.EXTRA_PUZZLE_TYPE, puzzleType)
            putExtra(PuzzleAlarmReceiver.EXTRA_DIFFICULTY, difficulty)
            putExtra(PuzzleAlarmReceiver.EXTRA_PUZZLE_COUNT, puzzleCount)
            putExtra(PuzzleAlarmReceiver.EXTRA_SNOOZE_MINUTES, snoozeMinutes)
            putExtra(PuzzleAlarmReceiver.EXTRA_LINKED_HABIT_ID, linkedHabitId)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val showIntent = PendingIntent.getActivity(
            context,
            reqCode + 1,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        runCatching {
            alarmManager.setAlarmClock(AlarmManager.AlarmClockInfo(triggerMs, showIntent), pi)
        }
    }

    fun cancelAlarm(alarmId: String) {
        val reqCode = abs(alarmId.hashCode())
        val intent = Intent(context, PuzzleAlarmReceiver::class.java).apply {
            action = PuzzleAlarmReceiver.ACTION_ALARM_RING
        }
        val pi = PendingIntent.getBroadcast(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            alarmManager.cancel(pi)
            pi.cancel()
        }
    }

    private fun computeNextTriggerEpochMs(alarm: AlarmEntity): Long {
        val zone = ZoneId.systemDefault()
        val now = ZonedDateTime.now(zone)
        val targetTime = LocalTime.of(alarm.hour.coerceIn(0, 23), alarm.minute.coerceIn(0, 59))
        val allowedDays = alarm.daysOfWeekCsv
            .split(",")
            .map { it.trim().uppercase() }
            .filter { it.isNotEmpty() }
            .toSet()

        for (offset in 0L..7L) {
            val candidateDate = LocalDate.now(zone).plusDays(offset)
            val dayCode = candidateDate.dayOfWeek.name.take(3)
            if (allowedDays.isEmpty() || dayCode in allowedDays) {
                val candidate = ZonedDateTime.of(candidateDate, targetTime, zone)
                if (candidate.isAfter(now.plusSeconds(5))) {
                    return candidate.toInstant().toEpochMilli()
                }
            }
        }
        return ZonedDateTime.of(LocalDate.now(zone).plusDays(1), targetTime, zone).toInstant().toEpochMilli()
    }
}
