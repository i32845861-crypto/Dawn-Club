package com.example.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

data class ActiveAlarmEvent(
    val alarmId: String,
    val label: String,
    val soundType: String,
    val soundName: String,
    val soundUri: String,
    val vibrate: Boolean,
    val linkedRoomId: String,
    val targetWakeMillis: Long,
    val triggeredAtMillis: Long = System.currentTimeMillis()
)

class AlarmPlaybackService : Service() {

    private var mediaPlayer: MediaPlayer? = null
    private var vibrator: Vibrator? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_ALARM -> {
                stopPlaybackAndSelf()
                return START_NOT_STICKY
            }
            ACTION_START_ALARM, null -> {
                val event = ActiveAlarmEvent(
                    alarmId = intent?.getStringExtra(AlarmScheduler.EXTRA_ALARM_ID) ?: "alarm_now",
                    label = intent?.getStringExtra(AlarmScheduler.EXTRA_LABEL)?.ifBlank { "Morning Challenge" }
                        ?: "Morning Challenge",
                    soundType = intent?.getStringExtra(AlarmScheduler.EXTRA_SOUND_TYPE) ?: SoundType.BUILTIN.wireValue,
                    soundName = intent?.getStringExtra(AlarmScheduler.EXTRA_SOUND_NAME) ?: "Solar Rise",
                    soundUri = intent?.getStringExtra(AlarmScheduler.EXTRA_SOUND_URI).orEmpty(),
                    vibrate = intent?.getBooleanExtra(AlarmScheduler.EXTRA_VIBRATE, true) ?: true,
                    linkedRoomId = intent?.getStringExtra(AlarmScheduler.EXTRA_LINKED_ROOM_ID).orEmpty(),
                    targetWakeMillis = intent?.getLongExtra(
                        AlarmScheduler.EXTRA_TARGET_WAKE_MILLIS,
                        System.currentTimeMillis()
                    ) ?: System.currentTimeMillis()
                )
                _activeAlarm.value = event
                ensureNotificationChannel()
                val notification = buildAlarmNotification(event)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    startForeground(
                        NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                    )
                } else {
                    startForeground(NOTIFICATION_ID, notification)
                }
                startAlarmAudio(event)
                if (event.vibrate) startVibration()
            }
        }
        return START_NOT_STICKY
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.alarm_channel_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = getString(R.string.alarm_channel_description)
                setSound(null, null) // Sound played directly via MediaPlayer with USAGE_ALARM for MP3 looping
                enableVibration(true)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildAlarmNotification(event: ActiveAlarmEvent): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(AlarmScheduler.EXTRA_ALARM_ID, event.alarmId)
        }
        val openPi = PendingIntent.getActivity(
            this,
            1001,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val dismissIntent = Intent(this, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_DISMISS_ALARM
            putExtra(AlarmScheduler.EXTRA_ALARM_ID, event.alarmId)
        }
        val dismissPi = PendingIntent.getBroadcast(
            this,
            1002,
            dismissIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snoozeIntent = Intent(this, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_SNOOZE_ALARM
            putExtra(AlarmScheduler.EXTRA_ALARM_ID, event.alarmId)
            putExtra(AlarmScheduler.EXTRA_LABEL, event.label)
            putExtra(AlarmScheduler.EXTRA_SOUND_TYPE, event.soundType)
            putExtra(AlarmScheduler.EXTRA_SOUND_NAME, event.soundName)
            putExtra(AlarmScheduler.EXTRA_SOUND_URI, event.soundUri)
            putExtra(AlarmScheduler.EXTRA_VIBRATE, event.vibrate)
            putExtra(AlarmScheduler.EXTRA_LINKED_ROOM_ID, event.linkedRoomId)
        }
        val snoozePi = PendingIntent.getBroadcast(
            this,
            1003,
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("DawnClub • ${event.label}")
            .setContentText("Playing ${event.soundName} — Tap to check in on time!")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(openPi)
            .setFullScreenIntent(openPi, true)
            .addAction(0, getString(R.string.wake_up_checkin), dismissPi)
            .addAction(0, getString(R.string.snooze_alarm), snoozePi)
            .build()
    }

    private fun startAlarmAudio(event: ActiveAlarmEvent) {
        stopAudioOnly()
        try {
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                isLooping = true
                val resolved = configureDataSource(this, event)
                if (!resolved) {
                    val fallbackUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                        ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                    if (fallbackUri != null) {
                        setDataSource(applicationContext, fallbackUri)
                    } else {
                        return
                    }
                }
                prepare()
                start()
            }
            mediaPlayer = player
        } catch (e: Exception) {
            Log.e(TAG, "Error playing alarm tone ${event.soundName}", e)
        }
    }

    private fun configureDataSource(player: MediaPlayer, event: ActiveAlarmEvent): Boolean {
        return try {
            when (SoundType.fromWire(event.soundType)) {
                SoundType.CUSTOM_MP3, SoundType.BUILTIN -> {
                    val file = File(event.soundUri)
                    if (event.soundUri.isNotBlank() && file.exists()) {
                        player.setDataSource(file.absolutePath)
                        true
                    } else {
                        false
                    }
                }
                SoundType.SYSTEM -> {
                    if (event.soundUri.isNotBlank()) {
                        player.setDataSource(applicationContext, Uri.parse(event.soundUri))
                        true
                    } else {
                        false
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Falling back from ${event.soundUri}: ${e.message}")
            false
        }
    }

    private fun startVibration() {
        try {
            vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vm.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            val pattern = longArrayOf(0, 600, 400, 600, 800)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(pattern, 0)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Vibration unavailable: ${e.message}")
        }
    }

    private fun stopAudioOnly() {
        try {
            mediaPlayer?.stop()
        } catch (_: Exception) {
        }
        try {
            mediaPlayer?.release()
        } catch (_: Exception) {
        }
        mediaPlayer = null
    }

    private fun stopPlaybackAndSelf() {
        stopAudioOnly()
        try {
            vibrator?.cancel()
        } catch (_: Exception) {
        }
        _activeAlarm.value = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        stopAudioOnly()
        try {
            vibrator?.cancel()
        } catch (_: Exception) {
        }
        _activeAlarm.value = null
        super.onDestroy()
    }

    companion object {
        private const val TAG = "AlarmPlaybackService"
        const val CHANNEL_ID = "dawnclub_alarm_channel"
        const val NOTIFICATION_ID = 4201
        const val ACTION_START_ALARM = "com.example.alarm.START_ALARM"
        const val ACTION_STOP_ALARM = "com.example.alarm.STOP_ALARM"

        private val _activeAlarm = MutableStateFlow<ActiveAlarmEvent?>(null)
        val activeAlarm: StateFlow<ActiveAlarmEvent?> = _activeAlarm.asStateFlow()

        fun stopAlarm(context: Context) {
            _activeAlarm.value = null
            val intent = Intent(context.applicationContext, AlarmPlaybackService::class.java).apply {
                action = ACTION_STOP_ALARM
            }
            try {
                context.applicationContext.startService(intent)
            } catch (_: Exception) {
                context.applicationContext.stopService(intent)
            }
        }
    }
}
