package com.example.hostserver

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Foreground dataSync service keeping the host-device HTTP room server alive while
 * broadcasting via mDNS/NSD (_dawnclub._tcp.) so nearby devices on the same Wi-Fi auto-discover it.
 */
class HostServerForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var snapshotCollectorJob: Job? = null
    private var nsdManager: NsdManager? = null
    private var registrationListener: NsdManager.RegistrationListener? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_HOST_SERVER -> {
                shutdownServerAndStopSelf()
                return START_NOT_STICKY
            }
            ACTION_START_HOST_SERVER -> {
                val roomId = intent.getStringExtra(EXTRA_ROOM_ID) ?: "host_${System.currentTimeMillis()}"
                val title = intent.getStringExtra(EXTRA_TITLE) ?: "DawnClub Host Room"
                val description = intent.getStringExtra(EXTRA_DESCRIPTION).orEmpty()
                val roomType = intent.getStringExtra(EXTRA_ROOM_TYPE) ?: "CHALLENGE"
                val inviteCode = intent.getStringExtra(EXTRA_INVITE_CODE) ?: "HOST50"
                val hostUserId = intent.getStringExtra(EXTRA_HOST_UID) ?: return START_NOT_STICKY
                val hostName = intent.getStringExtra(EXTRA_HOST_NAME) ?: "Host"
                val hostInitials = intent.getStringExtra(EXTRA_HOST_INITIALS) ?: "HC"
                val targetHour = intent.getIntExtra(EXTRA_TARGET_HOUR, 6)
                val targetMinute = intent.getIntExtra(EXTRA_TARGET_MINUTE, 30)
                val sleepingNow = intent.getBooleanExtra(EXTRA_SLEEPING_NOW, false)
                val sleepStartMillis = intent.getLongExtra(EXTRA_SLEEP_START_MILLIS, 0L)
                val streak = intent.getIntExtra(EXTRA_STREAK, 0)
                val onTimeRate = intent.getIntExtra(EXTRA_ON_TIME_RATE, 100)

                val config = HostRoomConfig(
                    roomId = roomId,
                    title = title,
                    description = description,
                    roomType = roomType,
                    inviteCode = inviteCode,
                    hostUserId = hostUserId,
                    hostDisplayName = hostName,
                    targetHour = targetHour,
                    targetMinute = targetMinute,
                    maxCapacity = if (roomType == "DUEL") 2 else 50
                )
                val hostMember = HostMemberState(
                    userId = hostUserId,
                    displayName = hostName,
                    avatarInitials = hostInitials,
                    status = if (sleepingNow) "SLEEPING" else "READY",
                    sleepStartMillis = sleepStartMillis,
                    wokeUpMillis = 0L,
                    onTimeToday = false,
                    currentStreak = streak,
                    onTimeRate = onTimeRate,
                    isHost = true,
                    updatedAtMillis = System.currentTimeMillis()
                )

                activeServer?.stop()
                val server = LocalHostRoomServer(config, hostMember)
                val startResult = server.start()
                if (startResult.isFailure) {
                    _serverError.value = startResult.exceptionOrNull()?.localizedMessage
                        ?: "Unable to start host server on this device."
                    stopSelf()
                    return START_NOT_STICKY
                }

                activeServer = server
                _serverError.value = null
                _isHosting.value = true

                ensureChannel()
                val initialSnap = server.snapshot.value
                val notification = buildNotification(initialSnap)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    startForeground(
                        NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                    )
                } else {
                    startForeground(NOTIFICATION_ID, notification)
                }

                registerNsdService(title, server.boundPort)

                snapshotCollectorJob?.cancel()
                snapshotCollectorJob = serviceScope.launch {
                    server.snapshot.collect { snap ->
                        _hostedRoomSnapshot.value = snap
                        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                        nm.notify(NOTIFICATION_ID, buildNotification(snap))
                    }
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun registerNsdService(title: String, port: Int) {
        unregisterNsdService()
        try {
            val mgr = getSystemService(Context.NSD_SERVICE) as NsdManager
            nsdManager = mgr
            val safeServiceName = "DawnClub-${title.replace(Regex("[^a-zA-Z0-9 ]"), "").trim().take(18).ifBlank { "Room" }}"
            val serviceInfo = NsdServiceInfo().apply {
                serviceName = safeServiceName
                serviceType = NSD_SERVICE_TYPE
                setPort(port)
            }
            val listener = object : NsdManager.RegistrationListener {
                override fun onServiceRegistered(info: NsdServiceInfo) {
                    Log.i(TAG, "NSD registered host room: ${info.serviceName} on port $port")
                }
                override fun onRegistrationFailed(info: NsdServiceInfo, errorCode: Int) {
                    Log.w(TAG, "NSD registration failed: $errorCode")
                }
                override fun onServiceUnregistered(info: NsdServiceInfo) {}
                override fun onUnregistrationFailed(info: NsdServiceInfo, errorCode: Int) {}
            }
            registrationListener = listener
            mgr.registerService(serviceInfo, NsdManager.PROTOCOL_DNS_SD, listener)
        } catch (e: Exception) {
            Log.w(TAG, "NSD broadcast unavailable: ${e.message}")
        }
    }

    private fun unregisterNsdService() {
        try {
            registrationListener?.let { nsdManager?.unregisterService(it) }
        } catch (_: Exception) {
        }
        registrationListener = null
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                "DawnClub Host Server",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps your device's local multiplayer room server active."
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(snap: HostRoomSnapshot): Notification {
        val openPi = PendingIntent.getActivity(
            this,
            5101,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopPi = PendingIntent.getService(
            this,
            5102,
            Intent(this, HostServerForegroundService::class.java).apply {
                action = ACTION_STOP_HOST_SERVER
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Hosting: ${snap.title} (${snap.memberCount}/${snap.maxCapacity})")
            .setContentText("Server ${snap.hostAddress}:${snap.port} • Code ${snap.inviteCode}")
            .setOngoing(true)
            .setContentIntent(openPi)
            .addAction(0, "Stop Server", stopPi)
            .build()
    }

    private fun shutdownServerAndStopSelf() {
        unregisterNsdService()
        snapshotCollectorJob?.cancel()
        activeServer?.stop()
        activeServer = null
        _isHosting.value = false
        _hostedRoomSnapshot.value = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        unregisterNsdService()
        snapshotCollectorJob?.cancel()
        activeServer?.stop()
        activeServer = null
        _isHosting.value = false
        _hostedRoomSnapshot.value = null
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "HostServerFgService"
        const val CHANNEL_ID = "dawnclub_host_server_channel"
        const val NOTIFICATION_ID = 5201
        const val NSD_SERVICE_TYPE = "_dawnclub._tcp."

        const val ACTION_START_HOST_SERVER = "com.example.hostserver.START"
        const val ACTION_STOP_HOST_SERVER = "com.example.hostserver.STOP"

        const val EXTRA_ROOM_ID = "extra_room_id"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_DESCRIPTION = "extra_description"
        const val EXTRA_ROOM_TYPE = "extra_room_type"
        const val EXTRA_INVITE_CODE = "extra_invite_code"
        const val EXTRA_HOST_UID = "extra_host_uid"
        const val EXTRA_HOST_NAME = "extra_host_name"
        const val EXTRA_HOST_INITIALS = "extra_host_initials"
        const val EXTRA_TARGET_HOUR = "extra_target_hour"
        const val EXTRA_TARGET_MINUTE = "extra_target_minute"
        const val EXTRA_SLEEPING_NOW = "extra_sleeping_now"
        const val EXTRA_SLEEP_START_MILLIS = "extra_sleep_start_millis"
        const val EXTRA_STREAK = "extra_streak"
        const val EXTRA_ON_TIME_RATE = "extra_on_time_rate"

        @Volatile
        private var activeServer: LocalHostRoomServer? = null

        private val _hostedRoomSnapshot = MutableStateFlow<HostRoomSnapshot?>(null)
        val hostedRoomSnapshot: StateFlow<HostRoomSnapshot?> = _hostedRoomSnapshot.asStateFlow()

        private val _isHosting = MutableStateFlow(false)
        val isHosting: StateFlow<Boolean> = _isHosting.asStateFlow()

        private val _serverError = MutableStateFlow<String?>(null)
        val serverError: StateFlow<String?> = _serverError.asStateFlow()

        fun startHosting(
            context: Context,
            config: HostRoomConfig,
            hostInitials: String,
            sleepingNow: Boolean,
            sleepStartMillis: Long,
            streak: Int,
            onTimeRate: Int
        ) {
            val intent = Intent(context.applicationContext, HostServerForegroundService::class.java).apply {
                action = ACTION_START_HOST_SERVER
                putExtra(EXTRA_ROOM_ID, config.roomId)
                putExtra(EXTRA_TITLE, config.title)
                putExtra(EXTRA_DESCRIPTION, config.description)
                putExtra(EXTRA_ROOM_TYPE, config.roomType)
                putExtra(EXTRA_INVITE_CODE, config.inviteCode)
                putExtra(EXTRA_HOST_UID, config.hostUserId)
                putExtra(EXTRA_HOST_NAME, config.hostDisplayName)
                putExtra(EXTRA_HOST_INITIALS, hostInitials)
                putExtra(EXTRA_TARGET_HOUR, config.targetHour)
                putExtra(EXTRA_TARGET_MINUTE, config.targetMinute)
                putExtra(EXTRA_SLEEPING_NOW, sleepingNow)
                putExtra(EXTRA_SLEEP_START_MILLIS, sleepStartMillis)
                putExtra(EXTRA_STREAK, streak)
                putExtra(EXTRA_ON_TIME_RATE, onTimeRate)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.applicationContext.startForegroundService(intent)
            } else {
                context.applicationContext.startService(intent)
            }
        }

        fun stopHosting(context: Context) {
            val intent = Intent(context.applicationContext, HostServerForegroundService::class.java).apply {
                action = ACTION_STOP_HOST_SERVER
            }
            try {
                context.applicationContext.startService(intent)
            } catch (_: Exception) {
                context.applicationContext.stopService(intent)
            }
        }

        fun notifyHostSleepNow(userId: String, sleepStartMillis: Long) {
            activeServer?.updateMemberSleepNow(userId, sleepStartMillis)
        }

        fun notifyHostScreenTime(userId: String, postSleepScreenTimeSec: Long) {
            activeServer?.updateMemberScreenTime(userId, postSleepScreenTimeSec)
        }

        fun notifyHostWakeUp(
            userId: String,
            onTime: Boolean,
            snoozed: Boolean,
            wokeUpMillis: Long,
            currentStreak: Int,
            onTimeRate: Int
        ) {
            activeServer?.updateMemberWakeUp(userId, onTime, snoozed, wokeUpMillis, currentStreak, onTimeRate)
        }

        fun completeHostedRoom() {
            activeServer?.markCompleted()
        }
    }
}
