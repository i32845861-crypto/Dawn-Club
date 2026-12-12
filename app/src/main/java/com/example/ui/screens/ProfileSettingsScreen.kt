package com.example.ui.screens

import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.alarm.PostSleepScreenStats
import com.example.data.LeaderboardEntry
import com.example.data.TimeFormatters
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.ui.theme.LocalDawnColors

@Composable
fun ProfileSettingsScreen(
    userEmail: String?,
    profileState: UiState<UserProfile?>,
    myLeaderboardEntryState: UiState<LeaderboardEntry?>,
    postSleepScreenStats: PostSleepScreenStats,
    darkThemeEnabled: Boolean,
    canScheduleExactAlarms: Boolean,
    onBack: () -> Unit,
    onSaveProfileSettings: (String, String, Int, Int, Int, Int) -> Unit,
    onToggleLeaderboardVisibility: (Boolean) -> Unit,
    onToggleTrackPostSleepScreenTime: (Boolean) -> Unit,
    onToggleDarkTheme: (Boolean) -> Unit,
    onOpenSoundStudio: () -> Unit,
    onShareMorningCard: () -> Unit,
    onSignOut: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val dawnColors = LocalDawnColors.current
    val profile = (profileState as? UiState.Success)?.data
    val leaderboardEntry = (myLeaderboardEntryState as? UiState.Success)?.data

    var displayName by remember { mutableStateOf(profile?.displayName ?: "Early Riser") }
    var avatarInitials by remember { mutableStateOf(profile?.avatarInitials ?: "ER") }
    var bedtimeHour by remember { mutableIntStateOf(profile?.bedtimeHour?.toInt() ?: 22) }
    var bedtimeMinute by remember { mutableIntStateOf(profile?.bedtimeMinute?.toInt() ?: 30) }
    var wakeHour by remember { mutableIntStateOf(profile?.wakeHour?.toInt() ?: 6) }
    var wakeMinute by remember { mutableIntStateOf(profile?.wakeMinute?.toInt() ?: 30) }

    LaunchedEffect(
        profile?.displayName,
        profile?.avatarInitials,
        profile?.bedtimeHour,
        profile?.bedtimeMinute,
        profile?.wakeHour,
        profile?.wakeMinute
    ) {
        if (profile != null) {
            displayName = profile.displayName
            avatarInitials = profile.avatarInitials
            bedtimeHour = profile.bedtimeHour.toInt()
            bedtimeMinute = profile.bedtimeMinute.toInt()
            wakeHour = profile.wakeHour.toInt()
            wakeMinute = profile.wakeMinute.toInt()
        }
    }

    val hasUnsavedChanges = remember(
        profile,
        displayName,
        avatarInitials,
        bedtimeHour,
        bedtimeMinute,
        wakeHour,
        wakeMinute
    ) {
        if (profile == null) false
        else displayName.trim() != profile.displayName ||
            avatarInitials.trim().uppercase() != profile.avatarInitials ||
            bedtimeHour != profile.bedtimeHour.toInt() ||
            bedtimeMinute != profile.bedtimeMinute.toInt() ||
            wakeHour != profile.wakeHour.toInt() ||
            wakeMinute != profile.wakeMinute.toInt()
    }

    val plannedRestMinutes = remember(bedtimeHour, bedtimeMinute, wakeHour, wakeMinute) {
        val bedTotal = bedtimeHour * 60 + bedtimeMinute
        val wakeTotal = wakeHour * 60 + wakeMinute
        val diff = (wakeTotal - bedTotal + 1440) % 1440
        if (diff == 0) 1440L else diff.toLong()
    }

    val publicVisible = leaderboardEntry?.publicVisible ?: true

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header Row
            item(key = "profile_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("profile_settings_back")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.profile_settings),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onShareMorningCard,
                        modifier = Modifier.testTag("profile_share_card_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = "Share morning streak card",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // 1. Profile Hero & Stats Card
            item(key = "profile_hero") {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 4.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, dawnColors.cardBorder.copy(alpha = 0.7f), RoundedCornerShape(24.dp))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                                        MaterialTheme.colorScheme.surface
                                    )
                                )
                            )
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(CircleShape)
                                    .background(
                                        Brush.linearGradient(
                                            colors = listOf(
                                                MaterialTheme.colorScheme.primary,
                                                dawnColors.duelAccent
                                            )
                                        )
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = avatarInitials.trim().uppercase().ifBlank { "DC" },
                                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                    color = Color(0xFF150D02)
                                )
                            }
                            Spacer(modifier = Modifier.width(16.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = displayName.trim().ifBlank { "Early Riser" },
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (!userEmail.isNullOrBlank()) {
                                    Text(
                                        text = userEmail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = dawnColors.awakeContainer
                                ) {
                                    Text(
                                        text = "Consistency Score ${profile?.consistencyScore ?: 0}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = dawnColors.awakeAccent,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ProfileStatPill(
                                label = "Current Streak",
                                value = "${profile?.currentStreak ?: 0}d",
                                accent = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                            ProfileStatPill(
                                label = "Best Streak",
                                value = "${profile?.bestStreak ?: 0}d",
                                accent = dawnColors.gold,
                                modifier = Modifier.weight(1f)
                            )
                            ProfileStatPill(
                                label = "On-Time",
                                value = "${profile?.onTimeRatePercent ?: 100}%",
                                accent = dawnColors.awakeAccent,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // 2. Identity & Sleep Schedule Form Card
            item(key = "profile_identity_schedule") {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        SectionTitleRow(
                            icon = Icons.Rounded.Person,
                            title = "Identity & Morning Schedule"
                        )

                        OutlinedTextField(
                            value = displayName,
                            onValueChange = { displayName = it.take(40) },
                            label = { Text("Display Name") },
                            supportingText = { Text("Shown in challenge rooms and global leaderboard") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("profile_display_name_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = avatarInitials,
                                onValueChange = { raw ->
                                    avatarInitials = raw.uppercase().filter { it.isLetterOrDigit() }.take(3)
                                },
                                label = { Text("Avatar Monogram") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("profile_initials_input")
                            )
                            FilledTonalButton(
                                onClick = {
                                    avatarInitials = TimeFormatters.initialsFromName(displayName)
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .height(54.dp)
                                    .testTag("profile_auto_initials_button")
                            ) {
                                Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Auto")
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        // Target Bedtime Stepper
                        ScheduleStepperRow(
                            icon = Icons.Rounded.Bedtime,
                            iconTint = dawnColors.sleepAccent,
                            label = "Target Bedtime",
                            timeText = TimeFormatters.formatClockTime(bedtimeHour, bedtimeMinute),
                            onDecrement = {
                                val total = (bedtimeHour * 60 + bedtimeMinute - 15 + 1440) % 1440
                                bedtimeHour = total / 60
                                bedtimeMinute = total % 60
                            },
                            onIncrement = {
                                val total = (bedtimeHour * 60 + bedtimeMinute + 15) % 1440
                                bedtimeHour = total / 60
                                bedtimeMinute = total % 60
                            }
                        )

                        // Target Wake Time Stepper
                        ScheduleStepperRow(
                            icon = Icons.Rounded.WbSunny,
                            iconTint = MaterialTheme.colorScheme.primary,
                            label = "Target Wake-Up",
                            timeText = TimeFormatters.formatClockTime(wakeHour, wakeMinute),
                            onDecrement = {
                                val total = (wakeHour * 60 + wakeMinute - 15 + 1440) % 1440
                                wakeHour = total / 60
                                wakeMinute = total % 60
                            },
                            onIncrement = {
                                val total = (wakeHour * 60 + wakeMinute + 15) % 1440
                                wakeHour = total / 60
                                wakeMinute = total % 60
                            }
                        )

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = dawnColors.sleepContainer.copy(alpha = 0.65f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Planned sleep goal",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = dawnColors.onSleepContainer
                                )
                                Text(
                                    text = TimeFormatters.formatDurationMinutes(plannedRestMinutes),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = dawnColors.sleepAccent
                                )
                            }
                        }

                        Button(
                            onClick = {
                                onSaveProfileSettings(
                                    displayName,
                                    avatarInitials,
                                    bedtimeHour,
                                    bedtimeMinute,
                                    wakeHour,
                                    wakeMinute
                                )
                            },
                            enabled = displayName.trim().isNotEmpty() && hasUnsavedChanges,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("save_profile_settings_button")
                        ) {
                            Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (hasUnsavedChanges) "Save Profile Changes" else "All Changes Saved")
                        }
                    }
                }
            }

            // 3. Privacy, Tracking & Appearance Preferences
            item(key = "profile_preferences") {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        SectionTitleRow(
                            icon = Icons.Rounded.EmojiEvents,
                            title = "Privacy, Tracking & Appearance"
                        )

                        PreferenceToggleRow(
                            icon = Icons.Rounded.Public,
                            iconTint = dawnColors.awakeAccent,
                            title = "Public Global Leaderboard",
                            subtitle = "Show your streak and on-time rate on the global ranks",
                            checked = publicVisible,
                            onCheckedChange = onToggleLeaderboardVisibility,
                            testTag = "profile_leaderboard_visibility_switch"
                        )

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        PreferenceToggleRow(
                            icon = Icons.Rounded.PhoneAndroid,
                            iconTint = MaterialTheme.colorScheme.primary,
                            title = "Post-Sleep Screen Time",
                            subtitle = "Track screen-on time after pressing Sleep Now",
                            checked = postSleepScreenStats.optionEnabled,
                            onCheckedChange = onToggleTrackPostSleepScreenTime,
                            testTag = "profile_screen_time_switch"
                        )

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        PreferenceToggleRow(
                            icon = Icons.Rounded.DarkMode,
                            iconTint = dawnColors.sleepAccent,
                            title = "Dark Twilight Theme",
                            subtitle = "Switch between Dark Twilight and Warm Dawn Light mode",
                            checked = darkThemeEnabled,
                            onCheckedChange = onToggleDarkTheme,
                            testTag = "profile_dark_theme_switch"
                        )
                    }
                }
            }

            // 4. Alarm Sound & System Readiness
            item(key = "profile_alarm_readiness") {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        SectionTitleRow(
                            icon = Icons.Rounded.MusicNote,
                            title = "Alarm Audio & Permissions"
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Default Alarm Tone",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = profile?.preferredToneName?.ifBlank { "Solar Rise" } ?: "Solar Rise",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            FilledTonalButton(
                                onClick = onOpenSoundStudio,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.testTag("profile_open_sound_studio_button")
                            ) {
                                Text("Change Tone")
                            }
                        }

                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (canScheduleExactAlarms) Icons.Rounded.CheckCircle
                                    else Icons.Rounded.NotificationsActive,
                                    contentDescription = null,
                                    tint = if (canScheduleExactAlarms) dawnColors.awakeAccent
                                    else dawnColors.duelAccent,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Exact Alarm Access",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = if (canScheduleExactAlarms) "Enabled for down-to-the-second wake-up duels"
                                        else "Grant exact alarm access in system settings",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (!canScheduleExactAlarms) {
                                    TextButton(
                                        onClick = {
                                            runCatching {
                                                context.startActivity(
                                                    Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                                                )
                                            }
                                        }
                                    ) {
                                        Text("Enable")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 5. Account & Sign Out
            item(key = "profile_account_actions") {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Account",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Signed in with Google${if (!userEmail.isNullOrBlank()) " ($userEmail)" else ""}. Your alarms, streaks, and rooms sync securely to your cloud profile.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = onSignOut,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("profile_sign_out_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Logout,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Sign Out")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitleRow(icon: ImageVector, title: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun ProfileStatPill(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = accent
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ScheduleStepperRow(
    icon: ImageVector,
    iconTint: Color,
    label: String,
    timeText: String,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = timeText,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilledTonalButton(
                onClick = onDecrement,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text("-15m")
            }
            FilledTonalButton(
                onClick = onIncrement,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text("+15m")
            }
        }
    }
}

@Composable
private fun PreferenceToggleRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = MaterialTheme.colorScheme.primary
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}
