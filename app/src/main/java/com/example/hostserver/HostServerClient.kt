package com.example.hostserver

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets

/**
 * Real LAN HTTP/JSON client for communicating directly with a Host Device running LocalHostRoomServer.
 */
class HostServerClient {

    suspend fun probeHealth(hostIp: String, port: Int): Result<JSONObject> =
        requestJson("GET", hostIp, port, "/api/health", null)

    suspend fun fetchRoom(hostIp: String, port: Int): Result<HostRoomSnapshot> =
        requestJson("GET", hostIp, port, "/api/room", null).map { json ->
            HostRoomSnapshot.fromJson(json, fallbackAddress = hostIp, fallbackPort = port)
        }

    suspend fun joinHostRoom(
        hostIp: String,
        port: Int,
        inviteCode: String,
        userId: String,
        displayName: String,
        avatarInitials: String,
        sleepingNow: Boolean,
        sleepStartMillis: Long,
        currentStreak: Int,
        onTimeRate: Int
    ): Result<HostRoomSnapshot> {
        val body = JSONObject().apply {
            put("inviteCode", inviteCode.trim().uppercase())
            put("userId", userId)
            put("displayName", displayName)
            put("avatarInitials", avatarInitials)
            put("sleepingNow", sleepingNow)
            put("sleepStartMillis", sleepStartMillis)
            put("currentStreak", currentStreak)
            put("onTimeRate", onTimeRate)
        }
        return requestJson("POST", hostIp, port, "/api/join", body).map { json ->
            HostRoomSnapshot.fromJson(json, fallbackAddress = hostIp, fallbackPort = port)
        }
    }

    suspend fun sendSleepNow(
        hostIp: String,
        port: Int,
        userId: String,
        sleepStartMillis: Long
    ): Result<HostRoomSnapshot> {
        val body = JSONObject().apply {
            put("userId", userId)
            put("sleepStartMillis", sleepStartMillis)
        }
        return requestJson("POST", hostIp, port, "/api/sleep", body).map { json ->
            HostRoomSnapshot.fromJson(json, fallbackAddress = hostIp, fallbackPort = port)
        }
    }

    suspend fun sendScreenTime(
        hostIp: String,
        port: Int,
        userId: String,
        postSleepScreenTimeSec: Long
    ): Result<HostRoomSnapshot> {
        val body = JSONObject().apply {
            put("userId", userId)
            put("postSleepScreenTimeSec", postSleepScreenTimeSec)
        }
        return requestJson("POST", hostIp, port, "/api/screentime", body).map { json ->
            HostRoomSnapshot.fromJson(json, fallbackAddress = hostIp, fallbackPort = port)
        }
    }

    suspend fun sendWakeUp(
        hostIp: String,
        port: Int,
        userId: String,
        onTime: Boolean,
        snoozed: Boolean,
        wokeUpMillis: Long,
        currentStreak: Int,
        onTimeRate: Int
    ): Result<HostRoomSnapshot> {
        val body = JSONObject().apply {
            put("userId", userId)
            put("onTime", onTime)
            put("snoozed", snoozed)
            put("wokeUpMillis", wokeUpMillis)
            put("currentStreak", currentStreak)
            put("onTimeRate", onTimeRate)
        }
        return requestJson("POST", hostIp, port, "/api/wakeup", body).map { json ->
            HostRoomSnapshot.fromJson(json, fallbackAddress = hostIp, fallbackPort = port)
        }
    }

    suspend fun leaveHostRoom(
        hostIp: String,
        port: Int,
        userId: String
    ): Result<Unit> {
        val body = JSONObject().apply { put("userId", userId) }
        return requestJson("POST", hostIp, port, "/api/leave", body).map { Unit }
    }

