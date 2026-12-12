package com.example.ui.screens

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.alarm.AlarmToneOption
import com.example.alarm.SoundType
import com.example.ui.theme.LocalDawnColors

@Composable
fun SoundsScreen(
    allTones: List<AlarmToneOption>,
    defaultToneId: String,
    playingToneId: String?,
    onUploadMp3Click: () -> Unit,
    onTogglePreview: (AlarmToneOption) -> Unit,
    onSetDefaultTone: (AlarmToneOption) -> Unit,
    onDeleteCustomTone: (String) -> Unit,
    onTestNotificationWithTone: (AlarmToneOption) -> Unit
) {
    val dawnColors = LocalDawnColors.current
    val customTones = allTones.filter { it.soundType == SoundType.CUSTOM_MP3 }
    val builtInTones = allTones.filter { it.soundType == SoundType.BUILTIN }
    val systemTones = allTones.filter { it.soundType == SoundType.SYSTEM }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Upload Custom MP3 Hero Card
            item(key = "upload_mp3_hero") {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 4.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, dawnColors.awakeAccent.copy(alpha = 0.5f), RoundedCornerShape(24.dp))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        dawnColors.awakeContainer.copy(alpha = 0.7f),
                                        MaterialTheme.colorScheme.surface
                                    )
                                )
                            )
                            .padding(20.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(dawnColors.awakeAccent.copy(alpha = 0.2f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AudioFile,
                                        contentDescription = null,
                                        tint = dawnColors.awakeAccent,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Custom MP3 Alarm Studio",
                                        style = MaterialTheme.typography.headlineSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Upload any MP3 or audio track from your device and play it as a looping alarm notification.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Button(
                                onClick = onUploadMp3Click,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = dawnColors.awakeAccent,
                                    contentColor = Color(0xFF00281D)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("upload_mp3_button")
                            ) {
                                Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Upload Custom MP3 File", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }

            // Uploaded MP3 Library Section
            item(key = "section_custom") {
                Text(
                    text = "Your Uploaded MP3 Tones (${customTones.size})",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            if (customTones.isEmpty()) {
                item(key = "empty_custom_mp3") {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = "No custom MP3 files uploaded yet. Tap Upload Custom MP3 File above to pick any MP3 track.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(customTones, key = { it.id }) { tone ->
                    ToneLibraryRow(
                        tone = tone,
                        isDefault = tone.id == defaultToneId,
                        isPlaying = tone.id == playingToneId,
                        canDelete = true,
                        onTogglePreview = { onTogglePreview(tone) },
                        onSetDefault = { onSetDefaultTone(tone) },
                        onTestAlarm = { onTestNotificationWithTone(tone) },
                        onDelete = { onDeleteCustomTone(tone.id) }
                    )
                }
            }

            // DawnClub Built-In Chimes
            item(key = "section_builtin") {
                Text(
                    text = "DawnClub Sunrise Chimes",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
            items(builtInTones, key = { it.id }) { tone ->
                ToneLibraryRow(
                    tone = tone,
                    isDefault = tone.id == defaultToneId,
                    isPlaying = tone.id == playingToneId,
                    canDelete = false,
                    onTogglePreview = { onTogglePreview(tone) },
                    onSetDefault = { onSetDefaultTone(tone) },
                    onTestAlarm = { onTestNotificationWithTone(tone) },
                    onDelete = {}
                )
            }

            // System Device Ringtones
            if (systemTones.isNotEmpty()) {
                item(key = "section_system") {
                    Text(
                        text = "Device Alarm Ringtones",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
                items(systemTones, key = { it.id }) { tone ->
                    ToneLibraryRow(
                        tone = tone,
                        isDefault = tone.id == defaultToneId,
                        isPlaying = tone.id == playingToneId,
                        canDelete = false,
                        onTogglePreview = { onTogglePreview(tone) },
                        onSetDefault = { onSetDefaultTone(tone) },
                        onTestAlarm = { onTestNotificationWithTone(tone) },
                        onDelete = {}
                    )
                }
            }
        }
    }
}

@Composable
private fun ToneLibraryRow(
    tone: AlarmToneOption,
    isDefault: Boolean,
    isPlaying: Boolean,
    canDelete: Boolean,
    onTogglePreview: () -> Unit,
    onSetDefault: () -> Unit,
    onTestAlarm: () -> Unit,
    onDelete: () -> Unit
) {
    val dawnColors = LocalDawnColors.current
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = if (isDefault) 4.dp else 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = if (isDefault) 1.5.dp else 1.dp,
                color = if (isDefault) MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
                else MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(18.dp)
            )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onTogglePreview,
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(
                            if (isPlaying) dawnColors.awakeAccent
                            else MaterialTheme.colorScheme.primaryContainer
                        )
                        .testTag("preview_tone_${tone.id}")
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Stop tone preview" else "Play tone preview",
                        tint = if (isPlaying) Color(0xFF00281D) else MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = tone.name,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isPlaying) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = "Playing audio",
                                tint = dawnColors.awakeAccent,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    Text(
                        text = tone.subtitle.ifBlank { tone.soundType.wireValue },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (canDelete) {
                    IconButton(onClick = onDelete, modifier = Modifier.size(44.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete uploaded MP3",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isDefault) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Default Tone",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                } else {
                    FilledTonalButton(
                        onClick = onSetDefault,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Set Default")
                    }
                }

                FilledTonalButton(
                    onClick = onTestAlarm,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Test Alarm")
                }
            }
        }
    }
}
