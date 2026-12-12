package com.example.viewmodel

import android.app.Application
import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.alarm.ActiveAlarmEvent
import com.example.alarm.AlarmPlaybackService
import com.example.alarm.AlarmScheduler
import com.example.alarm.AlarmToneOption
import com.example.alarm.PostSleepScreenStats
import com.example.alarm.ScheduledAlarmSpec
import com.example.alarm.SleepScreenTimeTracker
import com.example.alarm.SoundLibraryManager
import com.example.alarm.SoundType
import com.example.alarm.TonePreviewPlayer
import com.example.data.AlarmItem
import com.example.data.ChallengeRoom
import com.example.data.DawnClubRepository
import com.example.data.LeaderboardEntry
import com.example.data.RoomMemberProgress
import com.example.data.SleepLog
import com.example.data.TimeFormatters
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.hostserver.DiscoveredHostServer
import com.example.hostserver.HostRoomConfig
import com.example.hostserver.HostRoomSnapshot
import com.example.hostserver.HostServerClient
import com.example.hostserver.HostServerDiscoveryManager
import com.example.hostserver.HostServerForegroundService
import com.example.share.MorningVictorySummary
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.random.Random

enum class LeaderboardSort {
    CONSISTENCY,
    STREAK,
    ON_TIME_RATE
}

