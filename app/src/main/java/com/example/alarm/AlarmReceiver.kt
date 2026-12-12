package com.example.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        when (intent?.action) {
            ACTION_ALARM_TRIGGERED -> {
                val serviceIntent = Intent(context, AlarmPlaybackService::class.java).apply {
                    action = AlarmPlaybackService.ACTION_START_ALARM
                    putExtras(intent)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(serviceIntent)
                } else {
                    context.startService(serviceIntent)
                }
            }
            ACTION_DISMISS_ALARM -> {
                AlarmPlaybackService.stopAlarm(context)
            }
            ACTION_SNOOZE_ALARM -> {
                AlarmPlaybackService.stopAlarm(context)
                val scheduler = AlarmScheduler(context)
                scheduler.scheduleSnooze(
                    alarmId = intent.getStringExtra(AlarmScheduler.EXTRA_ALARM_ID) ?: "snooze",
                    label = intent.getStringExtra(AlarmScheduler.EXTRA_LABEL) ?: "Morning Alarm",
                    soundType = intent.getStringExtra(AlarmScheduler.EXTRA_SOUND_TYPE) ?: SoundType.BUILTIN.wireValue,
                    soundName = intent.getStringExtra(AlarmScheduler.EXTRA_SOUND_NAME) ?: "Solar Rise",
                    soundUri = intent.getStringExtra(AlarmScheduler.EXTRA_SOUND_URI).orEmpty(),
                    vibrate = intent.getBooleanExtra(AlarmScheduler.EXTRA_VIBRATE, true),
                    linkedRoomId = intent.getStringExtra(AlarmScheduler.EXTRA_LINKED_ROOM_ID).orEmpty(),
                    delayMinutes = 5
                )
            }
        }
    }

    companion object {
        const val ACTION_ALARM_TRIGGERED = "com.example.alarm.ALARM_TRIGGERED"
        const val ACTION_DISMISS_ALARM = "com.example.alarm.DISMISS_ALARM"
        const val ACTION_SNOOZE_ALARM = "com.example.alarm.SNOOZE_ALARM"
    }
}
