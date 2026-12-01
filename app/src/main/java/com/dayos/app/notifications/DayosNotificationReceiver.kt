package com.dayos.app.notifications

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.dayos.app.DayosApplication
import com.dayos.app.MainActivity
import com.dayos.scheduling.model.BlockStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class DayosNotificationReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as? DayosApplication ?: return
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        when (intent.action) {
            ACTION_TRIGGER_REMINDER -> {
                DayosNotificationChannels.ensureCreated(context)
                val title = intent.getStringExtra(EXTRA_TITLE) ?: "DAYOS Reminder"
                val body = intent.getStringExtra(EXTRA_BODY) ?: ""
                val blockId = intent.getStringExtra(EXTRA_BLOCK_ID)
                val reqCode = intent.getIntExtra(EXTRA_REQUEST_CODE, 1001)
                val channel = intent.getStringExtra(EXTRA_CHANNEL) ?: DayosNotificationChannels.CHANNEL_SCHEDULE

                val openPending = PendingIntent.getActivity(
                    context,
                    reqCode,
                    Intent(context, MainActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )

                val builder = NotificationCompat.Builder(context, channel)
                    .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                    .setContentTitle(title)
                    .setContentText(body)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setAutoCancel(true)
                    .setContentIntent(openPending)

                if (blockId != null) {
                    val completeIntent = Intent(context, DayosNotificationReceiver::class.java).apply {
                        action = ACTION_MARK_COMPLETE
                        putExtra(EXTRA_BLOCK_ID, blockId)
                        putExtra(EXTRA_REQUEST_CODE, reqCode)
                    }
                    val completePi = PendingIntent.getBroadcast(
                        context,
                        reqCode + 1,
                        completeIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    builder.addAction(0, "Mark Complete", completePi)
                }

                notificationManager.notify(reqCode, builder.build())
            }

            ACTION_MARK_COMPLETE -> {
                val blockId = intent.getStringExtra(EXTRA_BLOCK_ID) ?: return
                val reqCode = intent.getIntExtra(EXTRA_REQUEST_CODE, 0)
                if (reqCode != 0) notificationManager.cancel(reqCode)

                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        app.coordinator.completeScheduleBlock(blockId)
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
        }
    }

    companion object {
        const val ACTION_TRIGGER_REMINDER = "com.dayos.app.ACTION_TRIGGER_REMINDER"
        const val ACTION_MARK_COMPLETE = "com.dayos.app.ACTION_MARK_COMPLETE"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_BODY = "extra_body"
        const val EXTRA_BLOCK_ID = "extra_block_id"
        const val EXTRA_REQUEST_CODE = "extra_request_code"
        const val EXTRA_CHANNEL = "extra_channel"
    }
}
