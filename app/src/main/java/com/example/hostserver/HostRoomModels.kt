package com.example.hostserver

import org.json.JSONArray
import org.json.JSONObject
import java.net.Inet4Address
import java.net.NetworkInterface

data class HostRoomConfig(
    val roomId: String,
    val title: String,
    val description: String,
    val roomType: String, // "CHALLENGE" (max 50) or "DUEL" (max 2)
    val inviteCode: String,
    val hostUserId: String,
    val hostDisplayName: String,
    val targetHour: Int,
    val targetMinute: Int,
    val graceMinutes: Int = 10,
    val maxCapacity: Int = if (roomType == "DUEL") 2 else 50
)

data class HostMemberState(
    val userId: String,
    val displayName: String,
    val avatarInitials: String,
    val status: String, // READY, SLEEPING, AWAKE, SNOOZED
    val sleepStartMillis: Long,
    val wokeUpMillis: Long,
    val onTimeToday: Boolean,
    val currentStreak: Int,
    val onTimeRate: Int,
    val isHost: Boolean,
    val updatedAtMillis: Long,
    val postSleepScreenTimeSec: Long = 0L
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("userId", userId)
        put("displayName", displayName)
        put("avatarInitials", avatarInitials)
        put("status", status)
        put("sleepStartMillis", sleepStartMillis)
        put("wokeUpMillis", wokeUpMillis)
        put("onTimeToday", onTimeToday)
        put("currentStreak", currentStreak)
        put("onTimeRate", onTimeRate)
        put("isHost", isHost)
        put("updatedAtMillis", updatedAtMillis)
        put("postSleepScreenTimeSec", postSleepScreenTimeSec)
    }

    companion object {
        fun fromJson(obj: JSONObject): HostMemberState = HostMemberState(
            userId = obj.optString("userId"),
            displayName = obj.optString("displayName", "Challenger"),
            avatarInitials = obj.optString("avatarInitials", "DC"),
            status = obj.optString("status", "READY"),
            sleepStartMillis = obj.optLong("sleepStartMillis", 0L),
            wokeUpMillis = obj.optLong("wokeUpMillis", 0L),
            onTimeToday = obj.optBoolean("onTimeToday", false),
            currentStreak = obj.optInt("currentStreak", 0),
            onTimeRate = obj.optInt("onTimeRate", 100),
            isHost = obj.optBoolean("isHost", false),
            updatedAtMillis = obj.optLong("updatedAtMillis", 0L),
            postSleepScreenTimeSec = obj.optLong("postSleepScreenTimeSec", 0L)
        )
    }
}

data class HostRoomSnapshot(
    val roomId: String,
    val title: String,
    val description: String,
    val roomType: String,
    val inviteCode: String,
    val hostUserId: String,
    val hostDisplayName: String,
    val hostAddress: String,
    val port: Int,
    val targetHour: Int,
    val targetMinute: Int,
    val graceMinutes: Int,
    val maxCapacity: Int,
    val status: String, // ACTIVE or COMPLETED
    val members: List<HostMemberState>
) {
    val memberCount: Int get() = members.size
    val wokeUpCount: Int get() = members.count { it.status == "AWAKE" }
    val sleepingCount: Int get() = members.count { it.status == "SLEEPING" }

    fun toJson(): JSONObject = JSONObject().apply {
        put("roomId", roomId)
        put("title", title)
        put("description", description)
        put("roomType", roomType)
        put("inviteCode", inviteCode)
        put("hostUserId", hostUserId)
        put("hostDisplayName", hostDisplayName)
        put("hostAddress", hostAddress)
        put("port", port)
        put("targetHour", targetHour)
        put("targetMinute", targetMinute)
        put("graceMinutes", graceMinutes)
        put("maxCapacity", maxCapacity)
        put("status", status)
        put("memberCount", memberCount)
        put("wokeUpCount", wokeUpCount)
        val arr = JSONArray()
        members.forEach { arr.put(it.toJson()) }
        put("members", arr)
    }

    companion object {
        fun fromJson(obj: JSONObject, fallbackAddress: String = "", fallbackPort: Int = 8765): HostRoomSnapshot {
            val membersArr = obj.optJSONArray("members") ?: JSONArray()
            val members = buildList {
                for (i in 0 until membersArr.length()) {
                    add(HostMemberState.fromJson(membersArr.getJSONObject(i)))
                }
            }
            return HostRoomSnapshot(
                roomId = obj.optString("roomId"),
                title = obj.optString("title", "Host Room"),
                description = obj.optString("description"),
                roomType = obj.optString("roomType", "CHALLENGE"),
                inviteCode = obj.optString("inviteCode"),
                hostUserId = obj.optString("hostUserId"),
                hostDisplayName = obj.optString("hostDisplayName", "Host"),
                hostAddress = obj.optString("hostAddress").ifBlank { fallbackAddress },
                port = obj.optInt("port", fallbackPort),
                targetHour = obj.optInt("targetHour", 6),
                targetMinute = obj.optInt("targetMinute", 30),
                graceMinutes = obj.optInt("graceMinutes", 10),
                maxCapacity = obj.optInt("maxCapacity", 50),
                status = obj.optString("status", "ACTIVE"),
                members = members
            )
        }
    }
}

data class DiscoveredHostServer(
    val serviceName: String,
    val hostIp: String,
    val port: Int,
    val title: String = serviceName,
    val memberCount: Int? = null,
    val maxCapacity: Int? = null,
    val roomType: String? = null
) {
    val endpoint: String get() = "$hostIp:$port"
}

object HostNetworkUtils {
    /**
     * Resolves the device's active non-loopback IPv4 address (preferring wlan/Wi-Fi interfaces)
     * so other devices on the local network can connect directly to this host server.
     */
    fun getLocalIpv4Address(): String {
        return try {
            val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            val candidates = mutableListOf<Pair<Int, String>>()
            for (iface in interfaces) {
                if (!iface.isUp || iface.isLoopback) continue
                val name = iface.name.lowercase()
                val priority = when {
                    name.startsWith("wlan") || name.startsWith("wifi") -> 0
                    name.startsWith("eth") || name.startsWith("ap") || name.startsWith("swlan") -> 1
                    else -> 2
                }
                for (addr in iface.inetAddresses.toList()) {
                    if (!addr.isLoopbackAddress && addr is Inet4Address) {
                        val ip = addr.hostAddress ?: continue
                        if (!ip.startsWith("169.254.")) {
                            candidates.add(priority to ip)
                        }
                    }
                }
            }
            candidates.minByOrNull { it.first }?.second ?: "127.0.0.1"
        } catch (_: Exception) {
            "127.0.0.1"
        }
    }
}
