package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.GameLevel
import com.example.data.model.GameLevels
import com.example.data.model.LeaderboardEntry
import com.example.data.model.RunnerSkins
import com.example.data.model.UiState
import com.example.ui.theme.BronzeMedal
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.SilverMedal
import com.example.ui.theme.TrophyGold
import com.example.ui.theme.VoltCyan

@Composable
fun LeaderboardScreen(
    selectedBoardId: String,
    currentPlayerName: String,
    leaderboardState: UiState<List<LeaderboardEntry>>,
    onSelectBoard: (String) -> Unit,
    onRunSelectedCourse: (GameLevel) -> Unit,
    modifier: Modifier = Modifier
) {
    val boards = listOf(GameLevels.endless) + GameLevels.stages
    val activeLevel = GameLevels.findById(selectedBoardId)

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        val isCompactHeight = maxHeight < 480.dp

        Column(
            modifier = Modifier
                .widthIn(max = 840.dp)
                .fillMaxSize()
        ) {
            Column(
                modifier = Modifier.padding(
                    start = 20.dp,
                    end = 20.dp,
                    top = if (isCompactHeight) 8.dp else 16.dp,
                    bottom = 4.dp
                )
            ) {
                Text(
                    text = "COURSE RANKINGS",
                    style = MaterialTheme.typography.labelMedium,
                    color = VoltCyan
                )
                Text(
                    text = "Leaderboard",
                    style = if (isCompactHeight) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(boards, key = { it.id }) { level ->
                    val selected = level.id == selectedBoardId
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectBoard(level.id) },
                        label = {
                            Text(
                                text = if (level.number == null) "Endless" else "Stage 0${level.number}",
                                style = MaterialTheme.typography.labelLarge
                            )
                        },
                        modifier = Modifier.testTag("board_chip_${level.id}"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = VoltCyan,
                            selectedLabelColor = DeepNavy
                        )
                    )
                }
            }

            when (leaderboardState) {
                is UiState.Loading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
                is UiState.Error -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                            shape = MaterialTheme.shapes.medium
                        ) {
                            Text(
                                text = leaderboardState.message,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                }
                is UiState.Success -> {
                    val entries = leaderboardState.data
                    if (entries.isEmpty()) {
                        EmptyLeaderboardState(
                            level = activeLevel,
                            onRunCourse = { onRunSelectedCourse(activeLevel) }
                        )
                    } else {
                        val bestMyIndex = entries.indexOfFirst { it.playerName.equals(currentPlayerName, ignoreCase = true) }
                        val bestMyEntry = if (bestMyIndex >= 0) entries[bestMyIndex] else null

                        LazyColumn(
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            item {
                                PodiumShowcase(entries = entries.take(3), compact = isCompactHeight)
                            }

                            if (bestMyEntry != null) {
                                item {
                                    MyRankHighlightCard(rank = bestMyIndex + 1, entry = bestMyEntry)
                                }
                            }

                            itemsIndexed(entries, key = { _, item -> item.entryId }) { index, entry ->
                                LeaderboardRowCard(
                                    rank = index + 1,
                                    entry = entry,
                                    isCurrentPlayer = entry.playerName.equals(currentPlayerName, ignoreCase = true)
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
private fun PodiumShowcase(entries: List<LeaderboardEntry>, compact: Boolean) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), MaterialTheme.shapes.large)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(if (compact) 12.dp else 16.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.Bottom
        ) {
            val second = entries.getOrNull(1)
            val first = entries.getOrNull(0)
            val third = entries.getOrNull(2)

            if (second != null) {
                PodiumColumn(rank = 2, entry = second, medalColor = SilverMedal, heightDp = if (compact) 42 else 64)
            }
            if (first != null) {
                PodiumColumn(rank = 1, entry = first, medalColor = TrophyGold, heightDp = if (compact) 56 else 84)
            }
            if (third != null) {
                PodiumColumn(rank = 3, entry = third, medalColor = BronzeMedal, heightDp = if (compact) 36 else 52)
            }
        }
    }
}

@Composable
private fun PodiumColumn(
    rank: Int,
    entry: LeaderboardEntry,
    medalColor: Color,
    heightDp: Int
) {
    val skin = RunnerSkins.byIndex(entry.runnerSkinIndex)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.widthIn(min = 84.dp, max = 120.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(skin.primaryColor.copy(alpha = 0.24f))
                .border(2.dp, medalColor, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "#$rank",
                style = MaterialTheme.typography.labelMedium,
                color = medalColor
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = entry.playerName,
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = "${entry.score}",
            style = MaterialTheme.typography.labelMedium,
            color = medalColor
        )
        Spacer(Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(heightDp.dp)
                .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                .background(medalColor.copy(alpha = 0.16f))
                .border(1.dp, medalColor.copy(alpha = 0.45f), RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "${entry.distanceMeters}m",
                style = MaterialTheme.typography.labelSmall,
                color = medalColor
            )
        }
    }
}

@Composable
private fun MyRankHighlightCard(rank: Int, entry: LeaderboardEntry) {
    Surface(
        color = VoltCyan.copy(alpha = 0.12f),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, VoltCyan.copy(alpha = 0.45f), MaterialTheme.shapes.medium)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "BEST RECORD: #$rank",
                style = MaterialTheme.typography.labelLarge,
                color = VoltCyan
            )
            Text(
                text = "${entry.score} PTS • ${entry.distanceMeters}m",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White
            )
        }
    }
}

@Composable
private fun LeaderboardRowCard(
    rank: Int,
    entry: LeaderboardEntry,
    isCurrentPlayer: Boolean
) {
    val skin = RunnerSkins.byIndex(entry.runnerSkinIndex)
    val rankColor = when (rank) {
        1 -> TrophyGold
        2 -> SilverMedal
        3 -> BronzeMedal
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        color = if (isCurrentPlayer) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = if (isCurrentPlayer) VoltCyan.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                shape = MaterialTheme.shapes.medium
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "#$rank",
                style = MaterialTheme.typography.titleMedium,
                color = rankColor,
                modifier = Modifier.width(38.dp)
            )
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(skin.primaryColor),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = entry.playerName.take(1).uppercase(),
                    style = MaterialTheme.typography.labelLarge,
                    color = DeepNavy
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.playerName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "${entry.distanceMeters}m • x${entry.maxCombo} combo",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (entry.stars > 0) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Star,
                                contentDescription = null,
                                tint = TrophyGold,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "${entry.stars}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TrophyGold
                            )
                        }
                    }
                }
            }
            Text(
                text = "${entry.score}",
                style = MaterialTheme.typography.titleLarge,
                color = rankColor
            )
        }
    }
}

@Composable
private fun EmptyLeaderboardState(
    level: GameLevel,
    onRunCourse: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(28.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.EmojiEvents,
                contentDescription = null,
                tint = TrophyGold.copy(alpha = 0.7f),
                modifier = Modifier.size(56.dp)
            )
            Text(
                text = "No Runs Recorded Yet",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Run ${level.title} to set the first score on this leaderboard.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(
                onClick = onRunCourse,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("empty_board_run_button"),
                shape = MaterialTheme.shapes.medium
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Run ${level.title}")
            }
        }
    }
}
