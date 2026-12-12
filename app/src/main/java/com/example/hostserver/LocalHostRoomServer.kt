package com.example.hostserver

import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.nio.charset.StandardCharsets
import java.util.concurrent.ConcurrentHashMap

/**
 * Embedded HTTP/JSON room server running directly on the host Android device.
 * Supports up to 50 concurrent competitors for CHALLENGE rooms (or 2 for 1v1 DUEL rooms)
 * with real TCP ServerSocket handling over Wi-Fi / LAN.
 */
class LocalHostRoomServer(
    private val config: HostRoomConfig,
    hostInitialMember: HostMemberState,
    preferredPort: Int = DEFAULT_PORT
) {
    private val serverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val membersMap = ConcurrentHashMap<String, HostMemberState>()
    private var serverSocket: ServerSocket? = null

    @Volatile
    private var roomStatus: String = "ACTIVE"

    var boundPort: Int = preferredPort
        private set

    var hostIp: String = HostNetworkUtils.getLocalIpv4Address()
        private set

    private val _snapshot = MutableStateFlow(buildSnapshot())
    val snapshot: StateFlow<HostRoomSnapshot> = _snapshot.asStateFlow()

    private val _running = MutableStateFlow(false)
    val running: StateFlow<Boolean> = _running.asStateFlow()

    init {
        membersMap[hostInitialMember.userId] = hostInitialMember
        _snapshot.value = buildSnapshot()
    }

    fun start(): Result<Pair<String, Int>> {
        if (_running.value) return Result.success(hostIp to boundPort)
        return try {
            val socket = bindAvailableSocket(boundPort)
            serverSocket = socket
            boundPort = socket.localPort
            hostIp = HostNetworkUtils.getLocalIpv4Address()
            _running.value = true
            publishSnapshot()

            serverScope.launch {
                while (isActive && !socket.isClosed) {
                    try {
                        val client = socket.accept()
                        launch { handleClientSocket(client) }
                    } catch (e: SocketException) {
                        if (!socket.isClosed) {
                            Log.w(TAG, "Socket accept error: ${e.message}")
                        }
                        break
                    } catch (e: Exception) {
                        Log.w(TAG, "Unexpected accept loop error", e)
                    }
                }
            }
            Log.i(TAG, "Host device server started at http://$hostIp:$boundPort (max=${config.maxCapacity})")
            Result.success(hostIp to boundPort)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start host server", e)
            stop()
            Result.failure(e)
        }
    }

    fun stop() {
        _running.value = false
        try {
            serverSocket?.close()
        } catch (_: Exception) {
        }
        serverSocket = null
        serverScope.cancel()
    }

    fun updateMemberSleepNow(userId: String, sleepStartMillis: Long): Boolean {
        val current = membersMap[userId] ?: return false
        if (roomStatus == "COMPLETED") return false
        membersMap[userId] = current.copy(
            status = "SLEEPING",
            sleepStartMillis = sleepStartMillis,
            postSleepScreenTimeSec = 0L,
            onTimeToday = false,
            updatedAtMillis = System.currentTimeMillis()
        )
        publishSnapshot()
        return true
    }

    fun updateMemberScreenTime(userId: String, postSleepScreenTimeSec: Long): Boolean {
        val current = membersMap[userId] ?: return false
        if (roomStatus == "COMPLETED") return false
        membersMap[userId] = current.copy(
            postSleepScreenTimeSec = postSleepScreenTimeSec.coerceIn(0L, 86400L),
            updatedAtMillis = System.currentTimeMillis()
        )
        publishSnapshot()
        return true
    }

    fun updateMemberWakeUp(
        userId: String,
        onTime: Boolean,
        snoozed: Boolean,
        wokeUpMillis: Long,
        currentStreak: Int,
        onTimeRate: Int
    ): Boolean {
        val current = membersMap[userId] ?: return false
        if (roomStatus == "COMPLETED") return false
        membersMap[userId] = current.copy(
            status = if (snoozed) "SNOOZED" else "AWAKE",
            wokeUpMillis = wokeUpMillis,
            onTimeToday = onTime && !snoozed,
            currentStreak = currentStreak,
            onTimeRate = onTimeRate,
            updatedAtMillis = System.currentTimeMillis()
        )
        publishSnapshot()
        return true
    }

    fun markCompleted() {
        roomStatus = "COMPLETED"
        publishSnapshot()
    }

    private fun bindAvailableSocket(preferred: Int): ServerSocket {
        return try {
            ServerSocket().apply {
                reuseAddress = true
                bind(InetSocketAddress(preferred))
            }
        } catch (_: Exception) {
            // Fallback to an ephemeral port if 8765 is occupied
            ServerSocket().apply {
                reuseAddress = true
                bind(InetSocketAddress(0))
            }
        }
    }

    private fun handleClientSocket(socket: Socket) {
        socket.use { client ->
            client.soTimeout = 5000
            try {
                val input = BufferedInputStream(client.getInputStream())
                val request = readHttpRequest(input) ?: return
                val (statusCode, statusText, bodyJson) = routeRequest(request)
                writeHttpResponse(client.getOutputStream(), statusCode, statusText, bodyJson)
            } catch (e: Exception) {
                Log.w(TAG, "Client request error: ${e.message}")
            }
        }
    }

    private data class HttpRequest(
        val method: String,
        val path: String,
        val body: String
    )

    private fun readHttpRequest(input: BufferedInputStream): HttpRequest? {
        val headerBuf = ByteArrayOutputStream()
        var matched = 0
        var b: Int
        while (input.read().also { b = it } != -1) {
            headerBuf.write(b)
            matched = when {
                matched == 0 && b == '\r'.code -> 1
                matched == 1 && b == '\n'.code -> 2
                matched == 2 && b == '\r'.code -> 3
                matched == 3 && b == '\n'.code -> 4
                else -> 0
            }
            if (matched == 4) break
            if (headerBuf.size() > 16384) return null
        }
        val headerStr = headerBuf.toString(StandardCharsets.UTF_8.name())
        val lines = headerStr.split("\r\n").filter { it.isNotBlank() }
        if (lines.isEmpty()) return null
        val parts = lines[0].split(" ")
        if (parts.size < 2) return null
        val method = parts[0].uppercase()
        val rawPath = parts[1].substringBefore("?")

        var contentLength = 0
        for (i in 1 until lines.size) {
            val colon = lines[i].indexOf(':')
            if (colon > 0) {
                val key = lines[i].substring(0, colon).trim().lowercase()
                if (key == "content-length") {
                    contentLength = lines[i].substring(colon + 1).trim().toIntOrNull() ?: 0
                }
            }
        }

        val bodyBytes = if (contentLength in 1..65536) {
            val arr = ByteArray(contentLength)
            var totalRead = 0
            while (totalRead < contentLength) {
                val n = input.read(arr, totalRead, contentLength - totalRead)
                if (n <= 0) break
                totalRead += n
            }
            arr.copyOf(totalRead)
        } else {
            ByteArray(0)
        }

        return HttpRequest(method, rawPath, String(bodyBytes, StandardCharsets.UTF_8))
    }

    private fun routeRequest(req: HttpRequest): Triple<Int, String, String> {
        return try {
            when {
                req.method == "GET" && req.path == "/api/health" -> {
                    val snap = buildSnapshot()
                    val json = JSONObject().apply {
                        put("ok", true)
                        put("roomId", snap.roomId)
                        put("title", snap.title)
                        put("roomType", snap.roomType)
                        put("hostDisplayName", snap.hostDisplayName)
                        put("memberCount", snap.memberCount)
                        put("maxCapacity", snap.maxCapacity)
                        put("status", snap.status)
                    }
                    Triple(200, "OK", json.toString())
                }

                req.method == "GET" && req.path == "/api/room" -> {
                    Triple(200, "OK", buildSnapshot().toJson().toString())
                }

                req.method == "POST" && req.path == "/api/join" -> {
                    handleJoin(JSONObject(req.body))
                }

                req.method == "POST" && req.path == "/api/sleep" -> {
                    handleSleep(JSONObject(req.body))
                }

                req.method == "POST" && req.path == "/api/screentime" -> {
                    handleScreenTime(JSONObject(req.body))
                }

                req.method == "POST" && req.path == "/api/wakeup" -> {
                    handleWakeUp(JSONObject(req.body))
                }

                req.method == "POST" && req.path == "/api/leave" -> {
                    handleLeave(JSONObject(req.body))
                }

                else -> {
                    Triple(404, "Not Found", errorJson("Unknown endpoint ${req.path}"))
                }
            }
        } catch (e: Exception) {
            Triple(400, "Bad Request", errorJson(e.message ?: "Malformed request payload"))
        }
    }

    private fun handleJoin(body: JSONObject): Triple<Int, String, String> {
        if (roomStatus == "COMPLETED") {
            return Triple(409, "Conflict", errorJson("This host room has already completed."))
        }
        val code = body.optString("inviteCode").trim().uppercase()
        if (code.isNotBlank() && code != config.inviteCode.uppercase()) {
            return Triple(403, "Forbidden", errorJson("Invalid room invite code."))
        }
        val userId = body.optString("userId").trim()
        if (userId.isBlank()) {
            return Triple(400, "Bad Request", errorJson("Missing userId."))
        }
        val displayName = body.optString("displayName", "Challenger").trim().ifBlank { "Challenger" }.take(40)
        val initials = body.optString("avatarInitials", "DC").trim().ifBlank { "DC" }.take(3)
        val sleepingNow = body.optBoolean("sleepingNow", false)
        val sleepStartMillis = body.optLong("sleepStartMillis", 0L).coerceAtLeast(0L)
        val currentStreak = body.optInt("currentStreak", 0).coerceIn(0, 10000)
        val onTimeRate = body.optInt("onTimeRate", 100).coerceIn(0, 100)

        synchronized(membersMap) {
            if (!membersMap.containsKey(userId) && membersMap.size >= config.maxCapacity) {
                return Triple(
                    409,
                    "Conflict",
                    errorJson("Room is full (max ${config.maxCapacity} competitors).")
                )
            }
            val existing = membersMap[userId]
            membersMap[userId] = HostMemberState(
                userId = userId,
                displayName = displayName,
                avatarInitials = initials,
                status = existing?.status ?: if (sleepingNow) "SLEEPING" else "READY",
                sleepStartMillis = existing?.sleepStartMillis ?: sleepStartMillis,
                wokeUpMillis = existing?.wokeUpMillis ?: 0L,
                onTimeToday = existing?.onTimeToday ?: false,
                currentStreak = currentStreak,
                onTimeRate = onTimeRate,
                isHost = userId == config.hostUserId,
                updatedAtMillis = System.currentTimeMillis()
            )
        }
        val snap = publishSnapshot()
        return Triple(200, "OK", snap.toJson().toString())
    }

    private fun handleSleep(body: JSONObject): Triple<Int, String, String> {
        val userId = body.optString("userId").trim()
        val sleepStart = body.optLong("sleepStartMillis", System.currentTimeMillis()).coerceAtLeast(0L)
        if (!updateMemberSleepNow(userId, sleepStart)) {
            return Triple(404, "Not Found", errorJson("Member not registered in host room or room completed."))
        }
        return Triple(200, "OK", buildSnapshot().toJson().toString())
    }

    private fun handleScreenTime(body: JSONObject): Triple<Int, String, String> {
        val userId = body.optString("userId").trim()
        val screenSec = body.optLong("postSleepScreenTimeSec", 0L).coerceIn(0L, 86400L)
        if (!updateMemberScreenTime(userId, screenSec)) {
            return Triple(404, "Not Found", errorJson("Member not registered in host room or room completed."))
        }
        return Triple(200, "OK", buildSnapshot().toJson().toString())
    }

    private fun handleWakeUp(body: JSONObject): Triple<Int, String, String> {
        val userId = body.optString("userId").trim()
        val onTime = body.optBoolean("onTime", true)
        val snoozed = body.optBoolean("snoozed", false)
        val wokeMillis = body.optLong("wokeUpMillis", System.currentTimeMillis()).coerceAtLeast(0L)
        val streak = body.optInt("currentStreak", 0).coerceIn(0, 10000)
        val rate = body.optInt("onTimeRate", 100).coerceIn(0, 100)
        if (!updateMemberWakeUp(userId, onTime, snoozed, wokeMillis, streak, rate)) {
            return Triple(404, "Not Found", errorJson("Member not registered in host room or room completed."))
        }
        return Triple(200, "OK", buildSnapshot().toJson().toString())
    }

    private fun handleLeave(body: JSONObject): Triple<Int, String, String> {
        val userId = body.optString("userId").trim()
        if (userId == config.hostUserId) {
            return Triple(400, "Bad Request", errorJson("Host cannot leave; stop the server instead."))
        }
        membersMap.remove(userId)
        val snap = publishSnapshot()
        return Triple(200, "OK", snap.toJson().toString())
    }

    private fun writeHttpResponse(out: OutputStream, code: Int, statusText: String, jsonBody: String) {
        val bytes = jsonBody.toByteArray(StandardCharsets.UTF_8)
        val headers = buildString {
            append("HTTP/1.1 $code $statusText\r\n")
            append("Content-Type: application/json; charset=utf-8\r\n")
            append("Content-Length: ${bytes.size}\r\n")
            append("Connection: close\r\n")
            append("\r\n")
        }
        out.write(headers.toByteArray(StandardCharsets.UTF_8))
        out.write(bytes)
        out.flush()
    }

    private fun errorJson(message: String): String =
        JSONObject().apply { put("error", message) }.toString()

    private fun publishSnapshot(): HostRoomSnapshot {
        val snap = buildSnapshot()
        _snapshot.value = snap
        return snap
    }

    private fun buildSnapshot(): HostRoomSnapshot {
        val sortedMembers = membersMap.values.sortedWith(
            compareBy<HostMemberState> { statusRank(it.status) }
                .thenByDescending { it.isHost }
                .thenByDescending { it.currentStreak }
        )
        return HostRoomSnapshot(
            roomId = config.roomId,
            title = config.title,
            description = config.description,
            roomType = config.roomType,
            inviteCode = config.inviteCode,
            hostUserId = config.hostUserId,
            hostDisplayName = config.hostDisplayName,
            hostAddress = hostIp,
            port = boundPort,
            targetHour = config.targetHour,
            targetMinute = config.targetMinute,
            graceMinutes = config.graceMinutes,
            maxCapacity = config.maxCapacity,
            status = roomStatus,
            members = sortedMembers
        )
    }

    private fun statusRank(status: String): Int = when (status) {
        "AWAKE" -> 0
        "SLEEPING" -> 1
        "READY" -> 2
        "SNOOZED" -> 3
        else -> 4
    }

    companion object {
        private const val TAG = "LocalHostRoomServer"
        const val DEFAULT_PORT = 8765
    }
}
