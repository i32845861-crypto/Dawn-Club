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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.LeaderboardEntry
import com.example.data.UiState
import com.example.ui.theme.LocalDawnColors
import com.example.viewmodel.LeaderboardSort

@Composable
fun LeaderboardScreen(
    currentUserId: String,
    leaderboardState: UiState<List<LeaderboardEntry>>,
    selectedSort: LeaderboardSort,
    onSelectSort: (LeaderboardSort) -> Unit,
    onShareRankCard: () -> Unit
) {
    val dawnColors = LocalDawnColors.current
    val entries = (leaderboardState as? UiState.Success)?.data.orEmpty()
    val myRankIdx = entries.indexOfFirst { it.userId == currentUserId }
    val myEntry = entries.getOrNull(myRankIdx)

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
            // Header + Share Rank CTA
            item(key = "lb_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Global Leaderboard",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Ranked by wake-up streak & on-time consistency",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Button(
                        onClick = onShareRankCard,
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier.testTag("leaderboard_share_button")
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Share")
                    }
                }
            }

            // Sort Chips
            item(key = "lb_sort") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = selectedSort == LeaderboardSort.CONSISTENCY,
                        onClick = { onSelectSort(LeaderboardSort.CONSISTENCY) },
                        label = { Text("Consistency") },
                        modifier = Modifier.testTag("sort_consistency")
                    )
                    FilterChip(
                        selected = selectedSort == LeaderboardSort.STREAK,
                        onClick = { onSelectSort(LeaderboardSort.STREAK) },
                        label = { Text("Streak") },
                        modifier = Modifier.testTag("sort_streak")
                    )
                    FilterChip(
                        selected = selectedSort == LeaderboardSort.ON_TIME_RATE,
                        onClick = { onSelectSort(LeaderboardSort.ON_TIME_RATE) },
                        label = { Text("On-Time %") },
                        modifier = Modifier.testTag("sort_ontime")
                    )
                }
            }

            // Current User Pinned Standing Card
            if (myEntry != null) {
                item(key = "my_standing") {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                width = 1.5.dp,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                                shape = RoundedCornerShape(22.dp)
                            )
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                            Color.Transparent
                                        )
                                    )
                                )
                                .padding(16.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "#${myRankIdx + 1}",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${myEntry.displayName} (You)",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "${myEntry.currentStreak}d streak • ${myEntry.onTimeRate}% on-time • ${myEntry.onTimeWakeCount} wins",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = dawnColors.awakeContainer
                                ) {
                                    Text(
                                        text = "${myEntry.consistencyScore} pts",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = dawnColors.awakeAccent,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            when (leaderboardState) {
                is UiState.Loading -> {
                    item {
                        Text(
                            text = "Loading global rankings...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                is UiState.Error -> {
                    item {
                        Text(
                            text = leaderboardState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
                is UiState.Success -> {
                    if (entries.isEmpty()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(22.dp),
                                color = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.EmojiEvents,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(42.dp)
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(
                                        text = "Complete your first wake-up check-in to claim #1!",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    } else {
                        // Top-3 Podium Hero
                        item(key = "top3_podium") {
                            TopThreePodiumCard(entries = entries.take(3))
                        }

                        // Full Ranked List
                        itemsIndexed(entries, key = { _, e -> e.userId }) { index, entry ->
                            LeaderboardRankRow(
                                rank = index + 1,
                                entry = entry,
                                isCurrentUser = entry.userId == currentUserId
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TopThreePodiumCard(entries: List<LeaderboardEntry>) {
    val dawnColors = LocalDawnColors.current
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 4.dp,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(24.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 20.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.Bottom
        ) {
            if (entries.size >= 2) {
                PodiumSlot(
                    rank = 2,
                    entry = entries[1],
                    medalColor = dawnColors.silver,
                    avatarSize = 54,
                    modifier = Modifier.weight(1f)
                )
            }
            if (entries.isNotEmpty()) {
                PodiumSlot(
                    rank = 1,
                    entry = entries[0],
                    medalColor = dawnColors.gold,
                    avatarSize = 68,
                    modifier = Modifier
                        .weight(1.15f)
                        .padding(bottom = 14.dp)
                )
            }
            if (entries.size >= 3) {
                PodiumSlot(
                    rank = 3,
                    entry = entries[2],
                    medalColor = dawnColors.bronze,
                    avatarSize = 54,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun PodiumSlot(
    rank: Int,
    entry: LeaderboardEntry,
    medalColor: Color,
    avatarSize: Int,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (rank == 1) {
            Icon(
                imageVector = Icons.Rounded.EmojiEvents,
                contentDescription = "First place trophy",
                tint = medalColor,
                modifier = Modifier.size(24.dp)
            )
        }
        Box(
            modifier = Modifier
                .size(avatarSize.dp)
                .clip(CircleShape)
                .background(medalColor.copy(alpha = 0.2f))
                .border(2.5.dp, medalColor, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = entry.avatarInitials.ifBlank { "DC" },
                style = MaterialTheme.typography.titleLarge,
                color = medalColor
            )
        }
        Text(
            text = entry.displayName,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = "#$rank • ${entry.currentStreak}d • ${entry.onTimeRate}%",
            style = MaterialTheme.typography.labelSmall,
            color = medalColor
        )
    }
}

@Composable
private fun LeaderboardRankRow(
    rank: Int,
    entry: LeaderboardEntry,
    isCurrentUser: Boolean
) {
    val dawnColors = LocalDawnColors.current
    val rankColor = when (rank) {
        1 -> dawnColors.gold
        2 -> dawnColors.silver
        3 -> dawnColors.bronze
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = if (isCurrentUser) 1.5.dp else 1.dp,
                color = if (isCurrentUser) MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
                else MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(18.dp)
            )
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "$rank",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = rankColor,
                modifier = Modifier.width(30.dp)
            )
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(rankColor.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = entry.avatarInitials.ifBlank { "DC" },
                    style = MaterialTheme.typography.titleSmall,
                    color = rankColor
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isCurrentUser) "${entry.displayName} (You)" else entry.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LinearProgressIndicator(
                        progress = { (entry.onTimeRate.toFloat() / 100f).coerceIn(0f, 1f) },
                        color = dawnColors.awakeAccent,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .weight(1f)
                            .height(5.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                    Text(
                        text = "${entry.onTimeRate}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = dawnColors.awakeAccent
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(horizontalAlignment = Alignment.End) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.LocalFireDepartment,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "${entry.currentStreak}d",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Text(
                    text = "${entry.consistencyScore} pts",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
