package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.auth.signOutFromDawnClub
import com.example.data.UiState
import com.example.share.SocialShareManager
import com.example.ui.components.MorningVictoryShareDialog
import com.example.ui.components.RingingAlarmOverlay
import com.example.ui.screens.AlarmsScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ChallengesScreen
import com.example.ui.screens.LeaderboardScreen
import com.example.ui.screens.ProfileSettingsScreen
import com.example.ui.screens.SoundsScreen
import com.example.ui.theme.DawnClubTheme
import com.example.ui.theme.ThemePreferences
import com.example.viewmodel.DawnClubViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

private enum class DawnTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    ALARMS("alarms", R.string.nav_alarms, Icons.Rounded.Alarm, Icons.Outlined.Alarm),
    CHALLENGES("challenges", R.string.nav_challenges, Icons.Rounded.Groups, Icons.Outlined.Groups),
    LEADERBOARD("leaderboard", R.string.nav_leaderboard, Icons.Rounded.EmojiEvents, Icons.Outlined.EmojiEvents),
    SOUNDS("sounds", R.string.nav_sounds, Icons.Rounded.MusicNote, Icons.Outlined.MusicNote)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val themePrefs = ThemePreferences(applicationContext)
        setContent {
            val darkThemeEnabled by themePrefs.darkThemeFlow.collectAsStateWithLifecycle(initialValue = true)
            val appScope = rememberCoroutineScope()
            DawnClubTheme(darkTheme = darkThemeEnabled) {
                DawnClubRoot(
                    darkThemeEnabled = darkThemeEnabled,
                    onToggleDarkTheme = { enabled ->
                        appScope.launch { themePrefs.setDarkTheme(enabled) }
                    }
                )
            }
        }
    }
}

