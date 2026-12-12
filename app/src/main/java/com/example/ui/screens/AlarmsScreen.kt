package com.example.ui.screens

import android.content.Intent
import android.os.Build
import android.provider.Settings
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import com.example.alarm.AlarmToneOption
import com.example.alarm.PostSleepScreenStats
import com.example.alarm.SoundType
import com.example.data.AlarmItem
import com.example.data.SleepLog
import com.example.data.TimeFormatters
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.ui.theme.LocalDawnColors
import kotlinx.coroutines.delay
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlarmsScreen(
    profileState: UiState<UserProfile?>,
    alarmsState: UiState<List<AlarmItem>>,
    sleepLogsState: UiState<List<SleepLog>>,
    allTones: List<AlarmToneOption>,
    playingToneId: String?,
    defaultTone: AlarmToneOption,
    canScheduleExactAlarms: Boolean,
    postSleepScreenStats: PostSleepScreenStats,
    onToggleTrackPostSleepScreenTime: (Boolean) -> Unit,
    onPressSleepNow: () -> Unit,
    onCheckInAwake: () -> Unit,
    onShareMorningWin: () -> Unit,
    onSaveAlarm: (String?, String, Int, Int, List<Int>, AlarmToneOption, Boolean) -> Unit,
    onToggleAlarm: (AlarmItem, Boolean) -> Unit,
    onDeleteAlarm: (String) -> Unit,
    onTriggerTestAlarm: (AlarmItem?) -> Unit,
    onToggleTonePreview: (AlarmToneOption) -> Unit,
    onStopTonePreview: () -> Unit,
    onUploadMp3Requested: () -> Unit
) {
    val context = LocalContext.current
    val dawnColors = LocalDawnColors.current
    var nowMillis by remember { mutableStateOf(System.currentTimeMillis()) }
    var editingAlarm by remember { mutableStateOf<AlarmItem?>(null) }
    var showAlarmEditor by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(1000L)
        }
    }

    val cal = remember(nowMillis) {
        Calendar.getInstance().apply { timeInMillis = nowMillis }
    }
    val (clockDigits, clockAmPm) = TimeFormatters.formatClockDigits(
        cal.get(Calendar.HOUR_OF_DAY),
        cal.get(Calendar.MINUTE)
    )

    val profile = (profileState as? UiState.Success)?.data
    val alarms = (alarmsState as? UiState.Success)?.data.orEmpty()
    val sleepLogs = (sleepLogsState as? UiState.Success)?.data.orEmpty()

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
            // 1. Live Sunrise Clock + Streak Hero Banner
            item(key = "hero_clock") {
                SunriseClockHeroCard(
                    clockDigits = clockDigits,
                    clockAmPm = clockAmPm,
                    profile = profile,
                    nextAlarm = alarms.firstOrNull { it.enabled },
                    onShareMorningWin = onShareMorningWin,
                    onTestAlarm = { onTriggerTestAlarm(alarms.firstOrNull { it.enabled }) }
                )
            }

            // 2. Sleep Now / Wake-Up Live Status Action Card + Post-Sleep Screen Time
            item(key = "sleep_now_card") {
                SleepNowActionCard(
                    profile = profile,
                    nextAlarm = alarms.firstOrNull { it.enabled },
                    postSleepScreenStats = postSleepScreenStats,
                    onToggleTrackPostSleepScreenTime = onToggleTrackPostSleepScreenTime,
                    onPressSleepNow = onPressSleepNow,
                    onCheckInAwake = onCheckInAwake
                )
            }

            // Optional Exact Alarm permission hint on Android 12+
            if (!canScheduleExactAlarms && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                item(key = "exact_alarm_hint") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsActive,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Enable Exact Alarms",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = "Grant exact alarm access for down-to-the-second wake-up duels.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                )
                            }
                            TextButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM))
                                    }
                                }
                            ) {
                                Text("Enable")
                            }
                        }
                    }
                }
            }

            // 3. Alarms Section Header
            item(key = "alarms_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Your Alarms",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "${alarms.count { it.enabled }} active • Custom MP3 & challenge-synced",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    FilledTonalButton(
                        onClick = {
                            editingAlarm = null
                            showAlarmEditor = true
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.testTag("add_alarm_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("New Alarm")
                    }
                }
            }

            // 4. Alarms List or Empty State
            when (alarmsState) {
                is UiState.Loading -> {
                    item(key = "alarms_loading") {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(100.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "Syncing your alarms...",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                is UiState.Error -> {
                    item(key = "alarms_error") {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = alarmsState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                }
                is UiState.Success -> {
                    if (alarms.isEmpty()) {
                        item(key = "alarms_empty") {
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
                                        imageVector = Icons.Rounded.Alarm,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(42.dp)
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(
                                        text = "No alarms scheduled yet",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Create your first alarm with a custom MP3 track or join a morning challenge to sync automatically.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.height(14.dp))
                                    Button(
                                        onClick = {
                                            editingAlarm = null
                                            showAlarmEditor = true
                                        },
                                        shape = RoundedCornerShape(14.dp)
                                    ) {
                                        Icon(Icons.Rounded.Add, contentDescription = null)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Create First Alarm")
                                    }
                                }
                            }
                        }
                    } else {
                        items(alarms, key = { it.id }) { alarm ->
                            AlarmCard(
                                alarm = alarm,
                                onClick = {
                                    editingAlarm = alarm
                                    showAlarmEditor = true
                                },
                                onToggle = { enabled -> onToggleAlarm(alarm, enabled) },
                                onTestNow = { onTriggerTestAlarm(alarm) },
                                onDelete = { onDeleteAlarm(alarm.id) }
                            )
                        }
                    }
                }
            }

            // 5. Recent Sleep & Wake Consistency History
            if (sleepLogs.isNotEmpty()) {
                item(key = "sleep_history_header") {
                    Text(
                        text = "Recent Mornings",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
                items(sleepLogs.take(5), key = { it.id }) { log ->
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (log.onTime) dawnColors.awakeContainer
                                        else dawnColors.duelContainer
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (log.onTime) Icons.Rounded.WbSunny else Icons.Rounded.Bedtime,
                                    contentDescription = null,
                                    tint = if (log.onTime) dawnColors.awakeAccent else dawnColors.duelAccent,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${log.dateKey} • Awake at ${TimeFormatters.formatEpochTime(log.actualWakeMillis)}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Rested ${TimeFormatters.formatDurationMinutes(log.sleepDurationMinutes)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (log.onTime) dawnColors.awakeContainer else dawnColors.duelContainer
                            ) {
                                Text(
                                    text = if (log.onTime) "ON TIME" else "SNOOZED",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (log.onTime) dawnColors.awakeAccent else dawnColors.duelAccent,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAlarmEditor) {
        AlarmEditorSheet(
            initialAlarm = editingAlarm,
            allTones = allTones,
            defaultTone = defaultTone,
            playingToneId = playingToneId,
            onDismiss = {
                onStopTonePreview()
                showAlarmEditor = false
            },
            onSave = { label, hour, minute, days, tone, vibrate ->
                onStopTonePreview()
                onSaveAlarm(editingAlarm?.id, label, hour, minute, days, tone, vibrate)
                showAlarmEditor = false
            },
            onTogglePreview = onToggleTonePreview,
            onUploadMp3Requested = onUploadMp3Requested
        )
    }
}

@Composable
private fun SunriseClockHeroCard(
    clockDigits: String,
    clockAmPm: String,
    profile: UserProfile?,
    nextAlarm: AlarmItem?,
    onShareMorningWin: () -> Unit,
    onTestAlarm: () -> Unit
) {
    val dawnColors = LocalDawnColors.current
    Surface(
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 4.dp,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, dawnColors.cardBorder.copy(alpha = 0.65f), RoundedCornerShape(26.dp))
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Image(
                painter = painterResource(id = R.drawable.img_dawn_hero_1796599525923),
                contentDescription = "Sunrise background",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .matchParentSize()
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xAA0C101B),
                                Color(0xCC0E1322),
                                Color(0xF00C101B)
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LocalFireDepartment,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "${profile?.currentStreak ?: 0}d Streak • ${profile?.onTimeRatePercent ?: 100}% On-Time",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFFFFE5BE)
                            )
                        }
                    }

                    IconButton(
                        onClick = onShareMorningWin,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.12f))
                            .testTag("hero_share_win_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = "Share morning streak card",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = clockDigits,
                        style = MaterialTheme.typography.displayLarge,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = clockAmPm,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (nextAlarm != null) {
                            "Next alarm ${TimeFormatters.formatClockTime(nextAlarm.hour.toInt(), nextAlarm.minute.toInt())} • ${nextAlarm.soundName}"
                        } else {
                            "No alarm armed yet — tap New Alarm"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFD0D9EF),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    OutlinedButton(
                        onClick = onTestAlarm,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("test_alarm_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "Test",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SleepNowActionCard(
    profile: UserProfile?,
    nextAlarm: AlarmItem?,
    postSleepScreenStats: PostSleepScreenStats,
    onToggleTrackPostSleepScreenTime: (Boolean) -> Unit,
    onPressSleepNow: () -> Unit,
    onCheckInAwake: () -> Unit
) {
    val dawnColors = LocalDawnColors.current
    val sleepingNow = profile?.sleepingNow == true
    val showLiveScreenStats = postSleepScreenStats.optionEnabled &&
        (sleepingNow || postSleepScreenStats.sessionActive)
    val lastRecordedScreenSec = profile?.postSleepScreenTimeSec ?: 0L

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = if (sleepingNow) dawnColors.sleepContainer else MaterialTheme.colorScheme.surface,
        tonalElevation = 3.dp,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.5.dp,
                color = if (sleepingNow) dawnColors.sleepAccent.copy(alpha = 0.7f)
                else MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(22.dp)
            )
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (sleepingNow) dawnColors.sleepAccent.copy(alpha = 0.25f)
                            else dawnColors.sleepContainer
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (sleepingNow) Icons.Rounded.Bedtime else Icons.Rounded.WbSunny,
                        contentDescription = null,
                        tint = if (sleepingNow) dawnColors.sleepAccent else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (sleepingNow) "Sleeping Now" else "Ready for Bedtime?",
                        style = MaterialTheme.typography.titleMedium,
                        color = if (sleepingNow) dawnColors.onSleepContainer else MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (sleepingNow) {
                            "Logged sleep at ${TimeFormatters.formatEpochTime(profile?.lastSleepStartMillis ?: 0L)} • Visible to your challenge rooms"
                        } else if (nextAlarm != null) {
                            "Tap Sleep Now to update your sleep time & broadcast to your squad before ${TimeFormatters.formatClockTime(nextAlarm.hour.toInt(), nextAlarm.minute.toInt())}"
                        } else {
                            "Tap Sleep Now to log bedtime and update your live status in active rooms"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (sleepingNow) dawnColors.onSleepContainer.copy(alpha = 0.85f)
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Toggleable Option: Show Screen Time After Pressing Sleep Now
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = if (sleepingNow) 0.55f else 0.75f),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PhoneAndroid,
                            contentDescription = null,
                            tint = if (postSleepScreenStats.optionEnabled) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Show post-sleep screen time",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Track phone screen-on time after pressing Sleep Now",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = postSleepScreenStats.optionEnabled,
                            onCheckedChange = onToggleTrackPostSleepScreenTime,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                checkedTrackColor = MaterialTheme.colorScheme.primary
                            ),
                            modifier = Modifier.testTag("toggle_post_sleep_screen_time")
                        )
                    }

                    if (showLiveScreenStats) {
                        val isActiveNow = postSleepScreenStats.screenCurrentlyOn
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (isActiveNow) dawnColors.duelContainer.copy(alpha = 0.7f)
                                    else dawnColors.awakeContainer.copy(alpha = 0.65f)
                                )
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "SCREEN TIME SINCE SLEEP NOW",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = TimeFormatters.formatDurationSeconds(postSleepScreenStats.totalScreenTimeSeconds),
                                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (isActiveNow) dawnColors.duelAccent else dawnColors.awakeAccent,
                                    modifier = Modifier.testTag("post_sleep_screen_time_value")
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (isActiveNow) dawnColors.duelAccent.copy(alpha = 0.22f)
                                    else dawnColors.awakeAccent.copy(alpha = 0.22f)
                                ) {
                                    Text(
                                        text = if (isActiveNow) "SCREEN ON" else "RESTING",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isActiveNow) dawnColors.duelAccent else dawnColors.awakeAccent,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = "${postSleepScreenStats.screenWakeCount} screen wakes",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else if (postSleepScreenStats.optionEnabled && lastRecordedScreenSec > 0L) {
                        Text(
                            text = "Last post-sleep screen time: ${TimeFormatters.formatDurationSeconds(lastRecordedScreenSec)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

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
                        .testTag("sleep_now_button")
                ) {
                    Icon(Icons.Rounded.Bedtime, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (sleepingNow) "Update Sleep Time" else "Sleep Now",
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                if (sleepingNow) {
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
                            .testTag("im_awake_button")
                    ) {
                        Icon(Icons.Rounded.WbSunny, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("I'm Awake!", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun AlarmCard(
    alarm: AlarmItem,
    onClick: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onTestNow: () -> Unit,
    onDelete: () -> Unit
) {
    val dawnColors = LocalDawnColors.current
    val (digits, amPm) = TimeFormatters.formatClockDigits(alarm.hour.toInt(), alarm.minute.toInt())

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = if (alarm.enabled) 4.dp else 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = if (alarm.enabled) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                else MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(22.dp)
            )
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
            .testTag("alarm_card_${alarm.id}")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = digits,
                        style = MaterialTheme.typography.displaySmall,
                        color = if (alarm.enabled) MaterialTheme.colorScheme.onSurface
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = amPm,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (alarm.enabled) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }

                Switch(
                    checked = alarm.enabled,
                    onCheckedChange = onToggle,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                        checkedTrackColor = MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier.testTag("alarm_switch_${alarm.id}")
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = alarm.label.ifBlank { "Morning Alarm" },
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (alarm.soundType == SoundType.CUSTOM_MP3.wireValue) {
                            dawnColors.awakeContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = if (alarm.soundType == SoundType.CUSTOM_MP3.wireValue) {
                                    dawnColors.awakeAccent
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = alarm.soundName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Text(
                        text = TimeFormatters.formatRepeatDays(alarm.repeatDays),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row {
                    IconButton(onClick = onTestNow, modifier = Modifier.size(40.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = "Test alarm now",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(40.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete alarm",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AlarmEditorSheet(
    initialAlarm: AlarmItem?,
    allTones: List<AlarmToneOption>,
    defaultTone: AlarmToneOption,
    playingToneId: String?,
    onDismiss: () -> Unit,
    onSave: (String, Int, Int, List<Int>, AlarmToneOption, Boolean) -> Unit,
    onTogglePreview: (AlarmToneOption) -> Unit,
    onUploadMp3Requested: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val timePickerState = rememberTimePickerState(
        initialHour = initialAlarm?.hour?.toInt() ?: 6,
        initialMinute = initialAlarm?.minute?.toInt() ?: 30,
        is24Hour = false
    )
    var label by remember(initialAlarm) { mutableStateOf(initialAlarm?.label ?: "Morning Rise") }
    var selectedDays by remember(initialAlarm) {
        mutableStateOf(initialAlarm?.repeatDays?.map { it.toInt() } ?: listOf(1, 2, 3, 4, 5))
    }
    var vibrate by remember(initialAlarm) { mutableStateOf(initialAlarm?.vibrate ?: true) }
    var selectedTone by remember(initialAlarm, allTones) {
        mutableStateOf(
            allTones.firstOrNull { it.name == initialAlarm?.soundName }
                ?: defaultTone
        )
    }

    val dayChips = listOf(1 to "M", 2 to "T", 3 to "W", 4 to "T", 5 to "F", 6 to "S", 7 to "S")

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            contentPadding = PaddingValues(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Text(
                    text = if (initialAlarm == null) "Create Alarm" else "Edit Alarm",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            item {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    TimePicker(state = timePickerState)
                }
            }

            item {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it.take(60) },
                    label = { Text("Alarm label") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("alarm_label_input")
                )
            }

            item {
                Text(
                    text = "Repeat Days",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    dayChips.forEach { (dayNum, shortLabel) ->
                        val active = dayNum in selectedDays
                        FilterChip(
                            selected = active,
                            onClick = {
                                selectedDays = if (active) selectedDays - dayNum else selectedDays + dayNum
                            },
                            label = { Text(shortLabel) }
                        )
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Alarm Sound / Custom MP3",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    TextButton(onClick = onUploadMp3Requested) {
                        Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Upload MP3")
                    }
                }
            }

            items(allTones.take(10), key = { it.id }) { tone ->
                val isSelected = selectedTone.id == tone.id
                val isPlaying = playingToneId == tone.id
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { selectedTone = tone }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = if (isSelected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tone.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = tone.subtitle.ifBlank { tone.soundType.wireValue },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { onTogglePreview(tone) }) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                contentDescription = if (isPlaying) "Stop preview" else "Preview sound",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Vibrate on ring",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Switch(checked = vibrate, onCheckedChange = { vibrate = it })
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                    ) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = {
                            onSave(
                                label,
                                timePickerState.hour,
                                timePickerState.minute,
                                selectedDays,
                                selectedTone,
                                vibrate
                            )
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("save_alarm_button")
                    ) {
                        Text("Save Alarm")
                    }
                }
            }
        }
    }
}
