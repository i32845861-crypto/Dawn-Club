package com.example.ui.screens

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.TimeFormatters
import com.example.hostserver.DiscoveredHostServer
import com.example.hostserver.HostMemberState
import com.example.hostserver.HostNetworkUtils
import com.example.hostserver.HostRoomSnapshot
import com.example.ui.theme.LocalDawnColors

@Composable
fun HostServerBannerCard(
    isHostingServer: Boolean,
    activeHostSnapshot: HostRoomSnapshot?,
    onOpenStartHostDialog: () -> Unit,
    onOpenConnectHostDialog: () -> Unit,
    onOpenActiveHostRoom: () -> Unit,
    onShareHostInvite: (HostRoomSnapshot) -> Unit
) {
    val dawnColors = LocalDawnColors.current
    val localIpPreview = remember { HostNetworkUtils.getLocalIpv4Address() }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = if (activeHostSnapshot != null) dawnColors.awakeContainer.copy(alpha = 0.55f)
        else MaterialTheme.colorScheme.surface,
        tonalElevation = 3.dp,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.5.dp,
                color = if (activeHostSnapshot != null) dawnColors.awakeAccent.copy(alpha = 0.65f)
                else MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
                shape = RoundedCornerShape(22.dp)
            )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(
                            if (activeHostSnapshot != null) dawnColors.awakeAccent.copy(alpha = 0.22f)
                            else MaterialTheme.colorScheme.primaryContainer
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isHostingServer) Icons.Rounded.Dns else Icons.Rounded.Lan,
                        contentDescription = null,
                        tint = if (activeHostSnapshot != null) dawnColors.awakeAccent else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = when {
                                isHostingServer && activeHostSnapshot != null -> "Host Server Running"
                                activeHostSnapshot != null -> "Connected to Host Device"
                                else -> "Host-Device Room Server"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (activeHostSnapshot != null) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = dawnColors.awakeAccent.copy(alpha = 0.22f)
                            ) {
                                Text(
                                    text = "LIVE",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = dawnColors.awakeAccent,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = if (activeHostSnapshot != null) {
                            "${activeHostSnapshot.title} • ${activeHostSnapshot.hostAddress}:${activeHostSnapshot.port} • ${activeHostSnapshot.memberCount}/${activeHostSnapshot.maxCapacity}"
                        } else {
                            "Run the room server right on this device (IP $localIpPreview) for up to 50 challengers on Wi-Fi, or connect to a host's IP."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (activeHostSnapshot != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onOpenActiveHostRoom,
                        shape = RoundedCornerShape(13.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = dawnColors.awakeAccent,
                            contentColor = Color(0xFF00281D)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("open_active_host_room_button")
                    ) {
                        Icon(Icons.Rounded.Wifi, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Open Host Room (${activeHostSnapshot.inviteCode})")
                    }
                    IconButton(
                        onClick = { onShareHostInvite(activeHostSnapshot) },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .testTag("share_host_server_banner_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = "Share host server IP and code",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onOpenStartHostDialog,
                        shape = RoundedCornerShape(13.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("host_on_device_button")
                    ) {
                        Icon(Icons.Rounded.Dns, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Host Here (50)", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onOpenConnectHostDialog,
                        shape = RoundedCornerShape(13.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("connect_host_ip_button")
                    ) {
                        Icon(Icons.Rounded.Radar, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Join Host IP", maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
fun HostRoomDetailSubScreen(
    snapshot: HostRoomSnapshot,
    currentUserId: String,
    isHostingThisRoom: Boolean,
    onBack: () -> Unit,
    onShareHostInvite: () -> Unit,
    onPressSleepNow: () -> Unit,
    onCheckInAwake: () -> Unit,
    onCompleteRoom: () -> Unit,
    onStopHostServer: () -> Unit,
    onDisconnectClient: () -> Unit
) {
    val dawnColors = LocalDawnColors.current
    val progress = if (snapshot.memberCount > 0) {
        snapshot.wokeUpCount.toFloat() / snapshot.memberCount.toFloat()
    } else 0f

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
            item(key = "host_detail_top") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("host_room_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to challenges")
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = snapshot.title,
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Target ${TimeFormatters.formatClockTime(snapshot.targetHour, snapshot.targetMinute)} • Code ${snapshot.inviteCode}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(
                        onClick = onShareHostInvite,
                        modifier = Modifier.testTag("host_room_share_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = "Share host server address",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // Host Server Endpoint & Capacity Telemetry Card
            item(key = "host_server_info") {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = dawnColors.awakeContainer.copy(alpha = 0.5f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, dawnColors.awakeAccent.copy(alpha = 0.6f), RoundedCornerShape(20.dp))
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
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.Dns,
                                    contentDescription = null,
                                    tint = dawnColors.awakeAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isHostingThisRoom) "SERVER RUNNING ON THIS DEVICE"
                                    else "HOSTED BY ${snapshot.hostDisplayName.uppercase()}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = dawnColors.awakeAccent
                                )
                            }
                            Text(
                                text = "${snapshot.memberCount}/${snapshot.maxCapacity}",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "Host Endpoint",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "${snapshot.hostAddress}:${snapshot.port}",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = "Invite Code",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = snapshot.inviteCode,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = dawnColors.awakeAccent
                                    )
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "${snapshot.wokeUpCount} awake • ${snapshot.sleepingCount} sleeping • Capacity ${snapshot.maxCapacity} players",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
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
                    }
                }
            }

            // Live Sleep Now & Awake Check-In Controls
            item(key = "host_detail_actions") {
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
                        if (snapshot.status == "ACTIVE") {
                            Text(
                                text = "Live Host-Server Actions",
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
                                        .testTag("host_room_sleep_now_button")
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
                                        .testTag("host_room_awake_button")
                                ) {
                                    Icon(Icons.Rounded.WbSunny, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("I'm Awake!")
                                }
                            }
                        } else {
                            Text(
                                text = "Host Room Completed — Final Morning Standings",
                                style = MaterialTheme.typography.titleSmall,
                                color = dawnColors.awakeAccent
                            )
                        }
                    }
                }
            }

            item(key = "host_members_header") {
                Text(
                    text = "Connected Challengers (${snapshot.members.size}/${snapshot.maxCapacity})",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            items(snapshot.members, key = { it.userId }) { member ->
                HostMemberProgressRow(
                    member = member,
                    isCurrentUser = member.userId == currentUserId
                )
            }

            // Host / Client Lifecycle Footer Controls
            item(key = "host_footer_controls") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (isHostingThisRoom) {
                        if (snapshot.status == "ACTIVE") {
                            OutlinedButton(
                                onClick = onCompleteRoom,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Text("Complete Room")
                            }
                        }
                        Button(
                            onClick = onStopHostServer,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("stop_host_server_button")
                        ) {
                            Icon(Icons.Rounded.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Stop Server")
                        }
                    } else {
                        OutlinedButton(
                            onClick = onShareHostInvite,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Share IP")
                        }
                        Button(
                            onClick = onDisconnectClient,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("disconnect_host_server_button")
                        ) {
                            Text("Disconnect")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HostMemberProgressRow(member: HostMemberState, isCurrentUser: Boolean) {
    val dawnColors = LocalDawnColors.current
    val (statusBg, statusFg, statusLabel) = when (member.status) {
        "AWAKE" -> Triple(
            dawnColors.awakeContainer,
            dawnColors.awakeAccent,
            if (member.onTimeToday) "AWAKE • ON TIME" else "AWAKE"
        )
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
        "SNOOZED" -> "Hit snooze — 5 min delay"
        else -> "Connected • ${member.onTimeRate}% on-time rate"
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
                        text = buildString {
                            append(member.displayName)
                            if (member.isHost) append(" ★")
                            if (isCurrentUser) append(" (You)")
                        },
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
fun StartHostServerDialog(
    onDismiss: () -> Unit,
    onStartHost: (String, String, String, Int, Int, Boolean) -> Unit
) {
    val localIp = remember { HostNetworkUtils.getLocalIpv4Address() }
    var roomType by remember { mutableStateOf("CHALLENGE") }
    var title by remember { mutableStateOf("6:00 AM Host Room") }
    var description by remember { mutableStateOf("Local host-device server — up to 50 challengers!") }
    var hour by remember { mutableIntStateOf(6) }
    var minute by remember { mutableIntStateOf(0) }
    var autoAlarm by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Host Room Server on Device") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "This device will run the room HTTP server on $localIp:8765 and broadcast on Wi-Fi.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = roomType == "CHALLENGE",
                        onClick = { roomType = "CHALLENGE" },
                        label = { Text("Squad (Max 50)") }
                    )
                    FilterChip(
                        selected = roomType == "DUEL",
                        onClick = { roomType = "DUEL" },
                        label = { Text("1v1 Duel (2)") }
                    )
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(60) },
                    label = { Text("Room Title") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("host_room_title_input")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it.take(180) },
                    label = { Text("Room description") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Wake: ${TimeFormatters.formatClockTime(hour, minute)}",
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
                onClick = { onStartHost(title, description, roomType, hour, minute, autoAlarm) },
                modifier = Modifier.testTag("confirm_start_host_server")
            ) {
                Text("Start Host Server")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun ConnectHostServerDialog(
    discoveredHosts: List<DiscoveredHostServer>,
    isScanning: Boolean,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onDismiss: () -> Unit,
    onConnect: (String, Int, String) -> Unit
) {
    var hostIp by remember { mutableStateOf("") }
    var portText by remember { mutableStateOf("8765") }
    var inviteCode by remember { mutableStateOf("") }

    DisposableEffect(Unit) {
        onStartScan()
        onDispose { onStopScan() }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Connect to Host-Device Server") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isScanning) "Scanning Wi-Fi for hosts..." else "Nearby LAN Hosts",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    TextButton(onClick = onStartScan) {
                        Text("Rescan")
                    }
                }

                if (discoveredHosts.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        discoveredHosts.take(4).forEach { server ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        hostIp = server.hostIp
                                        portText = server.port.toString()
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Wifi,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = server.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = server.endpoint,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = "Tap",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Text(
                        text = "Enter the host device's local IP address (shown on the host screen) and invite code.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                OutlinedTextField(
                    value = hostIp,
                    onValueChange = { hostIp = it.trim().take(45) },
                    label = { Text("Host IP Address (e.g. 192.168.1.42)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("connect_host_ip_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = portText,
                        onValueChange = { portText = it.filter { ch -> ch.isDigit() }.take(5) },
                        label = { Text("Port") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(0.4f)
                    )
                    OutlinedTextField(
                        value = inviteCode,
                        onValueChange = { inviteCode = it.uppercase().take(12) },
                        label = { Text("Invite Code") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(0.6f)
                            .testTag("connect_host_code_input")
                    )
                }
            }
        },
        confirmButton = {
            val portNum = portText.toIntOrNull() ?: 8765
            Button(
                onClick = { onConnect(hostIp, portNum, inviteCode) },
                enabled = hostIp.isNotBlank() && inviteCode.trim().length >= 4,
                modifier = Modifier.testTag("confirm_connect_host_server")
            ) {
                Text("Connect")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