@Composable
private fun DawnClubRoot(
    darkThemeEnabled: Boolean,
    onToggleDarkTheme: (Boolean) -> Unit
) {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            currentUser = firebaseAuth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        val uid = user.uid
        key(uid) {
            DawnClubAuthenticatedShell(
                currentUserId = uid,
                userEmail = user.email,
                darkThemeEnabled = darkThemeEnabled,
                onToggleDarkTheme = onToggleDarkTheme
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DawnClubAuthenticatedShell(
    currentUserId: String,
    userEmail: String?,
    darkThemeEnabled: Boolean,
    onToggleDarkTheme: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: DawnClubViewModel = viewModel(
        key = currentUserId,
        factory = DawnClubViewModel.factory(currentUserId)
    )

    val profileState by viewModel.userProfileState.collectAsStateWithLifecycle()
    val alarmsState by viewModel.alarmsState.collectAsStateWithLifecycle()
    val sleepLogsState by viewModel.sleepLogsState.collectAsStateWithLifecycle()
    val leaderboardState by viewModel.leaderboardState.collectAsStateWithLifecycle()
    val myLeaderboardEntryState by viewModel.myLeaderboardEntryState.collectAsStateWithLifecycle()
    val leaderboardSort by viewModel.leaderboardSort.collectAsStateWithLifecycle()
    val myRoomsState by viewModel.myRoomsState.collectAsStateWithLifecycle()
    val openChallengesState by viewModel.openChallengesState.collectAsStateWithLifecycle()
    val selectedRoomId by viewModel.selectedRoomId.collectAsStateWithLifecycle()
    val selectedRoomMembersState by viewModel.selectedRoomMembersState.collectAsStateWithLifecycle()
    val allTones by viewModel.allAvailableTones.collectAsStateWithLifecycle()
    val defaultToneId by viewModel.defaultToneId.collectAsStateWithLifecycle()
    val playingToneId by viewModel.playingToneId.collectAsStateWithLifecycle()
    val activeRingingAlarm by viewModel.activeRingingAlarm.collectAsStateWithLifecycle()
    val postSleepScreenStats by viewModel.postSleepScreenStats.collectAsStateWithLifecycle()
    val isHostingServer by viewModel.isHostingServer.collectAsStateWithLifecycle()
    val activeHostRoomSnapshot by viewModel.activeHostRoomSnapshot.collectAsStateWithLifecycle()
    val viewingHostRoom by viewModel.viewingHostRoom.collectAsStateWithLifecycle()
    val discoveredHostServers by viewModel.discoveredHostServers.collectAsStateWithLifecycle()
    val isScanningLan by viewModel.isScanningLan.collectAsStateWithLifecycle()
    val bannerMessage by viewModel.bannerMessage.collectAsStateWithLifecycle()
    val victorySummary by viewModel.victoryDialogSummary.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(DawnTab.ALARMS) }
    var showProfileSettings by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val avatarInitials = (profileState as? UiState.Success)?.data?.avatarInitials.orEmpty()

    // Runtime POST_NOTIFICATIONS permission launcher for Android 13+
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { /* Notification delivery proceeds when granted */ }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    // Zero-permission SAF audio/MP3 picker (Google Play Policy compliant)
    val mp3PickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importCustomMp3(uri)
        }
    }

    LaunchedEffect(bannerMessage) {
        val msg = bannerMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearBanner()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavRail = maxWidth >= 680.dp

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                topBar = {
                    CenterAlignedTopAppBar(
                        title = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Alarm,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .padding(6.dp)
                                            .size(18.dp)
                                    )
                                }
                                Text(
                                    text = stringResource(R.string.app_name),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                            }
                        },
                        actions = {
                            IconButton(
                                onClick = {
                                    SocialShareManager.shareMorningVictoryCard(
                                        context,
                                        viewModel.buildCurrentVictorySummary()
                                    )
                                },
                                modifier = Modifier.testTag("topbar_share_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Share,
                                    contentDescription = "Share morning streak",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(
                                onClick = { showProfileSettings = !showProfileSettings },
                                modifier = Modifier
                                    .semantics { contentDescription = "Profile settings" }
                                    .testTag("topbar_profile_settings_button")
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (showProfileSettings) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        if (avatarInitials.isNotBlank()) {
                                            Text(
                                                text = avatarInitials,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (showProfileSettings) MaterialTheme.colorScheme.onPrimary
                                                else MaterialTheme.colorScheme.primary
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Rounded.Person,
                                                contentDescription = "Profile settings",
                                                tint = if (showProfileSettings) MaterialTheme.colorScheme.onPrimary
                                                else MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            IconButton(
                                onClick = {
                                    viewModel.stopTonePreview()
                                    signOutFromDawnClub(credentialManager, scope)
                                },
                                modifier = Modifier.testTag("sign_out_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Logout,
                                    contentDescription = "Sign out",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        },
                        colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background
                        )
                    )
                },
                bottomBar = {
                    if (!useNavRail) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 6.dp
                        ) {
                            DawnTab.entries.forEach { tab ->
                                val selected = currentTab == tab
                                NavigationBarItem(
                                    selected = !showProfileSettings && selected,
                                    onClick = {
                                        showProfileSettings = false
                                        if (tab != DawnTab.CHALLENGES) {
                                            viewModel.selectRoom(null)
                                            viewModel.setViewingHostRoom(false)
                                        }
                                        currentTab = tab
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = stringResource(tab.labelRes)
                                        )
                                    },
                                    label = { Text(stringResource(tab.labelRes)) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer
                                    ),
                                    modifier = Modifier.testTag("nav_${tab.route}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useNavRail) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxHeight()
                        ) {
                            Spacer(modifier = Modifier.size(12.dp))
                            DawnTab.entries.forEach { tab ->
                                val selected = currentTab == tab
                                NavigationRailItem(
                                    selected = !showProfileSettings && selected,
                                    onClick = {
                                        showProfileSettings = false
                                        if (tab != DawnTab.CHALLENGES) {
                                            viewModel.selectRoom(null)
                                            viewModel.setViewingHostRoom(false)
                                        }
                                        currentTab = tab
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = stringResource(tab.labelRes)
                                        )
                                    },
                                    label = { Text(stringResource(tab.labelRes)) },
                                    modifier = Modifier.testTag("rail_${tab.route}")
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .background(MaterialTheme.colorScheme.background)
                    ) {
                        if (showProfileSettings) {
                            ProfileSettingsScreen(
                                userEmail = userEmail,
                                profileState = profileState,
                                myLeaderboardEntryState = myLeaderboardEntryState,
                                postSleepScreenStats = postSleepScreenStats,
                                darkThemeEnabled = darkThemeEnabled,
                                canScheduleExactAlarms = viewModel.canScheduleExactAlarms(),
                                onBack = { showProfileSettings = false },
                                onSaveProfileSettings = { name, initials, bedH, bedM, wakeH, wakeM ->
                                    viewModel.updateProfileSettings(name, initials, bedH, bedM, wakeH, wakeM)
                                },
                                onToggleLeaderboardVisibility = { visible ->
                                    viewModel.setLeaderboardVisibility(visible)
                                },
                                onToggleTrackPostSleepScreenTime = { enabled ->
                                    viewModel.setTrackPostSleepScreenTime(enabled)
                                },
                                onToggleDarkTheme = onToggleDarkTheme,
                                onOpenSoundStudio = {
                                    showProfileSettings = false
                                    currentTab = DawnTab.SOUNDS
                                },
                                onShareMorningCard = {
                                    SocialShareManager.shareMorningVictoryCard(
                                        context,
                                        viewModel.buildCurrentVictorySummary()
                                    )
                                },
                                onSignOut = {
                                    viewModel.stopTonePreview()
                                    signOutFromDawnClub(credentialManager, scope)
                                }
                            )
                        } else when (currentTab) {
                            DawnTab.ALARMS -> AlarmsScreen(
                                profileState = profileState,
                                alarmsState = alarmsState,
                                sleepLogsState = sleepLogsState,
                                allTones = allTones,
                                playingToneId = playingToneId,
                                defaultTone = viewModel.resolveDefaultTone(),
                                canScheduleExactAlarms = viewModel.canScheduleExactAlarms(),
                                postSleepScreenStats = postSleepScreenStats,
                                onToggleTrackPostSleepScreenTime = { enabled ->
                                    viewModel.setTrackPostSleepScreenTime(enabled)
                                },
                                onPressSleepNow = { viewModel.pressSleepNow() },
                                onCheckInAwake = {
                                    viewModel.completeWakeUpCheckIn(context = context, snoozed = false)
                                },
                                onShareMorningWin = {
                                    SocialShareManager.shareMorningVictoryCard(
                                        context,
                                        viewModel.buildCurrentVictorySummary()
                                    )
                                },
                                onSaveAlarm = { id, label, h, m, days, tone, vib ->
                                    viewModel.saveAlarm(id, label, h, m, days, tone, vib)
                                },
                                onToggleAlarm = { alarm, enabled -> viewModel.toggleAlarm(alarm, enabled) },
                                onDeleteAlarm = { id -> viewModel.deleteAlarm(id) },
                                onTriggerTestAlarm = { alarm -> viewModel.triggerTestAlarm(alarm = alarm) },
                                onToggleTonePreview = { tone -> viewModel.toggleTonePreview(tone) },
                                onStopTonePreview = { viewModel.stopTonePreview() },
                                onUploadMp3Requested = {
                                    mp3PickerLauncher.launch(arrayOf("audio/mpeg", "audio/*"))
                                }
                            )

                            DawnTab.CHALLENGES -> ChallengesScreen(
                                currentUserId = currentUserId,
                                myRoomsState = myRoomsState,
                                openChallengesState = openChallengesState,
                                selectedRoomId = selectedRoomId,
                                selectedRoomMembersState = selectedRoomMembersState,
                                isHostingServer = isHostingServer,
                                activeHostRoomSnapshot = activeHostRoomSnapshot,
                                viewingHostRoom = viewingHostRoom,
                                discoveredHostServers = discoveredHostServers,
                                isScanningLan = isScanningLan,
                                onSelectRoom = { roomId -> viewModel.selectRoom(roomId) },
                                onCreateRoom = { title, desc, type, h, m, grace, autoAlarm ->
                                    viewModel.createChallengeOrDuel(title, desc, type, h, m, grace, autoAlarm)
                                },
                                onJoinRoom = { room -> viewModel.joinRoom(room) },
                                onJoinByCode = { code -> viewModel.joinRoomByCode(code) },
                                onLeaveRoom = { room -> viewModel.leaveRoom(room) },
                                onCompleteRoom = { room -> viewModel.completeRoom(room) },
                                onPressSleepNow = { viewModel.pressSleepNow() },
                                onCheckInAwake = { roomTitle ->
                                    viewModel.completeWakeUpCheckIn(
                                        context = context,
                                        snoozed = false,
                                        roomTitleOverride = roomTitle
                                    )
                                },
                                onStartHostServer = { title, desc, type, h, m, autoAlarm ->
                                    viewModel.startHostDeviceServer(title, desc, type, h, m, autoAlarm)
                                },
                                onStopHostServer = { viewModel.stopHostDeviceServer() },
                                onCompleteHostRoom = { viewModel.completeHostDeviceRoom() },
                                onConnectToHostServer = { ip, port, code ->
                                    viewModel.connectToHostServer(ip, port, code)
                                },
                                onDisconnectHostServer = { viewModel.disconnectFromHostServer() },
                                onStartLanScan = { viewModel.startLanDiscovery() },
                                onStopLanScan = { viewModel.stopLanDiscovery() },
                                onSetViewingHostRoom = { viewing -> viewModel.setViewingHostRoom(viewing) }
                            )

                            DawnTab.LEADERBOARD -> LeaderboardScreen(
                                currentUserId = currentUserId,
                                leaderboardState = leaderboardState,
                                selectedSort = leaderboardSort,
                                onSelectSort = { sort -> viewModel.setLeaderboardSort(sort) },
                                onShareRankCard = {
                                    SocialShareManager.shareMorningVictoryCard(
                                        context,
                                        viewModel.buildCurrentVictorySummary()
                                    )
                                }
                            )

                            DawnTab.SOUNDS -> SoundsScreen(
                                allTones = allTones,
                                defaultToneId = defaultToneId,
                                playingToneId = playingToneId,
                                onUploadMp3Click = {
                                    mp3PickerLauncher.launch(arrayOf("audio/mpeg", "audio/*"))
                                },
                                onTogglePreview = { tone -> viewModel.toggleTonePreview(tone) },
                                onSetDefaultTone = { tone -> viewModel.setDefaultTone(tone) },
                                onDeleteCustomTone = { id -> viewModel.deleteCustomTone(id) },
                                onTestNotificationWithTone = { tone ->
                                    viewModel.triggerTestAlarm(toneOverride = tone)
                                }
                            )
                        }
                    }
                }
            }
        }

        // Full-Screen Active Alarm Ringing & Wake-Up Check-In Overlay
        activeRingingAlarm?.let { ringingEvent ->
            RingingAlarmOverlay(
                event = ringingEvent,
                onWakeUpCheckIn = {
                    viewModel.completeWakeUpCheckIn(
                        context = context,
                        snoozed = false,
                        event = ringingEvent
                    )
                },
                onSnooze = {
                    viewModel.completeWakeUpCheckIn(
                        context = context,
                        snoozed = true,
                        event = ringingEvent
                    )
                }
            )
        }

        // Post-Check-In Morning Victory Card Social Share Dialog
        victorySummary?.let { summary ->
            MorningVictoryShareDialog(
                summary = summary,
                onShareToSocial = {
                    SocialShareManager.shareMorningVictoryCard(context, summary)
                    viewModel.dismissVictoryDialog()
                },
                onDismiss = { viewModel.dismissVictoryDialog() }
            )
        }
    }
}
