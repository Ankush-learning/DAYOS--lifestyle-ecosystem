package com.dayos.app.notifications

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.dayos.app.MainActivity
import com.dayos.app.data.local.dao.NotificationDao
import com.dayos.app.data.local.entity.NotificationRecordEntity
import com.dayos.app.data.local.entity.ScheduleBlockEntity
import com.dayos.app.ui.theme.formatMinuteOfDay
import com.dayos.scheduling.model.BlockStatus
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.abs

/**
 * Unified Notification Engine backed by a persistent Room registry.
 * Cancels obsolete reminders whenever schedule blocks move or complete,
 * respects quiet hours, and prevents duplicate reminders.
 */
class NotificationEngine(
    private val context: Context,
    private val notificationDao: NotificationDao
) {
    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    private val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    suspend fun syncNotificationsForSchedule(
        blocks: List<ScheduleBlockEntity>,
        notificationsEnabled: Boolean,
        quietStartMinute: Int,
        quietEndMinute: Int
    ) {
        // Cancel all currently active scheduled notifications so no stale reminders remain
        val existing = notificationDao.getActiveNotifications()
        for (record in existing) {
            cancelPendingAlarm(record.requestCode)
            notificationDao.markCancelled(record.id)
        }

        if (!notificationsEnabled) return

        val nowMs = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()

        for (block in blocks) {
            if (block.status != BlockStatus.PLANNED.name && block.status != BlockStatus.IN_PROGRESS.name) {
                continue
            }
            val date = runCatching { LocalDate.parse(block.dateIso) }.getOrNull() ?: continue

            // 1. 15 minutes before start
            val upcomingMin = (block.startMinute - 15).coerceAtLeast(0)
            if (!isInQuietHours(upcomingMin, quietStartMinute, quietEndMinute)) {
                scheduleCue(
                    block = block,
                    date = date,
                    minuteOfDay = upcomingMin,
                    zone = zone,
                    nowMs = nowMs,
                    category = "SCHEDULE_UPCOMING",
                    title = "${block.title} starts in 15 min",
                    body = "${formatMinuteOfDay(block.startMinute)} – ${formatMinuteOfDay(block.endMinute)} • ${block.category}"
                )
            }

            // 2. Exact start time
            if (!isInQuietHours(block.startMinute, quietStartMinute, quietEndMinute)) {
                scheduleCue(
                    block = block,
                    date = date,
                    minuteOfDay = block.startMinute,
                    zone = zone,
                    nowMs = nowMs,
                    category = "SCHEDULE_START",
                    title = "Time to begin: ${block.title}",
                    body = "Scheduled until ${formatMinuteOfDay(block.endMinute)}"
                )
            }

            // 3. 15 minutes before end (only for blocks >= 40 min)
            if (block.endMinute - block.startMinute >= 40) {
                val wrapMin = block.endMinute - 15
                if (!isInQuietHours(wrapMin, quietStartMinute, quietEndMinute)) {
                    scheduleCue(
                        block = block,
                        date = date,
                        minuteOfDay = wrapMin,
                        zone = zone,
                        nowMs = nowMs,
                        category = "SCHEDULE_END",
                        title = "${block.title} ends in 15 min",
                        body = "Wrap up or mark complete in DAYOS."
                    )
                }
            }
        }
    }

    fun postRescheduleAlert(title: String, body: String) {
        DayosNotificationChannels.ensureCreated(context)
        val openIntent = PendingIntent.getActivity(
            context,
            9001,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, DayosNotificationChannels.CHANNEL_RESCHEDULE)
            .setSmallIcon(android.R.drawable.ic_menu_recent_history)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(openIntent)
            .build()
        notificationManager.notify(abs((title + body).hashCode()) % 100_000 + 2000, notification)
    }

    private suspend fun scheduleCue(
        block: ScheduleBlockEntity,
        date: LocalDate,
        minuteOfDay: Int,
        zone: ZoneId,
        nowMs: Long,
        category: String,
        title: String,
        body: String
    ) {
        val triggerMs = ZonedDateTime.of(
            date,
            LocalTime.of(minuteOfDay / 60, minuteOfDay % 60),
            zone
        ).toInstant().toEpochMilli()

        if (triggerMs <= nowMs + 5_000L) return

        val requestCode = abs("${block.id}_$category".hashCode())
        val intent = Intent(context, DayosNotificationReceiver::class.java).apply {
            action = DayosNotificationReceiver.ACTION_TRIGGER_REMINDER
            putExtra(DayosNotificationReceiver.EXTRA_TITLE, title)
            putExtra(DayosNotificationReceiver.EXTRA_BODY, body)
            putExtra(DayosNotificationReceiver.EXTRA_BLOCK_ID, block.id)
            putExtra(DayosNotificationReceiver.EXTRA_REQUEST_CODE, requestCode)
            putExtra(DayosNotificationReceiver.EXTRA_CHANNEL, DayosNotificationChannels.CHANNEL_SCHEDULE)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else true

        if (canExact) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi)
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi)
        }

        notificationDao.upsert(
            NotificationRecordEntity(
                requestCode = requestCode,
                blockId = block.id,
                category = category,
                title = title,
                body = body,
                triggerAtEpochMs = triggerMs,
                isCancelled = false
            )
        )
    }

    private fun cancelPendingAlarm(requestCode: Int) {
        val intent = Intent(context, DayosNotificationReceiver::class.java).apply {
            action = DayosNotificationReceiver.ACTION_TRIGGER_REMINDER
        }
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            alarmManager.cancel(pi)
            pi.cancel()
        }
    }

    private fun isInQuietHours(minute: Int, quietStart: Int, quietEnd: Int): Boolean {
        return if (quietStart > quietEnd) {
            minute >= quietStart || minute < quietEnd
        } else {
            minute in quietStart until quietEnd
        }
    }
}
