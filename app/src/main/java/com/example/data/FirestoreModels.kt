package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Early Riser",
    val avatarInitials: String = "ER",
    val bedtimeHour: Long = 22L,
    val bedtimeMinute: Long = 30L,
    val wakeHour: Long = 6L,
    val wakeMinute: Long = 30L,
    val sleepingNow: Boolean = false,
    val lastSleepStartMillis: Long = 0L,
    val lastWakeUpMillis: Long = 0L,
    val currentStreak: Long = 0L,
    val bestStreak: Long = 0L,
    val totalWakeAttempts: Long = 0L,
    val onTimeWakeCount: Long = 0L,
    val consistencyScore: Long = 0L,
    val preferredToneName: String = "Solar Rise",
    val postSleepScreenTimeSec: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val onTimeRatePercent: Int
        get() = if (totalWakeAttempts <= 0L) 100
        else ((onTimeWakeCount * 100L) / totalWakeAttempts).toInt().coerceIn(0, 100)
}

@Keep
@IgnoreExtraProperties
data class AlarmItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val label: String = "Morning Alarm",
    val hour: Long = 6L,
    val minute: Long = 30L,
    val enabled: Boolean = true,
    val repeatDays: List<Long> = listOf(1L, 2L, 3L, 4L, 5L),
    val soundType: String = "BUILTIN",
    val soundName: String = "Solar Rise",
    val soundUri: String = "",
    val vibrate: Boolean = true,
    val linkedRoomId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SleepLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val dateKey: String = "",
    val sleepStartMillis: Long = 0L,
    val targetWakeMillis: Long = 0L,
    val actualWakeMillis: Long = 0L,
    val sleepDurationMinutes: Long = 0L,
    val onTime: Boolean = true,
    val roomId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LeaderboardEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Early Riser",
    val avatarInitials: String = "ER",
    val publicVisible: Boolean = true,
    val currentStreak: Long = 0L,
    val bestStreak: Long = 0L,
    val onTimeRate: Long = 100L,
    val onTimeWakeCount: Long = 0L,
    val totalWakeAttempts: Long = 0L,
    val consistencyScore: Long = 0L,
    val lastStatus: String = "READY",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChallengeRoom(
    @DocumentId val id: String = "",
    val creatorId: String = "",
    val creatorName: String = "",
    val title: String = "",
    val description: String = "",
    val roomType: String = "CHALLENGE",
    val inviteCode: String = "",
    val targetHour: Long = 6L,
    val targetMinute: Long = 30L,
    val graceMinutes: Long = 10L,
    val status: String = "ACTIVE",
    val openToJoin: Boolean = true,
    val memberUids: List<String> = emptyList(),
    val memberCount: Long = 1L,
    val wokeUpCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RoomMemberProgress(
    @DocumentId val id: String = "",
    val userId: String = "",
    val roomId: String = "",
    val displayName: String = "",
    val avatarInitials: String = "",
    val status: String = "READY",
    val sleepStartMillis: Long = 0L,
    val wokeUpMillis: Long = 0L,
    val onTimeToday: Boolean = false,
    val currentStreak: Long = 0L,
    val onTimeRate: Long = 100L,
    val visibleToRoom: Boolean = true,
    val postSleepScreenTimeSec: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

object TimeFormatters {
    fun formatClockTime(hour: Int, minute: Int): String {
        val h12 = when {
            hour == 0 -> 12
            hour > 12 -> hour - 12
            else -> hour
        }
        val amPm = if (hour < 12) "AM" else "PM"
        return String.format(Locale.US, "%d:%02d %s", h12, minute, amPm)
    }

    fun formatClockDigits(hour: Int, minute: Int): Pair<String, String> {
        val h12 = when {
            hour == 0 -> 12
            hour > 12 -> hour - 12
            else -> hour
        }
        val amPm = if (hour < 12) "AM" else "PM"
        return String.format(Locale.US, "%d:%02d", h12, minute) to amPm
    }

    fun formatEpochTime(millis: Long): String {
        if (millis <= 0L) return "--:--"
        val fmt = SimpleDateFormat("h:mm a", Locale.US)
        return fmt.format(Date(millis))
    }

    fun formatDurationMinutes(minutes: Long): String {
        if (minutes <= 0L) return "—"
        val h = minutes / 60L
        val m = minutes % 60L
        return if (h > 0) "${h}h ${m}m" else "${m}m"
    }

    fun formatDurationSeconds(seconds: Long): String {
        val safe = seconds.coerceAtLeast(0L)
        if (safe < 60L) return "${safe}s"
        val hours = safe / 3600L
        val mins = (safe % 3600L) / 60L
        val secs = safe % 60L
        return when {
            hours > 0L -> String.format(Locale.US, "%dh %02dm", hours, mins)
            else -> String.format(Locale.US, "%dm %02ds", mins, secs)
        }
    }

    fun formatRepeatDays(days: List<Long>): String {
        if (days.isEmpty()) return "One-time"
        val sorted = days.map { it.toInt() }.distinct().sorted()
        if (sorted == listOf(1, 2, 3, 4, 5, 6, 7)) return "Every day"
        if (sorted == listOf(1, 2, 3, 4, 5)) return "Weekdays"
        if (sorted == listOf(6, 7)) return "Weekends"
        val labels = mapOf(1 to "Mon", 2 to "Tue", 3 to "Wed", 4 to "Thu", 5 to "Fri", 6 to "Sat", 7 to "Sun")
        return sorted.mapNotNull { labels[it] }.joinToString(" · ")
    }

    fun todayDateKey(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    fun initialsFromName(name: String): String {
        val parts = name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        return when {
            parts.isEmpty() -> "DC"
            parts.size == 1 -> parts[0].take(2).uppercase(Locale.US)
            else -> "${parts[0].first()}${parts[1].first()}".uppercase(Locale.US)
        }.take(3)
    }

    fun computeConsistencyScore(currentStreak: Long, onTimeRate: Long, onTimeCount: Long): Long {
        val raw = currentStreak * 50L + onTimeRate * 5L + onTimeCount * 10L
        return raw.coerceIn(0L, 10000L)
    }
}
