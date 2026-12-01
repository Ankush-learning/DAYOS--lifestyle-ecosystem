package com.dayos.app.alarm

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.SurfaceHolder
import androidx.core.app.NotificationCompat
import com.dayos.app.DayosApplication
import com.dayos.app.R
import com.dayos.app.notifications.DayosNotificationChannels
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first

/**
 * Persistent foreground service for continuous high-volume alarm video/audio playback.
 * Uses AudioAttributes.USAGE_ALARM + STREAM_ALARM volume enforcement so playback continues
 * nonstop (even if the user presses Home or lowers volume) until the puzzle is solved.
 */
class AlarmPlaybackService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var volumeGuardJob: Job? = null
    private var previousAlarmVolume: Int? = null
    private var vibrator: Vibrator? = null
    private var serviceWakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_SOLVED -> {
                stopPlaybackAndSelf()
                return START_NOT_STICKY
            }
            else -> {
                val label = intent?.getStringExtra(PuzzleAlarmReceiver.EXTRA_ALARM_LABEL) ?: "Wake Up"
                DayosNotificationChannels.ensureCreated(this)
                val notif = buildForegroundNotification(label, intent)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    startForeground(
                        PuzzleAlarmReceiver.ALARM_NOTIFICATION_ID,
                        notif,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                    )
                } else {
                    startForeground(PuzzleAlarmReceiver.ALARM_NOTIFICATION_ID, notif)
                }

                if (!isPlaying) {
                    startContinuousAlarmPlayback()
                }
                return START_STICKY
            }
        }
    }

    private fun startContinuousAlarmPlayback() {
        isPlaying = true
        acquireServiceWakeLock()
        boostAlarmVolume()
        startVibration()

        // Keep alarm volume high until solved
        volumeGuardJob?.cancel()
        volumeGuardJob = scope.launch {
            while (isActive && isPlaying) {
                enforceMaxAlarmVolume()
                delay(1000L)
            }
        }

        scope.launch {
            val app = applicationContext as? DayosApplication
            val customUriStr = runCatching {
                app?.preferencesStore?.settingsFlow?.first()?.alarmMediaUri
            }.getOrNull()

            withContext(Dispatchers.IO) {
                releaseMediaPlayer()
                val player = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    isLooping = true
                }

                val prepared = runCatching {
                    if (!customUriStr.isNullOrBlank()) {
                        player.setDataSource(applicationContext, Uri.parse(customUriStr))
                    } else {
                        val afd = resources.openRawResourceFd(R.raw.alarm_default_video)
                        player.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                        afd.close()
                    }
                    player.prepare()
                    true
                }.getOrElse {
                    // Fallback to bundled default alarm video if custom URI became inaccessible
                    runCatching {
                        player.reset()
                        player.setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_ALARM)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                .build()
                        )
                        player.isLooping = true
                        val afd = resources.openRawResourceFd(R.raw.alarm_default_video)
                        player.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                        afd.close()
                        player.prepare()
                        true
                    }.getOrDefault(false)
                }

                if (prepared) {
                    synchronized(playerLock) {
                        mediaPlayer = player
                        pendingSurfaceHolder?.let { holder ->
                            if (holder.surface?.isValid == true) {
                                runCatching { player.setDisplay(holder) }
                            }
                        }
                        player.setVolume(1.0f, 1.0f)
                        player.start()
                    }
                } else {
                    player.release()
                }
            }
        }
    }

    private fun boostAlarmVolume() {
        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        if (previousAlarmVolume == null) {
            previousAlarmVolume = am.getStreamVolume(AudioManager.STREAM_ALARM)
        }
        enforceMaxAlarmVolume()
    }

    private fun enforceMaxAlarmVolume() {
        runCatching {
            val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val max = am.getStreamMaxVolume(AudioManager.STREAM_ALARM)
            val target = (max * 0.95f).toInt().coerceAtLeast(1).coerceAtMost(max)
            if (am.getStreamVolume(AudioManager.STREAM_ALARM) < target) {
                am.setStreamVolume(AudioManager.STREAM_ALARM, target, 0)
            }
        }
    }

    private fun restoreAlarmVolume() {
        previousAlarmVolume?.let { prev ->
            runCatching {
                val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
                am.setStreamVolume(AudioManager.STREAM_ALARM, prev, 0)
            }
        }
        previousAlarmVolume = null
    }

    private fun startVibration() {
        runCatching {
            vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            val pattern = longArrayOf(0, 600, 400, 600, 400)
            vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0))
        }
    }

    private fun stopVibration() {
        runCatching { vibrator?.cancel() }
        vibrator = null
    }

    private fun acquireServiceWakeLock() {
        runCatching {
            if (serviceWakeLock?.isHeld == true) return
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            serviceWakeLock = pm.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "dayos:alarm_playback_wakelock"
            ).apply {
                acquire(30 * 60 * 1000L) // max 30m safety cap
            }
        }
    }

    private fun releaseServiceWakeLock() {
        runCatching {
            if (serviceWakeLock?.isHeld == true) serviceWakeLock?.release()
        }
        serviceWakeLock = null
    }

    private fun stopPlaybackAndSelf() {
        isPlaying = false
        volumeGuardJob?.cancel()
        stopVibration()
        releaseMediaPlayer()
        restoreAlarmVolume()
        releaseServiceWakeLock()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun buildForegroundNotification(label: String, sourceIntent: Intent?): Notification {
        val fullScreenIntent = Intent(this, PuzzleAlarmActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            sourceIntent?.extras?.let { putExtras(it) }
        }
        val pi = PendingIntent.getActivity(
            this,
            PuzzleAlarmReceiver.ALARM_NOTIFICATION_ID,
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, DayosNotificationChannels.CHANNEL_ALARMS)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("DAYOS Alarm: $label")
            .setContentText("Solve the puzzle to stop the alarm.")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setOngoing(true)
            .setFullScreenIntent(pi, true)
            .setContentIntent(pi)
            .build()
    }

    override fun onDestroy() {
        scope.cancel()
        if (!isPlaying) {
            stopVibration()
            releaseMediaPlayer()
        }
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.dayos.app.alarm.ACTION_START"
        const val ACTION_STOP_SOLVED = "com.dayos.app.alarm.ACTION_STOP_SOLVED"

        private val playerLock = Any()
        @Volatile
        private var mediaPlayer: MediaPlayer? = null
        @Volatile
        private var pendingSurfaceHolder: SurfaceHolder? = null
        @Volatile
        var isPlaying: Boolean = false
            private set

        fun start(context: Context, extrasIntent: Intent) {
            val svcIntent = Intent(context, AlarmPlaybackService::class.java).apply {
                action = ACTION_START
                extrasIntent.extras?.let { putExtras(it) }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(svcIntent)
            } else {
                context.startService(svcIntent)
            }
        }

        fun stopSolved(context: Context) {
            val svcIntent = Intent(context, AlarmPlaybackService::class.java).apply {
                action = ACTION_STOP_SOLVED
            }
            context.startService(svcIntent)
        }

        fun attachVideoSurface(holder: SurfaceHolder?) {
            synchronized(playerLock) {
                pendingSurfaceHolder = holder
                val mp = mediaPlayer ?: return
                runCatching {
                    if (holder != null && holder.surface?.isValid == true) {
                        mp.setDisplay(holder)
                    } else {
                        mp.setDisplay(null)
                    }
                }
            }
        }

        private fun releaseMediaPlayer() {
            synchronized(playerLock) {
                runCatching {
                    mediaPlayer?.setDisplay(null)
                    if (mediaPlayer?.isPlaying == true) mediaPlayer?.stop()
                    mediaPlayer?.release()
                }
                mediaPlayer = null
            }
        }
    }
}