    private suspend fun requestJson(
        method: String,
        hostIp: String,
        port: Int,
        path: String,
        payload: JSONObject?
    ): Result<JSONObject> = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            val cleanHost = hostIp.trim().removePrefix("http://").removePrefix("https://").substringBefore("/")
            val url = URL("http://$cleanHost:$port$path")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = 4000
                readTimeout = 4000
                setRequestProperty("Accept", "application/json")
                if (payload != null) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    OutputStreamWriter(outputStream, StandardCharsets.UTF_8).use { writer ->
                        writer.write(payload.toString())
                        writer.flush()
                    }
                }
            }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val raw = stream?.let {
                BufferedReader(InputStreamReader(it, StandardCharsets.UTF_8)).use { reader ->
                    reader.readText()
                }
            }.orEmpty()

            val json = if (raw.isNotBlank()) JSONObject(raw) else JSONObject()
            if (code in 200..299) {
                Result.success(json)
            } else {
                val errMsg = json.optString("error").ifBlank { "Host server returned HTTP $code" }
                Result.failure(IllegalStateException(errMsg))
            }
        } catch (e: Exception) {
            Log.w(TAG, "Host server request failed ($method http://$hostIp:$port$path): ${e.message}")
            Result.failure(e)
        } finally {
            conn?.disconnect()
        }
    }

    companion object {
        private const val TAG = "HostServerClient"
    }
}

/**
 * Discovers DawnClub Host Device servers on the local Wi-Fi network via Android NsdManager (mDNS).
 */
class HostServerDiscoveryManager(context: Context) {
    private val nsdManager = context.applicationContext.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private var discoveryListener: NsdManager.DiscoveryListener? = null
    private val discoveredMap = LinkedHashMap<String, DiscoveredHostServer>()

    private val _discoveredHosts = MutableStateFlow<List<DiscoveredHostServer>>(emptyList())
    val discoveredHosts: StateFlow<List<DiscoveredHostServer>> = _discoveredHosts.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    fun startDiscovery() {
        val mgr = nsdManager ?: return
        stopDiscovery()
        try {
            val listener = object : NsdManager.DiscoveryListener {
                override fun onDiscoveryStarted(regType: String) {
                    _isScanning.value = true
                }

                override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                    if (serviceInfo.serviceType.contains("_dawnclub")) {
                        resolveServiceCompat(mgr, serviceInfo)
                    }
                }

                override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                    synchronized(discoveredMap) {
                        discoveredMap.remove(serviceInfo.serviceName)
                        _discoveredHosts.value = discoveredMap.values.toList()
                    }
                }

                override fun onDiscoveryStopped(serviceType: String) {
                    _isScanning.value = false
                }

                override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                    _isScanning.value = false
                }

                override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                    _isScanning.value = false
                }
            }
            discoveryListener = listener
            mgr.discoverServices(HostServerForegroundService.NSD_SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
        } catch (e: Exception) {
            Log.w("HostNsdDiscovery", "Unable to start NSD discovery: ${e.message}")
            _isScanning.value = false
        }
    }

    @Suppress("DEPRECATION")
    private fun resolveServiceCompat(mgr: NsdManager, info: NsdServiceInfo) {
        try {
            mgr.resolveService(
                info,
                object : NsdManager.ResolveListener {
                    override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
                    override fun onServiceResolved(resolved: NsdServiceInfo) {
                        val ip = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                            resolved.hostAddresses.firstOrNull()?.hostAddress
                        } else {
                            resolved.host?.hostAddress
                        } ?: return
                        val entry = DiscoveredHostServer(
                            serviceName = resolved.serviceName,
                            hostIp = ip,
                            port = resolved.port,
                            title = resolved.serviceName.removePrefix("DawnClub-").ifBlank { "Host Room" }
                        )
                        synchronized(discoveredMap) {
                            discoveredMap[resolved.serviceName] = entry
                            _discoveredHosts.value = discoveredMap.values.toList()
                        }
                    }
                }
            )
        } catch (_: Exception) {
        }
    }

    fun stopDiscovery() {
        try {
            discoveryListener?.let { nsdManager?.stopServiceDiscovery(it) }
        } catch (_: Exception) {
        }
        discoveryListener = null
        _isScanning.value = false
    }
}
