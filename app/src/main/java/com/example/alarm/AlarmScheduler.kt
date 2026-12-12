package com.example.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.example.MainActivity
import java.util.Calendar

data class ScheduledAlarmSpec(
    val alarmId: String,
    val label: String,
    val hour: Int,
    val minute: Int,
    val repeatDays: List<Int>,
    val soundType: String,
    val soundName: String,
    val soundUri: String,
    val vibrate: Boolean,
    val linkedRoomId: String
)

class AlarmScheduler(private val context: Context) {
    private val appContext = context.applicationContext
    private val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    fun canScheduleExactAlarms(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    fun scheduleAlarm(spec: ScheduledAlarmSpec): Long {
        val triggerAtMillis = computeNextTriggerMillis(spec.hour, spec.minute, spec.repeatDays)
        val pendingIntent = buildAlarmPendingIntent(spec)

        try {
            if (canScheduleExactAlarms()) {
                val showIntent = PendingIntent.getActivity(
                    appContext,
                    spec.alarmId.hashCode(),
                    Intent(appContext, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val clockInfo = AlarmManager.AlarmClockInfo(triggerAtMillis, showIntent)
                alarmManager.setAlarmClock(clockInfo, pendingIntent)
            } else {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "Exact alarm permission unavailable; falling back to inexact alarm", e)
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent
            )
        }
        return triggerAtMillis
    }

    fun scheduleSnooze(
        alarmId: String,
        label: String,
        soundType: String,
        soundName: String,
        soundUri: String,
        vibrate: Boolean,
        linkedRoomId: String,
        delayMinutes: Int = 5
    ): Long {
        val triggerAtMillis = System.currentTimeMillis() + delayMinutes * 60_000L
        val intent = Intent(appContext, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_ALARM_TRIGGERED
            putExtra(EXTRA_ALARM_ID, alarmId)
            putExtra(EXTRA_LABEL, "$label (Snoozed)")
            putExtra(EXTRA_SOUND_TYPE, soundType)
            putExtra(EXTRA_SOUND_NAME, soundName)
            putExtra(EXTRA_SOUND_URI, soundUri)
            putExtra(EXTRA_VIBRATE, vibrate)
            putExtra(EXTRA_LINKED_ROOM_ID, linkedRoomId)
            putExtra(EXTRA_TARGET_WAKE_MILLIS, triggerAtMillis)
        }
        val pi = PendingIntent.getBroadcast(
            appContext,
            (alarmId + "_snooze").hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        try {
            if (canScheduleExactAlarms()) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
            }
        } catch (_: SecurityException) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
        }
        return triggerAtMillis
    }

    fun cancelAlarm(alarmId: String) {
        val intent = Intent(appContext, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_ALARM_TRIGGERED
        }
        val pi = PendingIntent.getBroadcast(
            appContext,
            alarmId.hashCode(),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            alarmManager.cancel(pi)
            pi.cancel()
        }
    }

    fun triggerImmediateTestAlarm(
        alarmId: String,
        label: String,
        soundType: String,
        soundName: String,
        soundUri: String,
        vibrate: Boolean,
        linkedRoomId: String
    ) {
        val serviceIntent = Intent(appContext, AlarmPlaybackService::class.java).apply {
            action = AlarmPlaybackService.ACTION_START_ALARM
            putExtra(EXTRA_ALARM_ID, alarmId)
            putExtra(EXTRA_LABEL, label)
            putExtra(EXTRA_SOUND_TYPE, soundType)
            putExtra(EXTRA_SOUND_NAME, soundName)
            putExtra(EXTRA_SOUND_URI, soundUri)
            putExtra(EXTRA_VIBRATE, vibrate)
            putExtra(EXTRA_LINKED_ROOM_ID, linkedRoomId)
            putExtra(EXTRA_TARGET_WAKE_MILLIS, System.currentTimeMillis())
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            appContext.startForegroundService(serviceIntent)
        } else {
            appContext.startService(serviceIntent)
        }
    }

    private fun buildAlarmPendingIntent(spec: ScheduledAlarmSpec): PendingIntent {
        val targetMillis = computeNextTriggerMillis(spec.hour, spec.minute, spec.repeatDays)
        val intent = Intent(appContext, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_ALARM_TRIGGERED
            putExtra(EXTRA_ALARM_ID, spec.alarmId)
            putExtra(EXTRA_LABEL, spec.label)
            putExtra(EXTRA_SOUND_TYPE, spec.soundType)
            putExtra(EXTRA_SOUND_NAME, spec.soundName)
            putExtra(EXTRA_SOUND_URI, spec.soundUri)
            putExtra(EXTRA_VIBRATE, spec.vibrate)
            putExtra(EXTRA_LINKED_ROOM_ID, spec.linkedRoomId)
            putExtra(EXTRA_TARGET_WAKE_MILLIS, targetMillis)
        }
        return PendingIntent.getBroadcast(
            appContext,
            spec.alarmId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        private const val TAG = "AlarmScheduler"
        const val EXTRA_ALARM_ID = "extra_alarm_id"
        const val EXTRA_LABEL = "extra_label"
        const val EXTRA_SOUND_TYPE = "extra_sound_type"
        const val EXTRA_SOUND_NAME = "extra_sound_name"
        const val EXTRA_SOUND_URI = "extra_sound_uri"
        const val EXTRA_VIBRATE = "extra_vibrate"
        const val EXTRA_LINKED_ROOM_ID = "extra_linked_room_id"
        const val EXTRA_TARGET_WAKE_MILLIS = "extra_target_wake_millis"

        /**
         * Computes the next trigger timestamp in epoch millis for the given hour, minute,
         * and ISO weekday repeatDays (1 = Monday .. 7 = Sunday).
         */
        fun computeNextTriggerMillis(hour: Int, minute: Int, repeatDays: List<Int>): Long {
            val now = Calendar.getInstance()
            val candidate = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, hour)
                set(Calendar.MINUTE, minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            if (repeatDays.isEmpty()) {
                if (candidate.timeInMillis <= now.timeInMillis) {
                    candidate.add(Calendar.DAY_OF_YEAR, 1)
                }
                return candidate.timeInMillis
            }

            for (offset in 0..7) {
                val probe = (candidate.clone() as Calendar).apply {
                    add(Calendar.DAY_OF_YEAR, offset)
                }
                val isoDay = calendarDayToIso(probe.get(Calendar.DAY_OF_WEEK))
                if (isoDay in repeatDays && probe.timeInMillis > now.timeInMillis) {
                    return probe.timeInMillis
                }
            }
            candidate.add(Calendar.DAY_OF_YEAR, 1)
            return candidate.timeInMillis
        }

        private fun calendarDayToIso(calendarDay: Int): Int = when (calendarDay) {
            Calendar.MONDAY -> 1
            Calendar.TUESDAY -> 2
            Calendar.WEDNESDAY -> 3
            Calendar.THURSDAY -> 4
            Calendar.FRIDAY -> 5
            Calendar.SATURDAY -> 6
            Calendar.SUNDAY -> 7
            else -> 1
        }
    }
}
