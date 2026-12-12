package com.example.alarm

import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.PowerManager
import android.os.Process
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private val Context.sleepScreenTimeDataStore by preferencesDataStore(name = "dawnclub_sleep_screentime")

data class PostSleepScreenStats(
    val optionEnabled: Boolean = true,
    val sessionActive: Boolean = false,
    val sleepStartMillis: Long = 0L,
    val accumulatedScreenOnMillis: Long = 0L,
    val screenWakeCount: Int = 0,
    val screenCurrentlyOn: Boolean = false,
    val usageAccessGranted: Boolean = false
) {
    val totalScreenTimeSeconds: Long
        get() = (accumulatedScreenOnMillis / 1000L).coerceIn(0L, 86400L)
}

/**
 * Tracks real device screen-on time after the user presses the "Sleep Now" button using
 * PowerManager.isInteractive + ACTION_SCREEN_ON / ACTION_SCREEN_OFF / ACTION_USER_PRESENT
 * broadcasts, enriched by UsageStatsManager when optional Usage Access is granted.
 */
class SleepScreenTimeTracker(context: Context) {
    private val appContext = context.applicationContext
    private val powerManager = appContext.getSystemService(Context.POWER_SERVICE) as PowerManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val keyOptionEnabled = booleanPreferencesKey("track_post_sleep_screen_time")
    private val keySessionActive = booleanPreferencesKey("sleep_session_active")
    private val keySleepStart = longPreferencesKey("sleep_start_millis")
    private val keyAccumulatedMs = longPreferencesKey("accumulated_screen_on_ms")
    private val keyLastScreenOnMs = longPreferencesKey("last_screen_on_ms")
    private val keyWakeCount = intPreferencesKey("screen_wake_count")

    @Volatile
    private var optionEnabled: Boolean = true

    @Volatile
    private var sessionActive: Boolean = false

    @Volatile
    private var sleepStartMillis: Long = 0L

    @Volatile
    private var committedScreenOnMs: Long = 0L

    @Volatile
    private var currentScreenOnStartMs: Long = 0L

    @Volatile
    private var wakeCount: Int = 0