class DawnClubViewModel(
    private val appContext: Context,
    private val repository: DawnClubRepository,
    private val alarmScheduler: AlarmScheduler,
    private val soundLibraryManager: SoundLibraryManager,
    private val tonePreviewPlayer: TonePreviewPlayer,
    private val hostServerClient: HostServerClient,
    private val hostDiscoveryManager: HostServerDiscoveryManager,
    private val sleepScreenTimeTracker: SleepScreenTimeTracker,
    val currentUserId: String
) : ViewModel() {

    private val _selectedRoomId = MutableStateFlow<String?>(null)
    val selectedRoomId: StateFlow<String?> = _selectedRoomId.asStateFlow()

    private val _leaderboardSort = MutableStateFlow(LeaderboardSort.CONSISTENCY)
    val leaderboardSort: StateFlow<LeaderboardSort> = _leaderboardSort.asStateFlow()

    private val _bannerMessage = MutableStateFlow<String?>(null)
    val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

    private val _victoryDialogSummary = MutableStateFlow<MorningVictorySummary?>(null)
    val victoryDialogSummary: StateFlow<MorningVictorySummary?> = _victoryDialogSummary.asStateFlow()

    private val _builtInTones = MutableStateFlow<List<AlarmToneOption>>(emptyList())
    private val _systemTones = MutableStateFlow<List<AlarmToneOption>>(emptyList())

    val customMp3Tones: StateFlow<List<AlarmToneOption>> = soundLibraryManager.customTonesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val defaultToneId: StateFlow<String> = soundLibraryManager.defaultToneIdFlow
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            SoundLibraryManager.BUILTIN_SOLAR_RISE_ID
        )

    val allAvailableTones: StateFlow<List<AlarmToneOption>> = combine(
        customMp3Tones,
        _builtInTones,
        _systemTones
    ) { custom, builtIn, system ->
        custom + builtIn + system
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val playingToneId: StateFlow<String?> = tonePreviewPlayer.playingToneId
    val activeRingingAlarm: StateFlow<ActiveAlarmEvent?> = AlarmPlaybackService.activeAlarm

    // Post-Sleep Screen Time Telemetry
    val postSleepScreenStats: StateFlow<PostSleepScreenStats> = sleepScreenTimeTracker.stats

    // Embedded Host-Device Room Server & LAN Client State
    val isHostingServer: StateFlow<Boolean> = HostServerForegroundService.isHosting
    val hostedRoomSnapshot: StateFlow<HostRoomSnapshot?> = HostServerForegroundService.hostedRoomSnapshot
    val discoveredHostServers: StateFlow<List<DiscoveredHostServer>> = hostDiscoveryManager.discoveredHosts
    val isScanningLan: StateFlow<Boolean> = hostDiscoveryManager.isScanning

    private val _connectedHostRoomSnapshot = MutableStateFlow<HostRoomSnapshot?>(null)
    val activeHostRoomSnapshot: StateFlow<HostRoomSnapshot?> = combine(
        hostedRoomSnapshot,
        _connectedHostRoomSnapshot
    ) { hosted, connected ->
        hosted ?: connected
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    private val _viewingHostRoom = MutableStateFlow(false)
    val viewingHostRoom: StateFlow<Boolean> = _viewingHostRoom.asStateFlow()

    private var remoteHostPollingJob: Job? = null
    private var connectedRemoteHostIp: String? = null
    private var connectedRemoteHostPort: Int = 8765
    private var lastSyncedScreenTimeSec: Long = -1L

    val userProfileState: StateFlow<UiState<UserProfile?>> =
        repository.observeUserProfile(currentUserId)
            .toUiStateFlow("Failed to load profile")

    val alarmsState: StateFlow<UiState<List<AlarmItem>>> =
        repository.observeAlarms(currentUserId)
            .toUiStateFlow("Failed to load alarms")

    val sleepLogsState: StateFlow<UiState<List<SleepLog>>> =
        repository.observeSleepLogs(currentUserId)
            .toUiStateFlow("Failed to load sleep history")

    val leaderboardState: StateFlow<UiState<List<LeaderboardEntry>>> =
        combine(repository.observeGlobalLeaderboard(), _leaderboardSort) { entries, sort ->
            when (sort) {
                LeaderboardSort.CONSISTENCY -> entries.sortedWith(
                    compareByDescending<LeaderboardEntry> { it.consistencyScore }
                        .thenByDescending { it.currentStreak }
                )
                LeaderboardSort.STREAK -> entries.sortedWith(
                    compareByDescending<LeaderboardEntry> { it.currentStreak }
                        .thenByDescending { it.onTimeRate }
                )
                LeaderboardSort.ON_TIME_RATE -> entries.sortedWith(
                    compareByDescending<LeaderboardEntry> { it.onTimeRate }
                        .thenByDescending { it.currentStreak }
                )
            }
        }.toUiStateFlow("Failed to load global leaderboard")

    val myLeaderboardEntryState: StateFlow<UiState<LeaderboardEntry?>> =
        repository.observeMyLeaderboardEntry(currentUserId)
            .toUiStateFlow("Failed to load leaderboard privacy setting")

    val myRoomsState: StateFlow<UiState<List<ChallengeRoom>>> =
        repository.observeMyRooms(currentUserId)
            .toUiStateFlow("Failed to load your challenge rooms")

    val openChallengesState: StateFlow<UiState<List<ChallengeRoom>>> =
        repository.observeOpenChallenges()
            .toUiStateFlow("Failed to load active morning challenges")

    @OptIn(ExperimentalCoroutinesApi::class)
    val selectedRoomMembersState: StateFlow<UiState<List<RoomMemberProgress>>> =
        _selectedRoomId.flatMapLatest { roomId ->
            if (roomId.isNullOrBlank()) {
                flowOf(UiState.Success(emptyList()))
            } else {
                repository.observeRoomMembers(roomId).toUiStateFlowRaw("Failed to load squad progress")
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    init {
        viewModelScope.launch {
            val authDisplayName = Firebase.auth.currentUser?.displayName
                ?: Firebase.auth.currentUser?.email?.substringBefore("@")
            repository.ensureUserInitialized(authDisplayName)
        }
        viewModelScope.launch {
            _builtInTones.value = soundLibraryManager.getBuiltInTones()
            _systemTones.value = soundLibraryManager.getSystemAlarmTones()
        }
        viewModelScope.launch {
            HostServerForegroundService.serverError.collect { err ->
                if (!err.isNullOrBlank()) {
                    _bannerMessage.value = err
                }
            }
        }
        // Periodically sync post-sleep screen time to Firestore and active host-device server while sleeping
        viewModelScope.launch {
            while (isActive) {
                delay(10_000L)
                val st = sleepScreenTimeTracker.stats.value
                if (st.sessionActive && st.optionEnabled) {
                    val sec = st.totalScreenTimeSeconds
                    if (sec != lastSyncedScreenTimeSec) {
                        lastSyncedScreenTimeSec = sec
                        val rooms = (myRoomsState.value as? UiState.Success)?.data.orEmpty()
                        repository.syncPostSleepScreenTime(sec, rooms)
                        if (isHostingServer.value) {
                            HostServerForegroundService.notifyHostScreenTime(currentUserId, sec)
                        }
                        val remoteIp = connectedRemoteHostIp
                        if (!remoteIp.isNullOrBlank()) {
                            hostServerClient.sendScreenTime(remoteIp, connectedRemoteHostPort, currentUserId, sec)
                                .onSuccess { _connectedHostRoomSnapshot.value = it }
                        }
                    }
                }
            }
        }
    }

    private fun <T> Flow<T>.toUiStateFlowRaw(fallbackMessage: String): Flow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, fallbackMessage, rootError)
                emit(UiState.Error(rootError.localizedMessage ?: fallbackMessage))
            }

    private fun <T> Flow<T>.toUiStateFlow(fallbackMessage: String): StateFlow<UiState<T>> =
        this.toUiStateFlowRaw(fallbackMessage)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    fun clearBanner() {
        _bannerMessage.value = null
    }

    fun dismissVictoryDialog() {
        _victoryDialogSummary.value = null
    }

    fun selectRoom(roomId: String?) {
        _selectedRoomId.value = roomId
    }

    fun setViewingHostRoom(viewing: Boolean) {
        _viewingHostRoom.value = viewing
    }

    fun setTrackPostSleepScreenTime(enabled: Boolean) {
        sleepScreenTimeTracker.setOptionEnabled(enabled)
        _bannerMessage.value = if (enabled) {
            "Post-sleep screen time tracking enabled."
        } else {
            "Post-sleep screen time tracking paused."
        }
    }

    fun updateProfileSettings(
        displayName: String,
        avatarInitials: String,
        bedtimeHour: Int,
        bedtimeMinute: Int,
        wakeHour: Int,
        wakeMinute: Int
    ) {
        viewModelScope.launch {
            val rooms = (myRoomsState.value as? UiState.Success)?.data.orEmpty()
            val res = repository.updateProfileSettings(
                displayName = displayName,
                avatarInitials = avatarInitials,
                bedtimeHour = bedtimeHour,
                bedtimeMinute = bedtimeMinute,
                wakeHour = wakeHour,
                wakeMinute = wakeMinute,
                activeRooms = rooms
            )
            res.onSuccess {
                _bannerMessage.value = "Profile settings saved and synced!"
            }.onFailure { err ->
                _bannerMessage.value = err.localizedMessage ?: "Could not save profile settings."
            }
        }
    }

    fun setLeaderboardVisibility(publicVisible: Boolean) {
        viewModelScope.launch {
            val res = repository.updateLeaderboardVisibility(publicVisible)
            res.onSuccess {
                _bannerMessage.value = if (publicVisible) {
                    "You are now visible on the Global Leaderboard."
                } else {
                    "Hidden from the Global Leaderboard."
                }
            }.onFailure { err ->
                _bannerMessage.value = err.localizedMessage ?: "Failed to update leaderboard visibility."
            }
        }
    }

    fun setLeaderboardSort(sort: LeaderboardSort) {
        _leaderboardSort.value = sort
    }

    fun canScheduleExactAlarms(): Boolean = alarmScheduler.canScheduleExactAlarms()

    // --- SOUND LIBRARY & CUSTOM MP3 ACTIONS ---

    fun importCustomMp3(uri: Uri) {
        viewModelScope.launch {
            val result = soundLibraryManager.importCustomMp3(uri)
            result.onSuccess { tone ->
                repository.updatePreferredToneName(tone.name)
                _bannerMessage.value = "Uploaded \"${tone.name}\" to your alarm tones!"
            }.onFailure { err ->
                _bannerMessage.value = err.localizedMessage ?: "Unable to import selected audio file."
            }
        }
    }

    fun deleteCustomTone(toneId: String) {
        viewModelScope.launch {
            tonePreviewPlayer.stop()
            soundLibraryManager.deleteCustomTone(toneId)
            _bannerMessage.value = "Removed custom MP3 tone."
        }
    }

    fun setDefaultTone(tone: AlarmToneOption) {
        viewModelScope.launch {
            soundLibraryManager.setDefaultToneId(tone.id)
            repository.updatePreferredToneName(tone.name)
            _bannerMessage.value = "Default alarm tone set to ${tone.name}"
        }
    }

    fun toggleTonePreview(tone: AlarmToneOption) {
        tonePreviewPlayer.togglePreview(tone)
    }

    fun stopTonePreview() {
        tonePreviewPlayer.stop()
    }

    // --- ALARM ACTIONS ---

    fun saveAlarm(
        existingAlarmId: String?,
        label: String,
        hour: Int,
        minute: Int,
        repeatDays: List<Int>,
        tone: AlarmToneOption,
        vibrate: Boolean,
        linkedRoomId: String = ""
    ) {
        viewModelScope.launch {
            val res = repository.saveAlarm(
                existingAlarmId = existingAlarmId,
                label = label.ifBlank { "Morning Rise" },
                hour = hour,
                minute = minute,
                enabled = true,
                repeatDays = repeatDays,
                soundType = tone.soundType.wireValue,
                soundName = tone.name,
                soundUri = tone.uriOrPath,
                vibrate = vibrate,
                linkedRoomId = linkedRoomId
            )
            res.onSuccess { alarmId ->
                alarmScheduler.scheduleAlarm(
                    ScheduledAlarmSpec(
                        alarmId = alarmId,
                        label = label.ifBlank { "Morning Rise" },
                        hour = hour,
                        minute = minute,
                        repeatDays = repeatDays,
                        soundType = tone.soundType.wireValue,
                        soundName = tone.name,
                        soundUri = tone.uriOrPath,
                        vibrate = vibrate,
                        linkedRoomId = linkedRoomId
                    )
                )
                _bannerMessage.value = "Alarm set for ${TimeFormatters.formatClockTime(hour, minute)} • ${tone.name}"
            }.onFailure { err ->
                _bannerMessage.value = err.localizedMessage ?: "Could not save alarm."
            }
        }
    }

    fun toggleAlarm(alarm: AlarmItem, enabled: Boolean) {
        viewModelScope.launch {
            val res = repository.toggleAlarm(alarm.id, enabled)
            res.onSuccess {
                if (enabled) {
                    alarmScheduler.scheduleAlarm(
                        ScheduledAlarmSpec(
                            alarmId = alarm.id,
                            label = alarm.label,
                            hour = alarm.hour.toInt(),
                            minute = alarm.minute.toInt(),
                            repeatDays = alarm.repeatDays.map { it.toInt() },
                            soundType = alarm.soundType,
                            soundName = alarm.soundName,
                            soundUri = alarm.soundUri,
                            vibrate = alarm.vibrate,
                            linkedRoomId = alarm.linkedRoomId
                        )
                    )
                } else {
                    alarmScheduler.cancelAlarm(alarm.id)
                }
            }.onFailure { err ->
                _bannerMessage.value = err.localizedMessage ?: "Failed to update alarm."
            }
        }
    }

    fun deleteAlarm(alarmId: String) {
        viewModelScope.launch {
            alarmScheduler.cancelAlarm(alarmId)
            val res = repository.deleteAlarm(alarmId)
            res.onSuccess {
                _bannerMessage.value = "Alarm deleted."
            }.onFailure { err ->
                _bannerMessage.value = err.localizedMessage ?: "Failed to delete alarm."
            }
        }
    }

    fun triggerTestAlarm(alarm: AlarmItem? = null, toneOverride: AlarmToneOption? = null) {
        tonePreviewPlayer.stop()
        val chosenTone = toneOverride ?: resolveDefaultTone()
        alarmScheduler.triggerImmediateTestAlarm(
            alarmId = alarm?.id ?: "test_alarm_${System.currentTimeMillis()}",
            label = alarm?.label?.ifBlank { "Morning Challenge" } ?: "DawnClub Test Alarm",
            soundType = alarm?.soundType ?: chosenTone.soundType.wireValue,
            soundName = alarm?.soundName ?: chosenTone.name,
            soundUri = alarm?.soundUri ?: chosenTone.uriOrPath,
            vibrate = alarm?.vibrate ?: true,
            linkedRoomId = alarm?.linkedRoomId.orEmpty()
        )
    }

    // --- SLEEP NOW & WAKE-UP CHECK-IN ---

    fun pressSleepNow() {
        viewModelScope.launch {
            val nowMillis = System.currentTimeMillis()
            lastSyncedScreenTimeSec = 0L
            sleepScreenTimeTracker.startSleepSession(nowMillis)

            val rooms = (myRoomsState.value as? UiState.Success)?.data.orEmpty()
            val res = repository.pressSleepNow(rooms)

            if (isHostingServer.value) {
                HostServerForegroundService.notifyHostSleepNow(currentUserId, nowMillis)
            }
            val remoteIp = connectedRemoteHostIp
            if (!remoteIp.isNullOrBlank()) {
                hostServerClient.sendSleepNow(remoteIp, connectedRemoteHostPort, currentUserId, nowMillis)
                    .onSuccess { _connectedHostRoomSnapshot.value = it }
            }

            res.onSuccess { timestampMillis ->
                val trackNote = if (sleepScreenTimeTracker.stats.value.optionEnabled) {
                    " • Screen time tracking active"
                } else {
                    " • Squad notified!"
                }
                _bannerMessage.value = "Sleep Now logged at ${TimeFormatters.formatEpochTime(timestampMillis)}$trackNote"
            }.onFailure { err ->
                _bannerMessage.value = err.localizedMessage ?: "Could not log sleep time."
            }
        }
    }

    fun completeWakeUpCheckIn(
        context: android.content.Context,
        snoozed: Boolean,
        event: ActiveAlarmEvent? = null,
        roomTitleOverride: String? = null
    ) {
        AlarmPlaybackService.stopAlarm(context)
        viewModelScope.launch {
            val profile = (userProfileState.value as? UiState.Success)?.data
                ?: UserProfile(userId = currentUserId, displayName = "Early Riser", avatarInitials = "ER")
            val rooms = (myRoomsState.value as? UiState.Success)?.data.orEmpty()
            val finalScreenTimeSec = if (snoozed) {
                sleepScreenTimeTracker.stats.value.totalScreenTimeSeconds
            } else {
                sleepScreenTimeTracker.stopSleepSession()
            }

            if (snoozed && event != null) {
                alarmScheduler.scheduleSnooze(
                    alarmId = event.alarmId,
                    label = event.label,
                    soundType = event.soundType,
                    soundName = event.soundName,
                    soundUri = event.soundUri,
                    vibrate = event.vibrate,
                    linkedRoomId = event.linkedRoomId,
                    delayMinutes = 5
                )
            }

            val now = System.currentTimeMillis()
            val targetMillis = event?.targetWakeMillis ?: now
            val onTime = !snoozed && (now <= targetMillis + 15 * 60_000L)

            val res = repository.recordWakeUpCheckIn(
                profile = profile,
                onTime = onTime,
                snoozed = snoozed,
                targetWakeMillis = targetMillis,
                activeRooms = rooms,
                primaryRoomId = event?.linkedRoomId.orEmpty(),
                postSleepScreenTimeSec = finalScreenTimeSec
            )
            res.onSuccess { updated ->
                if (isHostingServer.value) {
                    HostServerForegroundService.notifyHostScreenTime(currentUserId, finalScreenTimeSec)
                    HostServerForegroundService.notifyHostWakeUp(
                        userId = currentUserId,
                        onTime = onTime,
                        snoozed = snoozed,
                        wokeUpMillis = now,
                        currentStreak = updated.currentStreak.toInt(),
                        onTimeRate = updated.onTimeRatePercent
                    )
                }
                val remoteIp = connectedRemoteHostIp
                if (!remoteIp.isNullOrBlank()) {
                    hostServerClient.sendScreenTime(remoteIp, connectedRemoteHostPort, currentUserId, finalScreenTimeSec)
                    hostServerClient.sendWakeUp(
                        hostIp = remoteIp,
                        port = connectedRemoteHostPort,
                        userId = currentUserId,
                        onTime = onTime,
                        snoozed = snoozed,
                        wokeUpMillis = now,
                        currentStreak = updated.currentStreak.toInt(),
                        onTimeRate = updated.onTimeRatePercent
                    ).onSuccess { _connectedHostRoomSnapshot.value = it }
                }

                if (snoozed) {
                    _bannerMessage.value = "Snoozed for 5 min. Streak paused — room members notified."
                } else {
                    val sleepDuration = if (profile.lastSleepStartMillis > 0L && now > profile.lastSleepStartMillis) {
                        TimeFormatters.formatDurationMinutes(((now - profile.lastSleepStartMillis) / 60_000L).coerceIn(1L, 1440L))
                    } else "7h 30m"

                    val leaderboard = (leaderboardState.value as? UiState.Success)?.data.orEmpty()
                    val rankIndex = leaderboard.indexOfFirst { it.userId == currentUserId }
                    val globalRank = if (rankIndex >= 0) rankIndex + 1 else null
                    val linkedRoomTitle = roomTitleOverride
                        ?: activeHostRoomSnapshot.value?.title
                        ?: rooms.firstOrNull { it.id == event?.linkedRoomId }?.title
                        ?: rooms.firstOrNull { it.status == "ACTIVE" }?.title

                    _victoryDialogSummary.value = MorningVictorySummary(
                        displayName = updated.displayName,
                        wakeTimeText = TimeFormatters.formatEpochTime(now),
                        currentStreak = updated.currentStreak.toInt(),
                        onTimeRate = updated.onTimeRatePercent,
                        sleepDurationText = sleepDuration,
                        challengeTitle = linkedRoomTitle,
                        globalRank = globalRank
                    )
                }
            }.onFailure { err ->
                _bannerMessage.value = err.localizedMessage ?: "Failed to record wake-up check-in."
            }
        }
    }

    fun buildCurrentVictorySummary(): MorningVictorySummary {
        val profile = (userProfileState.value as? UiState.Success)?.data ?: UserProfile()
        val leaderboard = (leaderboardState.value as? UiState.Success)?.data.orEmpty()
        val rooms = (myRoomsState.value as? UiState.Success)?.data.orEmpty()
        val logs = (sleepLogsState.value as? UiState.Success)?.data.orEmpty()
        val rankIndex = leaderboard.indexOfFirst { it.userId == currentUserId }
        val latestLog = logs.firstOrNull()
        val wakeTime = if (profile.lastWakeUpMillis > 0L) {
            TimeFormatters.formatEpochTime(profile.lastWakeUpMillis)
        } else {
            TimeFormatters.formatClockTime(profile.wakeHour.toInt(), profile.wakeMinute.toInt())
        }
        return MorningVictorySummary(
            displayName = profile.displayName,
            wakeTimeText = wakeTime,
            currentStreak = profile.currentStreak.toInt(),
            onTimeRate = profile.onTimeRatePercent,
            sleepDurationText = TimeFormatters.formatDurationMinutes(latestLog?.sleepDurationMinutes ?: 460L),
            challengeTitle = rooms.firstOrNull { it.status == "ACTIVE" }?.title,
            globalRank = if (rankIndex >= 0) rankIndex + 1 else null
        )
    }

    // --- MULTIPLAYER CHALLENGE ROOMS & DUELS ---

    fun createChallengeOrDuel(
        title: String,
        description: String,
        roomType: String,
        targetHour: Int,
        targetMinute: Int,
        graceMinutes: Int,
        autoCreateAlarm: Boolean
    ) {
        viewModelScope.launch {
            val profile = (userProfileState.value as? UiState.Success)?.data
                ?: UserProfile(userId = currentUserId, displayName = "Early Riser", avatarInitials = "ER")
            val res = repository.createChallengeRoom(
                profile = profile,
                title = title,
                description = description,
                roomType = roomType,
                targetHour = targetHour,
                targetMinute = targetMinute,
                graceMinutes = graceMinutes,
                openToJoin = true
            )
            res.onSuccess { room ->
                _selectedRoomId.value = room.id
                if (autoCreateAlarm) {
                    val defaultTone = resolveDefaultTone()
                    saveAlarm(
                        existingAlarmId = null,
                        label = room.title,
                        hour = targetHour,
                        minute = targetMinute,
                        repeatDays = listOf(1, 2, 3, 4, 5, 6, 7),
                        tone = defaultTone,
                        vibrate = true,
                        linkedRoomId = room.id
                    )
                }
                val kind = if (room.roomType == "DUEL") "Wake-Up Duel" else "Morning Challenge Room"
                _bannerMessage.value = "$kind created! Invite code: ${room.inviteCode}"
            }.onFailure { err ->
                _bannerMessage.value = err.localizedMessage ?: "Failed to create challenge."
            }
        }
    }

    fun joinRoom(room: ChallengeRoom, autoCreateAlarm: Boolean = true) {
        viewModelScope.launch {
            val profile = (userProfileState.value as? UiState.Success)?.data
                ?: UserProfile(userId = currentUserId, displayName = "Early Riser", avatarInitials = "ER")
            val res = repository.joinRoom(room, profile)
            res.onSuccess { joined ->
                _selectedRoomId.value = joined.id
                if (autoCreateAlarm) {
                    val defaultTone = resolveDefaultTone()
                    saveAlarm(
                        existingAlarmId = null,
                        label = joined.title,
                        hour = joined.targetHour.toInt(),
                        minute = joined.targetMinute.toInt(),
                        repeatDays = listOf(1, 2, 3, 4, 5, 6, 7),
                        tone = defaultTone,
                        vibrate = true,
                        linkedRoomId = joined.id
                    )
                }
                _bannerMessage.value = "Joined \"${joined.title}\"!"
            }.onFailure { err ->
                _bannerMessage.value = err.localizedMessage ?: "Could not join challenge."
            }
        }
    }

    fun joinRoomByCode(code: String) {
        viewModelScope.launch {
            val profile = (userProfileState.value as? UiState.Success)?.data
                ?: UserProfile(userId = currentUserId, displayName = "Early Riser", avatarInitials = "ER")
            val res = repository.joinRoomByCode(code, profile)
            res.onSuccess { joined ->
                _selectedRoomId.value = joined.id
                _bannerMessage.value = "Joined \"${joined.title}\"!"
            }.onFailure { err ->
                _bannerMessage.value = err.localizedMessage ?: "Could not find room with that code."
            }
        }
    }

    fun leaveRoom(room: ChallengeRoom) {
        viewModelScope.launch {
            val res = repository.leaveRoom(room)
            res.onSuccess {
                _selectedRoomId.value = null
                _bannerMessage.value = "Left \"${room.title}\"."
            }.onFailure { err ->
                _bannerMessage.value = err.localizedMessage ?: "Could not leave room."
            }
        }
    }

    fun completeRoom(room: ChallengeRoom) {
        viewModelScope.launch {
            val res = repository.completeRoom(room)
            res.onSuccess {
                _bannerMessage.value = "\"${room.title}\" marked completed!"
            }.onFailure { err ->
                _bannerMessage.value = err.localizedMessage ?: "Could not complete room."
            }
        }
    }

    // --- EMBEDDED HOST-DEVICE ROOM SERVER & LAN CLIENT ---

    fun startHostDeviceServer(
        title: String,
        description: String,
        roomType: String,
        targetHour: Int,
        targetMinute: Int,
        autoCreateAlarm: Boolean
    ) {
        viewModelScope.launch {
            disconnectFromHostServer(silent = true)
            val profile = (userProfileState.value as? UiState.Success)?.data
                ?: UserProfile(userId = currentUserId, displayName = "Host", avatarInitials = "HC")
            val cleanRoomType = if (roomType == "DUEL") "DUEL" else "CHALLENGE"
            val cleanTitle = title.trim().ifBlank {
                if (cleanRoomType == "DUEL") "Host Wake-Up Duel" else "Host Morning Room"
            }.take(60)
            val inviteCode = generateHostInviteCode(cleanRoomType)
            val roomId = "host_${System.currentTimeMillis()}"

            val config = HostRoomConfig(
                roomId = roomId,
                title = cleanTitle,
                description = description.trim().take(180),
                roomType = cleanRoomType,
                inviteCode = inviteCode,
                hostUserId = currentUserId,
                hostDisplayName = profile.displayName.ifBlank { "Host" },
                targetHour = targetHour.coerceIn(0, 23),
                targetMinute = targetMinute.coerceIn(0, 59),
                maxCapacity = if (cleanRoomType == "DUEL") 2 else 50
            )
            HostServerForegroundService.startHosting(
                context = appContext,
                config = config,
                hostInitials = profile.avatarInitials.ifBlank { "HC" },
                sleepingNow = profile.sleepingNow,
                sleepStartMillis = profile.lastSleepStartMillis,
                streak = profile.currentStreak.toInt(),
                onTimeRate = profile.onTimeRatePercent
            )
            if (autoCreateAlarm) {
                saveAlarm(
                    existingAlarmId = null,
                    label = cleanTitle,
                    hour = targetHour,
                    minute = targetMinute,
                    repeatDays = listOf(1, 2, 3, 4, 5, 6, 7),
                    tone = resolveDefaultTone(),
                    vibrate = true,
                    linkedRoomId = roomId
                )
            }
            _viewingHostRoom.value = true
            _bannerMessage.value = "Host server started on this device! Invite code: $inviteCode"
        }
    }

    fun stopHostDeviceServer() {
        HostServerForegroundService.stopHosting(appContext)
        _viewingHostRoom.value = false
        _bannerMessage.value = "Host-device server stopped."
    }

    fun completeHostDeviceRoom() {
        HostServerForegroundService.completeHostedRoom()
        _bannerMessage.value = "Hosted room marked completed!"
    }

    fun connectToHostServer(hostIp: String, port: Int, inviteCode: String) {
        viewModelScope.launch {
            val cleanIp = hostIp.trim()
            if (cleanIp.isBlank()) {
                _bannerMessage.value = "Enter a valid host device IP address."
                return@launch
            }
            val profile = (userProfileState.value as? UiState.Success)?.data
                ?: UserProfile(userId = currentUserId, displayName = "Challenger", avatarInitials = "DC")

            val res = hostServerClient.joinHostRoom(
                hostIp = cleanIp,
                port = port,
                inviteCode = inviteCode,
                userId = currentUserId,
                displayName = profile.displayName.ifBlank { "Challenger" },
                avatarInitials = profile.avatarInitials.ifBlank { "DC" },
                sleepingNow = profile.sleepingNow,
                sleepStartMillis = profile.lastSleepStartMillis,
                currentStreak = profile.currentStreak.toInt(),
                onTimeRate = profile.onTimeRatePercent
            )
            res.onSuccess { snapshot ->
                connectedRemoteHostIp = cleanIp
                connectedRemoteHostPort = port
                _connectedHostRoomSnapshot.value = snapshot
                _viewingHostRoom.value = true
                startRemoteHostPolling(cleanIp, port)
                _bannerMessage.value = "Connected to host server at $cleanIp:$port!"
            }.onFailure { err ->
                _bannerMessage.value = err.localizedMessage ?: "Unable to connect to host server at $cleanIp:$port."
            }
        }
    }

    fun disconnectFromHostServer(silent: Boolean = false) {
        remoteHostPollingJob?.cancel()
        remoteHostPollingJob = null
        val ip = connectedRemoteHostIp
        val port = connectedRemoteHostPort
        connectedRemoteHostIp = null
        _connectedHostRoomSnapshot.value = null
        _viewingHostRoom.value = false
        if (!ip.isNullOrBlank()) {
            viewModelScope.launch {
                hostServerClient.leaveHostRoom(ip, port, currentUserId)
            }
            if (!silent) {
                _bannerMessage.value = "Disconnected from host server."
            }
        }
    }

    private fun startRemoteHostPolling(hostIp: String, port: Int) {
        remoteHostPollingJob?.cancel()
        remoteHostPollingJob = viewModelScope.launch {
            while (isActive && connectedRemoteHostIp == hostIp) {
                delay(2500L)
                hostServerClient.fetchRoom(hostIp, port).onSuccess { snap ->
                    _connectedHostRoomSnapshot.value = snap
                }
            }
        }
    }

    fun startLanDiscovery() {
        hostDiscoveryManager.startDiscovery()
    }

    fun stopLanDiscovery() {
        hostDiscoveryManager.stopDiscovery()
    }

    private fun generateHostInviteCode(roomType: String): String {
        val prefix = if (roomType == "DUEL") "DUEL" else "HOST"
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val suffix = (1..4).map { chars[Random.nextInt(chars.length)] }.joinToString("")
        return "$prefix$suffix"
    }

    fun resolveDefaultTone(): AlarmToneOption {
        val all = allAvailableTones.value
        val defId = defaultToneId.value
        return all.firstOrNull { it.id == defId }
            ?: all.firstOrNull()
            ?: AlarmToneOption(
                id = SoundLibraryManager.BUILTIN_SOLAR_RISE_ID,
                name = "Solar Rise",
                soundType = SoundType.BUILTIN,
                uriOrPath = "",
                subtitle = "Warm ascending sunrise triad"
            )
    }

    override fun onCleared() {
        tonePreviewPlayer.stop()
        hostDiscoveryManager.stopDiscovery()
        remoteHostPollingJob?.cancel()
        sleepScreenTimeTracker.release()
        super.onCleared()
    }

    companion object {
        private const val TAG = "DawnClubVM"
        private const val STOP_TIMEOUT_MILLIS = 5000L

        fun factory(currentUserId: String): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                } as Application
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                DawnClubViewModel(
                    appContext = app.applicationContext,
                    repository = DawnClubRepository(db),
                    alarmScheduler = AlarmScheduler(app),
                    soundLibraryManager = SoundLibraryManager(app),
                    tonePreviewPlayer = TonePreviewPlayer(app),
                    hostServerClient = HostServerClient(),
                    hostDiscoveryManager = HostServerDiscoveryManager(app),
                    sleepScreenTimeTracker = SleepScreenTimeTracker(app),
                    currentUserId = currentUserId
                )
            }
        }
    }
}
