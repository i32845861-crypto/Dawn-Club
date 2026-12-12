package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Locale
import kotlin.random.Random

class DawnClubRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    // --- REALTIME SNAPSHOT OBSERVERS (100% aligned with firestore.rules) ---

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Session mismatch observing profile" }
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .catch { error ->
                    logStreamErrorIfActive(error, uid, OperationType.GET, path)
                    throw error
                }
        )
    }

    fun observeAlarms(userId: String): Flow<List<AlarmItem>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Session mismatch observing alarms" }
        val path = "users/$uid/alarms"
        emitAll(
            db.collection("users").document(uid).collection("alarms")
                .snapshots()
                .map { snap ->
                    snap.toObjects(AlarmItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(compareBy<AlarmItem> { it.hour }.thenBy { it.minute })
                }
                .catch { error ->
                    logStreamErrorIfActive(error, uid, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeSleepLogs(userId: String): Flow<List<SleepLog>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Session mismatch observing sleep logs" }
        val path = "users/$uid/sleepLogs"
        emitAll(
            db.collection("users").document(uid).collection("sleepLogs")
                .snapshots()
                .map { snap ->
                    snap.toObjects(SleepLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.actualWakeMillis }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, uid, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeGlobalLeaderboard(): Flow<List<LeaderboardEntry>> = flow {
        val uid = requireUserId()
        val path = "leaderboard"
        emitAll(
            db.collection("leaderboard")
                .whereEqualTo("publicVisible", true)
                .snapshots()
                .map { snap ->
                    snap.toObjects(LeaderboardEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(
                            compareByDescending<LeaderboardEntry> { it.consistencyScore }
                                .thenByDescending { it.currentStreak }
                                .thenByDescending { it.onTimeRate }
                        )
                }
                .catch { error ->
                    logStreamErrorIfActive(error, uid, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeMyLeaderboardEntry(userId: String): Flow<LeaderboardEntry?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Session mismatch observing own leaderboard entry" }
        val path = "leaderboard/$uid"
        emitAll(
            db.collection("leaderboard").document(uid)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(LeaderboardEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .catch { error ->
                    logStreamErrorIfActive(error, uid, OperationType.GET, path)
                    throw error
                }
        )
    }

    fun observeMyRooms(userId: String): Flow<List<ChallengeRoom>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Session mismatch observing rooms" }
        val path = "rooms"
        emitAll(
            db.collection("rooms")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ChallengeRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt?.seconds ?: 0L }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, uid, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeOpenChallenges(): Flow<List<ChallengeRoom>> = flow {
        val uid = requireUserId()
        val path = "rooms"
        emitAll(
            db.collection("rooms")
                .whereEqualTo("openToJoin", true)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ChallengeRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { it.status == "ACTIVE" }
                        .sortedByDescending { it.memberCount }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, uid, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeRoomMembers(roomId: String): Flow<List<RoomMemberProgress>> = flow {
        val uid = requireUserId()
        val path = "rooms/$roomId/members"
        emitAll(
            db.collection("rooms").document(roomId).collection("members")
                .whereEqualTo("visibleToRoom", true)
                .snapshots()
                .map { snap ->
                    snap.toObjects(RoomMemberProgress::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(
                            compareBy<RoomMemberProgress> { statusSortOrder(it.status) }
                                .thenByDescending { it.currentStreak }
                        )
                }
                .catch { error ->
                    logStreamErrorIfActive(error, uid, OperationType.LIST, path)
                    throw error
                }
        )
    }

    private fun statusSortOrder(status: String): Int = when (status) {
        "AWAKE" -> 0
        "SLEEPING" -> 1
        "READY" -> 2
        "SNOOZED" -> 3
        else -> 4
    }

    private fun logStreamErrorIfActive(
        error: Throwable,
        uid: String,
        op: OperationType,
        path: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
    }

    // --- BOOTSTRAP PROFILE & LEADERBOARD ENTRY ---

    suspend fun ensureUserInitialized(rawDisplayName: String?): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val safeName = rawDisplayName?.trim().orEmpty()
                .ifBlank { "Early Riser" }
                .take(40)
            val initials = TimeFormatters.initialsFromName(safeName)

            val userRef = db.collection("users").document(uid)
            docPath = userRef.path
            val userSnap = userRef.get().await()
            if (!userSnap.exists()) {
                val profilePayload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "avatarInitials" to initials,
                    "bedtimeHour" to 22L,
                    "bedtimeMinute" to 30L,
                    "wakeHour" to 6L,
                    "wakeMinute" to 30L,
                    "sleepingNow" to false,
                    "lastSleepStartMillis" to 0L,
                    "lastWakeUpMillis" to 0L,
                    "currentStreak" to 0L,
                    "bestStreak" to 0L,
                    "totalWakeAttempts" to 0L,
                    "onTimeWakeCount" to 0L,
                    "consistencyScore" to 0L,
                    "preferredToneName" to "Solar Rise",
                    "postSleepScreenTimeSec" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                userRef.set(profilePayload).await()
            }

            val lbRef = db.collection("leaderboard").document(uid)
            docPath = lbRef.path
            val lbSnap = lbRef.get().await()
            if (!lbSnap.exists()) {
                val lbPayload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "avatarInitials" to initials,
                    "publicVisible" to true,
                    "currentStreak" to 0L,
                    "bestStreak" to 0L,
                    "onTimeRate" to 100L,
                    "onTimeWakeCount" to 0L,
                    "totalWakeAttempts" to 0L,
                    "consistencyScore" to 0L,
                    "lastStatus" to "READY",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                lbRef.set(lbPayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    // --- ALARMS CRUD ---

    suspend fun saveAlarm(
        existingAlarmId: String?,
        label: String,
        hour: Int,
        minute: Int,
        enabled: Boolean,
        repeatDays: List<Int>,
        soundType: String,
        soundName: String,
        soundUri: String,
        vibrate: Boolean,
        linkedRoomId: String
    ): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/alarms"
        return try {
            val uid = requireUserId()
            val cleanLabel = label.trim().take(60)
            val cleanHour = hour.coerceIn(0, 23).toLong()
            val cleanMinute = minute.coerceIn(0, 59).toLong()
            val cleanDays = repeatDays.map { it.coerceIn(1, 7).toLong() }.distinct().sorted().take(7)
            val cleanSoundType = if (soundType in setOf("BUILTIN", "SYSTEM", "CUSTOM_MP3")) soundType else "BUILTIN"
            val cleanSoundName = soundName.trim().ifBlank { "Solar Rise" }.take(100)
            val cleanSoundUri = soundUri.trim().take(500)
            val cleanRoomId = linkedRoomId.trim().take(128)

            val alarmsCol = db.collection("users").document(uid).collection("alarms")
            val docRef = if (existingAlarmId.isNullOrBlank()) alarmsCol.document() else alarmsCol.document(existingAlarmId)
            docPath = docRef.path

            if (existingAlarmId.isNullOrBlank()) {
                val createPayload = mapOf(
                    "userId" to uid,
                    "label" to cleanLabel,
                    "hour" to cleanHour,
                    "minute" to cleanMinute,
                    "enabled" to enabled,
                    "repeatDays" to cleanDays,
                    "soundType" to cleanSoundType,
                    "soundName" to cleanSoundName,
                    "soundUri" to cleanSoundUri,
                    "vibrate" to vibrate,
                    "linkedRoomId" to cleanRoomId,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(createPayload).await()
            } else {
                val updatePayload = mapOf(
                    "label" to cleanLabel,
                    "hour" to cleanHour,
                    "minute" to cleanMinute,
                    "enabled" to enabled,
                    "repeatDays" to cleanDays,
                    "soundType" to cleanSoundType,
                    "soundName" to cleanSoundName,
                    "soundUri" to cleanSoundUri,
                    "vibrate" to vibrate,
                    "linkedRoomId" to cleanRoomId,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updatePayload).await()
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleAlarm(alarmId: String, enabled: Boolean): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/alarms/$alarmId"
        return try {
            val uid = requireUserId()
            require(alarmId.isNotBlank()) { "Alarm ID must not be blank" }
            val ref = db.collection("users").document(uid).collection("alarms").document(alarmId)
            docPath = ref.path
            ref.update(
                mapOf(
                    "enabled" to enabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteAlarm(alarmId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/alarms/$alarmId"
        return try {
            val uid = requireUserId()
            require(alarmId.isNotBlank()) { "Alarm ID must not be blank" }
            val ref = db.collection("users").document(uid).collection("alarms").document(alarmId)
            docPath = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- SLEEP NOW & WAKE-UP CHECK-IN (BROADCASTS TO ALL ROOMS & LEADERBOARD) ---

    suspend fun pressSleepNow(activeRooms: List<ChallengeRoom>): Result<Long> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val nowMillis = System.currentTimeMillis()
            val batch = db.batch()

            val userRef = db.collection("users").document(uid)
            docPath = userRef.path
            batch.update(
                userRef,
                mapOf(
                    "sleepingNow" to true,
                    "lastSleepStartMillis" to nowMillis,
                    "postSleepScreenTimeSec" to 0L,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            val lbRef = db.collection("leaderboard").document(uid)
            batch.update(
                lbRef,
                mapOf(
                    "lastStatus" to "SLEEPING",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            activeRooms.filter { it.status == "ACTIVE" && uid in it.memberUids }.forEach { room ->
                val memberRef = db.collection("rooms").document(room.id).collection("members").document(uid)
                batch.update(
                    memberRef,
                    mapOf(
                        "status" to "SLEEPING",
                        "sleepStartMillis" to nowMillis,
                        "onTimeToday" to false,
                        "postSleepScreenTimeSec" to 0L,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            batch.commit().await()
            Result.success(nowMillis)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun syncPostSleepScreenTime(
        seconds: Long,
        activeRooms: List<ChallengeRoom>
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val clampedSec = seconds.coerceIn(0L, 86400L)
            val batch = db.batch()
            val userRef = db.collection("users").document(uid)
            docPath = userRef.path
            batch.update(
                userRef,
                mapOf(
                    "postSleepScreenTimeSec" to clampedSec,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            activeRooms.filter { it.status == "ACTIVE" && uid in it.memberUids }.forEach { room ->
                val memberRef = db.collection("rooms").document(room.id).collection("members").document(uid)
                batch.update(
                    memberRef,
                    mapOf(
                        "postSleepScreenTimeSec" to clampedSec,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun recordWakeUpCheckIn(
        profile: UserProfile,
        onTime: Boolean,
        snoozed: Boolean,
        targetWakeMillis: Long,
        activeRooms: List<ChallengeRoom>,
        primaryRoomId: String = "",
        postSleepScreenTimeSec: Long = 0L
    ): Result<UserProfile> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val nowMillis = System.currentTimeMillis()
            val sleepStart = profile.lastSleepStartMillis
            val durationMinutes = if (sleepStart > 0L && nowMillis > sleepStart) {
                ((nowMillis - sleepStart) / 60_000L).coerceIn(1L, 1440L)
            } else {
                450L // Default 7h 30m if Sleep Now wasn't pressed beforehand
            }

            val newTotal = (profile.totalWakeAttempts + 1L).coerceAtMost(100000L)
            val newOnTimeCount = (profile.onTimeWakeCount + if (onTime && !snoozed) 1L else 0L).coerceAtMost(newTotal)
            val newStreak = if (onTime && !snoozed) (profile.currentStreak + 1L).coerceAtMost(10000L) else 0L
            val newBestStreak = maxOf(profile.bestStreak, newStreak).coerceAtMost(10000L)
            val newOnTimeRate = ((newOnTimeCount * 100L) / newTotal).coerceIn(0L, 100L)
            val newScore = TimeFormatters.computeConsistencyScore(newStreak, newOnTimeRate, newOnTimeCount)
            val memberStatus = if (snoozed) "SNOOZED" else "AWAKE"

            val batch = db.batch()
            val userRef = db.collection("users").document(uid)
            docPath = userRef.path
            val clampedScreenSec = postSleepScreenTimeSec.coerceIn(0L, 86400L)
            batch.update(
                userRef,
                mapOf(
                    "sleepingNow" to false,
                    "lastWakeUpMillis" to nowMillis,
                    "currentStreak" to newStreak,
                    "bestStreak" to newBestStreak,
                    "totalWakeAttempts" to newTotal,
                    "onTimeWakeCount" to newOnTimeCount,
                    "consistencyScore" to newScore,
                    "postSleepScreenTimeSec" to clampedScreenSec,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            val lbRef = db.collection("leaderboard").document(uid)
            batch.update(
                lbRef,
                mapOf(
                    "currentStreak" to newStreak,
                    "bestStreak" to newBestStreak,
                    "onTimeRate" to newOnTimeRate,
                    "onTimeWakeCount" to newOnTimeCount,
                    "totalWakeAttempts" to newTotal,
                    "consistencyScore" to newScore,
                    "lastStatus" to memberStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            val logRef = db.collection("users").document(uid).collection("sleepLogs").document()
            batch.set(
                logRef,
                mapOf(
                    "userId" to uid,
                    "dateKey" to TimeFormatters.todayDateKey(),
                    "sleepStartMillis" to sleepStart.coerceAtLeast(0L),
                    "targetWakeMillis" to targetWakeMillis.coerceAtLeast(0L),
                    "actualWakeMillis" to nowMillis,
                    "sleepDurationMinutes" to durationMinutes,
                    "onTime" to (onTime && !snoozed),
                    "roomId" to primaryRoomId.take(128),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            activeRooms.filter { it.status == "ACTIVE" && uid in it.memberUids }.forEach { room ->
                val memberRef = db.collection("rooms").document(room.id).collection("members").document(uid)
                batch.update(
                    memberRef,
                    mapOf(
                        "status" to memberStatus,
                        "wokeUpMillis" to nowMillis,
                        "onTimeToday" to (onTime && !snoozed),
                        "currentStreak" to newStreak,
                        "onTimeRate" to newOnTimeRate,
                        "postSleepScreenTimeSec" to clampedScreenSec,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                if (!snoozed) {
                    val roomRef = db.collection("rooms").document(room.id)
                    val nextWokeCount = (room.wokeUpCount + 1L).coerceAtMost(room.memberCount)
                    batch.update(
                        roomRef,
                        mapOf(
                            "wokeUpCount" to nextWokeCount,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }

            batch.commit().await()

            val updatedProfile = profile.copy(
                sleepingNow = false,
                lastWakeUpMillis = nowMillis,
                currentStreak = newStreak,
                bestStreak = newBestStreak,
                totalWakeAttempts = newTotal,
                onTimeWakeCount = newOnTimeCount,
                consistencyScore = newScore,
                postSleepScreenTimeSec = clampedScreenSec
            )
            Result.success(updatedProfile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updatePreferredToneName(toneName: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid)
            docPath = ref.path
            ref.update(
                mapOf(
                    "preferredToneName" to toneName.trim().take(100),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateProfileSettings(
        displayName: String,
        avatarInitials: String,
        bedtimeHour: Int,
        bedtimeMinute: Int,
        wakeHour: Int,
        wakeMinute: Int,
        activeRooms: List<ChallengeRoom>
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val cleanName = displayName.trim().ifBlank { "Early Riser" }.take(40)
            val cleanInitials = avatarInitials.trim()
                .uppercase(Locale.US)
                .filter { it.isLetterOrDigit() }
                .take(3)
                .ifBlank { TimeFormatters.initialsFromName(cleanName) }
            val cleanBedHour = bedtimeHour.coerceIn(0, 23).toLong()
            val cleanBedMinute = bedtimeMinute.coerceIn(0, 59).toLong()
            val cleanWakeHour = wakeHour.coerceIn(0, 23).toLong()
            val cleanWakeMinute = wakeMinute.coerceIn(0, 59).toLong()

            val batch = db.batch()
            val userRef = db.collection("users").document(uid)
            docPath = userRef.path
            batch.update(
                userRef,
                mapOf(
                    "displayName" to cleanName,
                    "avatarInitials" to cleanInitials,
                    "bedtimeHour" to cleanBedHour,
                    "bedtimeMinute" to cleanBedMinute,
                    "wakeHour" to cleanWakeHour,
                    "wakeMinute" to cleanWakeMinute,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            val lbRef = db.collection("leaderboard").document(uid)
            batch.update(
                lbRef,
                mapOf(
                    "displayName" to cleanName,
                    "avatarInitials" to cleanInitials,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            activeRooms.filter { it.status == "ACTIVE" && uid in it.memberUids }.forEach { room ->
                val memberRef = db.collection("rooms").document(room.id).collection("members").document(uid)
                batch.update(
                    memberRef,
                    mapOf(
                        "displayName" to cleanName,
                        "avatarInitials" to cleanInitials,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateLeaderboardVisibility(publicVisible: Boolean): Result<Unit> {
        var docPath = "leaderboard/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val lbRef = db.collection("leaderboard").document(uid)
            docPath = lbRef.path
            lbRef.update(
                mapOf(
                    "publicVisible" to publicVisible,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    // --- MULTIPLAYER CHALLENGE ROOMS & WAKE-UP DUELS ---

    suspend fun createChallengeRoom(
        profile: UserProfile,
        title: String,
        description: String,
        roomType: String,
        targetHour: Int,
        targetMinute: Int,
        graceMinutes: Int,
        openToJoin: Boolean
    ): Result<ChallengeRoom> {
        var docPath = "rooms"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().ifBlank {
                if (roomType == "DUEL") "Morning Wake-Up Duel" else "Sunrise Challenge"
            }.let { if (it.length < 2) "$it Club" else it }.take(60)
            val cleanDesc = description.trim().take(180)
            val cleanRoomType = if (roomType == "DUEL") "DUEL" else "CHALLENGE"
            val cleanHour = targetHour.coerceIn(0, 23).toLong()
            val cleanMinute = targetMinute.coerceIn(0, 59).toLong()
            val cleanGrace = graceMinutes.coerceIn(1, 30).toLong()
            val inviteCode = generateInviteCode(cleanRoomType)

            val roomRef = db.collection("rooms").document()
            docPath = roomRef.path
            val memberRef = roomRef.collection("members").document(uid)

            val roomPayload = mapOf(
                "creatorId" to uid,
                "creatorName" to profile.displayName.take(40).ifBlank { "Early Riser" },
                "title" to cleanTitle,
                "description" to cleanDesc,
                "roomType" to cleanRoomType,
                "inviteCode" to inviteCode,
                "targetHour" to cleanHour,
                "targetMinute" to cleanMinute,
                "graceMinutes" to cleanGrace,
                "status" to "ACTIVE",
                "openToJoin" to openToJoin,
                "memberUids" to listOf(uid),
                "memberCount" to 1L,
                "wokeUpCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            val memberPayload = mapOf(
                "userId" to uid,
                "roomId" to roomRef.id,
                "displayName" to profile.displayName.take(40).ifBlank { "Early Riser" },
                "avatarInitials" to profile.avatarInitials.take(3).ifBlank { "ER" },
                "status" to if (profile.sleepingNow) "SLEEPING" else "READY",
                "sleepStartMillis" to profile.lastSleepStartMillis.coerceAtLeast(0L),
                "wokeUpMillis" to profile.lastWakeUpMillis.coerceAtLeast(0L),
                "onTimeToday" to false,
                "currentStreak" to profile.currentStreak.coerceIn(0L, 10000L),
                "onTimeRate" to profile.onTimeRatePercent.toLong().coerceIn(0L, 100L),
                "visibleToRoom" to true,
                "postSleepScreenTimeSec" to profile.postSleepScreenTimeSec.coerceIn(0L, 86400L),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            // Atomic batch so getAfter/existsAfter parent gate validates cleanly
            val batch = db.batch()
            batch.set(roomRef, roomPayload)
            batch.set(memberRef, memberPayload)
            batch.commit().await()

            Result.success(
                ChallengeRoom(
                    id = roomRef.id,
                    creatorId = uid,
                    creatorName = profile.displayName,
                    title = cleanTitle,
                    description = cleanDesc,
                    roomType = cleanRoomType,
                    inviteCode = inviteCode,
                    targetHour = cleanHour,
                    targetMinute = cleanMinute,
                    graceMinutes = cleanGrace,
                    status = "ACTIVE",
                    openToJoin = openToJoin,
                    memberUids = listOf(uid),
                    memberCount = 1L,
                    wokeUpCount = 0L
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun joinRoom(room: ChallengeRoom, profile: UserProfile): Result<ChallengeRoom> {
        var docPath = "rooms/${room.id}"
        return try {
            val uid = requireUserId()
            if (uid in room.memberUids) return Result.success(room)
            val maxMembers = if (room.roomType == "DUEL") 2 else 50
            if (room.memberUids.size >= maxMembers) {
                return Result.failure(IllegalStateException("This ${if (room.roomType == "DUEL") "wake-up duel" else "challenge room"} is already full."))
            }
            if (!room.openToJoin || room.status != "ACTIVE") {
                return Result.failure(IllegalStateException("This challenge is no longer accepting new challengers."))
            }

            val updatedMembers = room.memberUids + uid
            val remainOpen = if (room.roomType == "DUEL") updatedMembers.size < 2 else updatedMembers.size < 50
            val roomRef = db.collection("rooms").document(room.id)
            docPath = roomRef.path
            val memberRef = roomRef.collection("members").document(uid)

            val batch = db.batch()
            batch.update(
                roomRef,
                mapOf(
                    "memberUids" to updatedMembers,
                    "memberCount" to updatedMembers.size.toLong(),
                    "openToJoin" to remainOpen,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                memberRef,
                mapOf(
                    "userId" to uid,
                    "roomId" to room.id,
                    "displayName" to profile.displayName.take(40).ifBlank { "Early Riser" },
                    "avatarInitials" to profile.avatarInitials.take(3).ifBlank { "ER" },
                    "status" to if (profile.sleepingNow) "SLEEPING" else "READY",
                    "sleepStartMillis" to profile.lastSleepStartMillis.coerceAtLeast(0L),
                    "wokeUpMillis" to profile.lastWakeUpMillis.coerceAtLeast(0L),
                    "onTimeToday" to false,
                    "currentStreak" to profile.currentStreak.coerceIn(0L, 10000L),
                    "onTimeRate" to profile.onTimeRatePercent.toLong().coerceIn(0L, 100L),
                    "visibleToRoom" to true,
                    "postSleepScreenTimeSec" to profile.postSleepScreenTimeSec.coerceIn(0L, 86400L),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(room.copy(memberUids = updatedMembers, memberCount = updatedMembers.size.toLong(), openToJoin = remainOpen))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun joinRoomByCode(code: String, profile: UserProfile): Result<ChallengeRoom> {
        val cleanCode = code.trim().uppercase(Locale.US).replace(Regex("[^A-Z0-9]"), "")
        if (cleanCode.length < 4) {
            return Result.failure(IllegalArgumentException("Enter a valid invite code (at least 4 characters)."))
        }
        return try {
            requireUserId()
            val querySnap = db.collection("rooms")
                .whereEqualTo("openToJoin", true)
                .whereEqualTo("inviteCode", cleanCode)
                .get()
                .await()
            val targetRoom = querySnap.toObjects(ChallengeRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .firstOrNull { it.status == "ACTIVE" }
                ?: return Result.failure(IllegalStateException("No open room or duel found with code $cleanCode."))
            joinRoom(targetRoom, profile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "rooms")
            Result.failure(e)
        }
    }

    suspend fun leaveRoom(room: ChallengeRoom): Result<Unit> {
        val docPath = "rooms/${room.id}"
        return try {
            val uid = requireUserId()
            if (room.creatorId == uid) {
                return Result.failure(IllegalStateException("Creators can complete or delete a room instead of leaving."))
            }
            val updatedMembers = room.memberUids.filterNot { it == uid }
            val roomRef = db.collection("rooms").document(room.id)
            val memberRef = roomRef.collection("members").document(uid)
            val batch = db.batch()
            batch.update(
                roomRef,
                mapOf(
                    "memberUids" to updatedMembers,
                    "memberCount" to updatedMembers.size.toLong(),
                    "openToJoin" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.delete(memberRef)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun completeRoom(room: ChallengeRoom): Result<Unit> {
        val docPath = "rooms/${room.id}"
        return try {
            val uid = requireUserId()
            check(room.creatorId == uid) { "Only the creator can complete this room." }
            db.collection("rooms").document(room.id).update(
                mapOf(
                    "status" to "COMPLETED",
                    "openToJoin" to false,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    private fun generateInviteCode(roomType: String): String {
        val prefix = if (roomType == "DUEL") "DUEL" else "DAWN"
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val suffix = (1..4).map { chars[Random.nextInt(chars.length)] }.joinToString("")
        return "$prefix$suffix"
    }
}
