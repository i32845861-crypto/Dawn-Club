package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ChallengeRoom
import com.example.data.RoomMemberProgress
import com.example.data.TimeFormatters
import com.example.data.UiState
import com.example.hostserver.DiscoveredHostServer
import com.example.hostserver.HostRoomSnapshot
import com.example.share.SocialShareManager
import com.example.ui.theme.LocalDawnColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChallengesScreen(
    currentUserId: String,
    myRoomsState: UiState<List<ChallengeRoom>>,
    openChallengesState: UiState<List<ChallengeRoom>>,
    selectedRoomId: String?,
    selectedRoomMembersState: UiState<List<RoomMemberProgress>>,
    isHostingServer: Boolean,
    activeHostRoomSnapshot: HostRoomSnapshot?,
    viewingHostRoom: Boolean,
    discoveredHostServers: List<DiscoveredHostServer>,
    isScanningLan: Boolean,
    onSelectRoom: (String?) -> Unit,
    onCreateRoom: (String, String, String, Int, Int, Int, Boolean) -> Unit,
    onJoinRoom: (ChallengeRoom) -> Unit,
    onJoinByCode: (String) -> Unit,
    onLeaveRoom: (ChallengeRoom) -> Unit,
    onCompleteRoom: (ChallengeRoom) -> Unit,
    onPressSleepNow: () -> Unit,
    onCheckInAwake: (String) -> Unit,
    onStartHostServer: (String, String, String, Int, Int, Boolean) -> Unit,
    onStopHostServer: () -> Unit,
    onCompleteHostRoom: () -> Unit,
    onConnectToHostServer: (String, Int, String) -> Unit,
    onDisconnectHostServer: () -> Unit,
    onStartLanScan: () -> Unit,
    onStopLanScan: () -> Unit,
    onSetViewingHostRoom: (Boolean) -> Unit
) {
    val context = LocalContext.current

    if (viewingHostRoom && activeHostRoomSnapshot != null) {
        BackHandler { onSetViewingHostRoom(false) }
        HostRoomDetailSubScreen(
            snapshot = activeHostRoomSnapshot,
            currentUserId = currentUserId,
            isHostingThisRoom = isHostingServer && activeHostRoomSnapshot.hostUserId == currentUserId,
            onBack = { onSetViewingHostRoom(false) },
            onShareHostInvite = {
                SocialShareManager.shareHostServerInvite(
                    context = context,
                    roomTitle = activeHostRoomSnapshot.title,
                    hostAddress = activeHostRoomSnapshot.hostAddress,
                    port = activeHostRoomSnapshot.port,
                    targetTimeText = TimeFormatters.formatClockTime(
                        activeHostRoomSnapshot.targetHour,
                        activeHostRoomSnapshot.targetMinute
                    ),
                    inviteCode = activeHostRoomSnapshot.inviteCode,
                    maxCapacity = activeHostRoomSnapshot.maxCapacity
                )
            },
            onPressSleepNow = onPressSleepNow,
            onCheckInAwake = { onCheckInAwake(activeHostRoomSnapshot.title) },
            onCompleteRoom = onCompleteHostRoom,
            onStopHostServer = onStopHostServer,
            onDisconnectClient = onDisconnectHostServer
        )
        return
    }

    val myRooms = (myRoomsState as? UiState.Success)?.data.orEmpty()
    val openChallenges = (openChallengesState as? UiState.Success)?.data.orEmpty()
    val activeRoom = (myRooms + openChallenges).firstOrNull { it.id == selectedRoomId }

    if (activeRoom != null) {
        BackHandler { onSelectRoom(null) }
        RoomDetailSubScreen(
            room = activeRoom,
            currentUserId = currentUserId,
            membersState = selectedRoomMembersState,
            onBack = { onSelectRoom(null) },
            onShareInvite = {
                SocialShareManager.shareRoomInvite(
                    context = context,
                    roomTitle = activeRoom.title,
                    roomType = activeRoom.roomType,
                    targetTimeText = TimeFormatters.formatClockTime(
                        activeRoom.targetHour.toInt(),
                        activeRoom.targetMinute.toInt()
                    ),
                    inviteCode = activeRoom.inviteCode
                )
            },
            onPressSleepNow = onPressSleepNow,
            onCheckInAwake = { onCheckInAwake(activeRoom.title) },
            onJoinRoom = { onJoinRoom(activeRoom) },
            onLeaveRoom = { onLeaveRoom(activeRoom) },
            onCompleteRoom = { onCompleteRoom(activeRoom) }
        )
        return
    }

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = My Rooms & Duels, 1 = Discover Active
    var showCreateDialog by remember { mutableStateOf(false) }
    var initialCreateType by remember { mutableStateOf("DUEL") }
    var showJoinCodeDialog by remember { mutableStateOf(false) }
    var showStartHostDialog by remember { mutableStateOf(false) }
    var showConnectHostDialog by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Hero Duel & Morning Squad Banner
            item(key = "duel_hero") {
                ChallengeHeroBanner(
                    onStartDuel = {
                        initialCreateType = "DUEL"
                        showCreateDialog = true
                    },
                    onCreateRoom = {
                        initialCreateType = "CHALLENGE"
                        showCreateDialog = true
                    },
                    onJoinByCode = { showJoinCodeDialog = true }
                )
            }

            // Host-Device Room Server Card (Server runs right on the host Android device)
            item(key = "host_device_server_card") {
                HostServerBannerCard(
                    isHostingServer = isHostingServer,
                    activeHostSnapshot = activeHostRoomSnapshot,
                    onOpenStartHostDialog = { showStartHostDialog = true },
                    onOpenConnectHostDialog = { showConnectHostDialog = true },
                    onOpenActiveHostRoom = { onSetViewingHostRoom(true) },
                    onShareHostInvite = { snap ->
                        SocialShareManager.shareHostServerInvite(
                            context = context,
                            roomTitle = snap.title,
                            hostAddress = snap.hostAddress,
                            port = snap.port,
                            targetTimeText = TimeFormatters.formatClockTime(snap.targetHour, snap.targetMinute),
                            inviteCode = snap.inviteCode,
                            maxCapacity = snap.maxCapacity
                        )
                    }
                )
            }

            // Segmented Switcher
            item(key = "room_tabs") {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        modifier = Modifier.testTag("tab_my_rooms")
                    ) {
                        Text("My Rooms (${myRooms.size})")
                    }
                    SegmentedButton(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        modifier = Modifier.testTag("tab_discover_rooms")
                    ) {
                        Text("Active Challenges (${openChallenges.size})")
                    }
                }
            }

            val displayedRooms = if (selectedTab == 0) myRooms else openChallenges
            val currentState = if (selectedTab == 0) myRoomsState else openChallengesState

            when (currentState) {
                is UiState.Loading -> {
                    item(key = "rooms_loading") {
                        Text(
                            text = "Loading morning challenge rooms...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
                is UiState.Error -> {
                    item(key = "rooms_error") {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = currentState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                }
                is UiState.Success -> {
                    if (displayedRooms.isEmpty()) {
                        item(key = "rooms_empty") {
                            Surface(
                                shape = RoundedCornerShape(22.dp),
                                color = MaterialTheme.colorScheme.surface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp))
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(
                                        imageVector = if (selectedTab == 0) Icons.Rounded.Bolt else Icons.Rounded.Groups,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(40.dp)
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(
                                        text = if (selectedTab == 0) "No active rooms or duels yet"
                                        else "No open public challenges yet",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Start a 1v1 Wake-Up Duel or create a Morning Challenge Room and invite your crew!",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else {
                        items(displayedRooms, key = { it.id }) { room ->
                            val isMember = currentUserId in room.memberUids
                            ChallengeRoomCard(
                                room = room,
                                isMember = isMember,
                                onOpenRoom = { onSelectRoom(room.id) },
                                onJoinRoom = { onJoinRoom(room) },
                                onShareInvite = {
                                    SocialShareManager.shareRoomInvite(
                                        context = context,
                                        roomTitle = room.title,
                                        roomType = room.roomType,
                                        targetTimeText = TimeFormatters.formatClockTime(
                                            room.targetHour.toInt(),
                                            room.targetMinute.toInt()
                                        ),
                                        inviteCode = room.inviteCode
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateChallengeDialog(
            initialRoomType = initialCreateType,
            onDismiss = { showCreateDialog = false },
            onCreate = { title, desc, type, hour, minute, grace, autoAlarm ->
                onCreateRoom(title, desc, type, hour, minute, grace, autoAlarm)
                showCreateDialog = false
            }
        )
    }

    if (showJoinCodeDialog) {
        JoinByCodeDialog(
            onDismiss = { showJoinCodeDialog = false },
            onJoin = { code ->
                onJoinByCode(code)
                showJoinCodeDialog = false
            }
        )
    }

    if (showStartHostDialog) {
        StartHostServerDialog(
            onDismiss = { showStartHostDialog = false },
            onStartHost = { title, desc, type, hour, minute, autoAlarm ->
                onStartHostServer(title, desc, type, hour, minute, autoAlarm)
                showStartHostDialog = false
            }
        )
    }

    if (showConnectHostDialog) {
        ConnectHostServerDialog(
            discoveredHosts = discoveredHostServers,
            isScanning = isScanningLan,
            onStartScan = onStartLanScan,
            onStopScan = onStopLanScan,
            onDismiss = { showConnectHostDialog = false },
            onConnect = { ip, port, code ->
                onConnectToHostServer(ip, port, code)
                showConnectHostDialog = false
            }
        )
    }
}

@Composable
private fun ChallengeHeroBanner(
    onStartDuel: () -> Unit,
    onCreateRoom: () -> Unit,
    onJoinByCode: () -> Unit
) {
    val dawnColors = LocalDawnColors.current
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, dawnColors.cardBorder.copy(alpha = 0.7f), RoundedCornerShape(24.dp))
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Image(
                painter = painterResource(id = R.drawable.img_duel_banner_1796599526931),
                contentDescription = "Wake-up duel sunrise beacons banner",
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color(0x990D1221), Color(0xEC0C101B))
                        )
                    )
            )
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Multiplayer Mornings",
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White
                )
                Text(
                    text = "Launch a 1v1 Wake-Up Duel or join a squad room where everyone sees live sleep and wake-up progress.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFD5DEF5)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onStartDuel,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = dawnColors.duelAccent,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("start_duel_button")
                    ) {
                        Icon(Icons.Rounded.Bolt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Wake Duel", maxLines = 1)
                    }
                    FilledTonalButton(
                        onClick = onCreateRoom,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("create_room_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("New Room", maxLines = 1)
                    }
                }
                OutlinedButton(
                    onClick = onJoinByCode,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .testTag("join_by_code_button")
                ) {
                    Icon(Icons.Rounded.Key, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Join Duel / Room with Invite Code", color = Color.White)
                }
            }
        }
    }
}

@Composable
private fun ChallengeRoomCard(
    room: ChallengeRoom,
    isMember: Boolean,
    onOpenRoom: () -> Unit,
    onJoinRoom: () -> Unit,
    onShareInvite: () -> Unit
) {
    val dawnColors = LocalDawnColors.current
    val isDuel = room.roomType == "DUEL"
    val maxCapacity = if (isDuel) 2 else 50
    val progress = if (room.memberCount > 0) room.wokeUpCount.toFloat() / room.memberCount.toFloat() else 0f

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 3.dp,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = if (isDuel) dawnColors.duelAccent.copy(alpha = 0.45f)
                else MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(22.dp)
            )
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onOpenRoom)
            .testTag("room_card_${room.id}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isDuel) dawnColors.duelContainer else MaterialTheme.colorScheme.primaryContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isDuel) Icons.Rounded.Bolt else Icons.Rounded.Groups,
                            contentDescription = null,
                            tint = if (isDuel) dawnColors.duelAccent else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isDuel) "1v1 WAKE DUEL" else "MORNING SQUAD",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isDuel) dawnColors.onDuelContainer else MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }

                Text(
                    text = TimeFormatters.formatClockTime(room.targetHour.toInt(), room.targetMinute.toInt()),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Text(
                text = room.title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            if (room.description.isNotBlank()) {
                Text(
                    text = room.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${room.memberCount}/$maxCapacity challengers • ${room.wokeUpCount} awake",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "CODE: ${room.inviteCode}",
                        style = MaterialTheme.typography.labelMedium,
                        color = dawnColors.awakeAccent
                    )
                }
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    color = dawnColors.awakeAccent,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(4.dp))
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isMember) {
                    FilledTonalButton(
                        onClick = onOpenRoom,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("View Live Progress")
                    }
                } else {
                    Button(
                        onClick = onJoinRoom,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("join_room_btn_${room.id}")
                    ) {
                        Text(if (isDuel) "Accept Duel" else "Join Challenge")
                    }
                }
                IconButton(
                    onClick = onShareInvite,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = "Share room invite",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun RoomDetailSubScreen(
    room: ChallengeRoom,
    currentUserId: String,
    membersState: UiState<List<RoomMemberProgress>>,
    onBack: () -> Unit,
    onShareInvite: () -> Unit,
    onPressSleepNow: () -> Unit,
    onCheckInAwake: () -> Unit,
    onJoinRoom: () -> Unit,
    onLeaveRoom: () -> Unit,
    onCompleteRoom: () -> Unit
) {
    val dawnColors = LocalDawnColors.current
    val isMember = currentUserId in room.memberUids
    val isCreator = room.creatorId == currentUserId
    val members = (membersState as? UiState.Success)?.data.orEmpty()

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "detail_top") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("room_detail_back")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to challenges")
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = room.title,
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Target ${TimeFormatters.formatClockTime(room.targetHour.toInt(), room.targetMinute.toInt())} • Grace ${room.graceMinutes}m • Code ${room.inviteCode}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(onClick = onShareInvite, modifier = Modifier.testTag("room_share_invite_button")) {
                        Icon(Icons.Rounded.Share, contentDescription = "Share invite code", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }

            // Room Quick Actions for Members (or Join button for visitors)
            item(key = "detail_actions") {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (isMember && room.status == "ACTIVE") {
                            Text(
                                text = "Broadcast Your Status to Everyone in Room",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = onPressSleepNow,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = dawnColors.sleepAccent,
                                        contentColor = Color(0xFF0E0B22)
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("room_sleep_now_button")
                                ) {
                                    Icon(Icons.Rounded.Bedtime, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Sleep Now")
                                }
                                Button(
                                    onClick = onCheckInAwake,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = dawnColors.awakeAccent,
                                        contentColor = Color(0xFF00281D)
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("room_awake_checkin_button")
                                ) {
                                    Icon(Icons.Rounded.WbSunny, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("I'm Awake!")
                                }
                            }
                        } else if (!isMember && room.openToJoin && room.status == "ACTIVE") {
                            Button(
                                onClick = onJoinRoom,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                            ) {
                                Text(if (room.roomType == "DUEL") "Accept 1v1 Wake-Up Duel" else "Join This Morning Challenge")
                            }
                        } else {
                            Text(
                                text = "Challenge Completed — Final Results Locked",
                                style = MaterialTheme.typography.titleSmall,
                                color = dawnColors.awakeAccent
                            )
                        }
                    }
                }
            }

            item(key = "members_header") {
                Text(
                    text = "Live Squad Progress (${members.size})",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            when (membersState) {
                is UiState.Loading -> {
                    item { Text("Connecting live progress...", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                is UiState.Error -> {
                    item { Text(membersState.message, color = MaterialTheme.colorScheme.error) }
                }
                is UiState.Success -> {
                    items(members, key = { it.userId }) { member ->
                        MemberProgressRow(member = member, isCurrentUser = member.userId == currentUserId)
                    }
                }
            }

            if (isMember && room.status == "ACTIVE") {
                item(key = "room_footer_controls") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onShareInvite,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Invite Friends")
                        }
                        if (isCreator) {
                            OutlinedButton(
                                onClick = onCompleteRoom,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Complete Room")
                            }
                        } else {
                            OutlinedButton(
                                onClick = onLeaveRoom,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Leave Room")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MemberProgressRow(member: RoomMemberProgress, isCurrentUser: Boolean) {
    val dawnColors = LocalDawnColors.current
    val (statusBg, statusFg, statusLabel) = when (member.status) {
        "AWAKE" -> Triple(dawnColors.awakeContainer, dawnColors.awakeAccent, if (member.onTimeToday) "AWAKE • ON TIME" else "AWAKE")
        "SLEEPING" -> Triple(dawnColors.sleepContainer, dawnColors.sleepAccent, "SLEEPING")
        "SNOOZED" -> Triple(dawnColors.duelContainer, dawnColors.duelAccent, "SNOOZED")
        else -> Triple(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant, "READY")
    }

    val detailLine = when (member.status) {
        "SLEEPING" -> if (member.sleepStartMillis > 0L) {
            "Slept at ${TimeFormatters.formatEpochTime(member.sleepStartMillis)}"
        } else "Resting for morning alarm"
        "AWAKE" -> if (member.wokeUpMillis > 0L) {
            "Checked in awake at ${TimeFormatters.formatEpochTime(member.wokeUpMillis)}"
        } else "Checked in awake"
        "SNOOZED" -> "Hit snooze — catching 5 more minutes"
        else -> "Alarm armed • ${member.onTimeRate}% on-time rate"
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = if (isCurrentUser) 1.5.dp else 1.dp,
                color = if (isCurrentUser) MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                else MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(18.dp)
            )
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(statusBg),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = member.avatarInitials.ifBlank { "DC" },
                    style = MaterialTheme.typography.titleMedium,
                    color = statusFg
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (isCurrentUser) "${member.displayName} (You)" else member.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (member.onTimeToday) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "On time today",
                            tint = dawnColors.awakeAccent,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = detailLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(shape = RoundedCornerShape(8.dp), color = statusBg) {
                        Text(
                            text = statusLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = statusFg,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.LocalFireDepartment,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Text(
                            text = "${member.currentStreak}d",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (member.status == "SLEEPING" || member.postSleepScreenTimeSec > 0L) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PhoneAndroid,
                                    contentDescription = "Post-sleep screen time",
                                    tint = if (member.postSleepScreenTimeSec >= 60L) dawnColors.duelAccent else dawnColors.awakeAccent,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = "Screen ${TimeFormatters.formatDurationSeconds(member.postSleepScreenTimeSec)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CreateChallengeDialog(
    initialRoomType: String,
    onDismiss: () -> Unit,
    onCreate: (String, String, String, Int, Int, Int, Boolean) -> Unit
) {
    var roomType by remember { mutableStateOf(initialRoomType) }
    var title by remember {
        mutableStateOf(
            if (initialRoomType == "DUEL") "6:00 AM Wake-Up Duel" else "5:30 AM Sunrise Club"
        )
    }
    var description by remember { mutableStateOf("No snoozing — first awake wins bragging rights!") }
    var hour by remember { mutableIntStateOf(6) }
    var minute by remember { mutableIntStateOf(0) }
    var autoAlarm by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (roomType == "DUEL") "Start 1v1 Wake-Up Duel" else "Create Challenge Room") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = roomType == "DUEL",
                        onClick = { roomType = "DUEL" },
                        label = { Text("1v1 Duel") }
                    )
                    FilterChip(
                        selected = roomType == "CHALLENGE",
                        onClick = { roomType = "CHALLENGE" },
                        label = { Text("Squad Room (50)") }
                    )
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(60) },
                    label = { Text("Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it.take(180) },
                    label = { Text("Challenge rules / vibe") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Target: ${TimeFormatters.formatClockTime(hour, minute)}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        FilledTonalButton(
                            onClick = {
                                val total = (hour * 60 + minute - 15 + 1440) % 1440
                                hour = total / 60
                                minute = total % 60
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) { Text("-15m") }
                        FilledTonalButton(
                            onClick = {
                                val total = (hour * 60 + minute + 15) % 1440
                                hour = total / 60
                                minute = total % 60
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) { Text("+15m") }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = autoAlarm, onCheckedChange = { autoAlarm = it })
                    Text(
                        text = "Also schedule a matching alarm",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(title, description, roomType, hour, minute, 10, autoAlarm) },
                modifier = Modifier.testTag("confirm_create_challenge")
            ) {
                Text("Create & Get Code")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun JoinByCodeDialog(
    onDismiss: () -> Unit,
    onJoin: (String) -> Unit
) {
    var code by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Join Challenge or Duel") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Enter the invite code shared by your friend (e.g., DUEL7K2P or DAWN9A4M).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.uppercase().take(12) },
                    label = { Text("Invite Code") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("invite_code_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onJoin(code) },
                enabled = code.trim().length >= 4,
                modifier = Modifier.testTag("confirm_join_code")
            ) {
                Text("Join Now")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