    private val _stats = MutableStateFlow(PostSleepScreenStats())
    val stats: StateFlow<PostSleepScreenStats> = _stats.asStateFlow()

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (!sessionActive || !optionEnabled) return
            val now = System.currentTimeMillis()
            when (intent?.action) {
                Intent.ACTION_SCREEN_ON -> {
                    if (currentScreenOnStartMs == 0L) {
                        currentScreenOnStartMs = now
                        wakeCount += 1
                        persistAsync()
                        emitSnapshot(now)
                    }
                }
                Intent.ACTION_USER_PRESENT -> {
                    if (currentScreenOnStartMs == 0L) {
                        currentScreenOnStartMs = now
                        wakeCount += 1
                        persistAsync()
                        emitSnapshot(now)
                    }
                }
                Intent.ACTION_SCREEN_OFF -> {
                    if (currentScreenOnStartMs > 0L) {
                        committedScreenOnMs += (now - currentScreenOnStartMs).coerceAtLeast(0L)
                        currentScreenOnStartMs = 0L
                        persistAsync()
                        emitSnapshot(now)
                    }
                }
            }
        }
    }

    init {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            appContext.registerReceiver(screenReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            appContext.registerReceiver(screenReceiver, filter)
        }

        scope.launch {
            restoreFromDisk()
            while (isActive) {
                emitSnapshot(System.currentTimeMillis())
                delay(1000L)
            }
        }
    }

    fun setOptionEnabled(enabled: Boolean) {
        optionEnabled = enabled
        val now = System.currentTimeMillis()
        if (!enabled && currentScreenOnStartMs > 0L) {
            committedScreenOnMs += (now - currentScreenOnStartMs).coerceAtLeast(0L)
            currentScreenOnStartMs = 0L
        } else if (enabled && sessionActive && powerManager.isInteractive && currentScreenOnStartMs == 0L) {
            currentScreenOnStartMs = now
        }
        persistAsync()
        emitSnapshot(now)
    }

    fun startSleepSession(startMillis: Long) {
        sessionActive = true
        sleepStartMillis = startMillis
        committedScreenOnMs = 0L
        wakeCount = 0
        currentScreenOnStartMs = if (optionEnabled && powerManager.isInteractive) startMillis else 0L
        persistAsync()
        emitSnapshot(startMillis)
    }

    fun stopSleepSession(): Long {
        val now = System.currentTimeMillis()
        val finalMs = computeLiveScreenOnMillis(now)
        sessionActive = false
        committedScreenOnMs = finalMs
        currentScreenOnStartMs = 0L
        persistAsync()
        emitSnapshot(now)
        return (finalMs / 1000L).coerceIn(0L, 86400L)
    }

    fun hasUsageAccessPermission(): Boolean {
        return try {
            val appOps = appContext.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                appOps.unsafeCheckOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(),
                    appContext.packageName
                )
            } else {
                @Suppress("DEPRECATION")
                appOps.checkOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(),
                    appContext.packageName
                )
            }
            mode == AppOpsManager.MODE_ALLOWED
        } catch (_: Exception) {
            false
        }
    }

    private fun computeLiveScreenOnMillis(now: Long): Long {
        val broadcastTrackedMs = if (sessionActive && optionEnabled && currentScreenOnStartMs > 0L && powerManager.isInteractive) {
            committedScreenOnMs + (now - currentScreenOnStartMs).coerceAtLeast(0L)
        } else {
            committedScreenOnMs
        }

        val usageStatsMs = if (sessionActive && optionEnabled && sleepStartMillis > 0L && hasUsageAccessPermission()) {
            queryUsageStatsForegroundMs(sleepStartMillis, now)
        } else {
            0L
        }

        return maxOf(broadcastTrackedMs, usageStatsMs).coerceIn(0L, 86_400_000L)
    }

    private fun queryUsageStatsForegroundMs(startMs: Long, endMs: Long): Long {
        return try {
            val usm = appContext.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return 0L
            val statsList = usm.queryUsageStats(UsageStatsManager.INTERVAL_BEST, startMs, endMs).orEmpty()
            var sum = 0L
            for (stat in statsList) {
                if (stat.lastTimeUsed >= startMs) {
                    sum += stat.totalTimeInForeground.coerceAtMost((endMs - startMs).coerceAtLeast(0L))
                }
            }
            sum.coerceAtMost((endMs - startMs).coerceAtLeast(0L))
        } catch (_: Exception) {
            0L
        }
    }

    private suspend fun restoreFromDisk() {
        val prefs = appContext.sleepScreenTimeDataStore.data.first()
        optionEnabled = prefs[keyOptionEnabled] ?: true
        sessionActive = prefs[keySessionActive] ?: false
        sleepStartMillis = prefs[keySleepStart] ?: 0L
        committedScreenOnMs = prefs[keyAccumulatedMs] ?: 0L
        currentScreenOnStartMs = prefs[keyLastScreenOnMs] ?: 0L
        wakeCount = prefs[keyWakeCount] ?: 0
        if (sessionActive && optionEnabled && powerManager.isInteractive && currentScreenOnStartMs == 0L) {
            currentScreenOnStartMs = System.currentTimeMillis()
        }
        emitSnapshot(System.currentTimeMillis())
    }

    private fun persistAsync() {
        val opt = optionEnabled
        val active = sessionActive
        val start = sleepStartMillis
        val committed = committedScreenOnMs
        val lastOn = currentScreenOnStartMs
        val wakes = wakeCount
        scope.launch {
            appContext.sleepScreenTimeDataStore.edit { prefs ->
                prefs[keyOptionEnabled] = opt
                prefs[keySessionActive] = active
                prefs[keySleepStart] = start
                prefs[keyAccumulatedMs] = committed
                prefs[keyLastScreenOnMs] = lastOn
                prefs[keyWakeCount] = wakes
            }
        }
    }

    private fun emitSnapshot(now: Long) {
        val totalMs = computeLiveScreenOnMillis(now)
        _stats.value = PostSleepScreenStats(
            optionEnabled = optionEnabled,
            sessionActive = sessionActive,
            sleepStartMillis = sleepStartMillis,
            accumulatedScreenOnMillis = totalMs,
            screenWakeCount = wakeCount,
            screenCurrentlyOn = powerManager.isInteractive,
            usageAccessGranted = hasUsageAccessPermission()
        )
    }

    fun release() {
        try {
            appContext.unregisterReceiver(screenReceiver)
        } catch (_: Exception) {
        }
        scope.cancel()
    }
}
