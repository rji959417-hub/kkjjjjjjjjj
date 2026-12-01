package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AllInclusive
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.GameLevel
import com.example.data.model.GameLevels
import com.example.data.model.LevelProgress
import com.example.data.model.RunnerSkins
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.EmeraldClear
import com.example.ui.theme.TrophyGold
import com.example.ui.theme.VoltCyan

@Composable
fun HomeScreen(
    profileState: UiState<UserProfile?>,
    progressMapState: UiState<Map<String, LevelProgress>>,
    onLaunchLevel: (GameLevel) -> Unit,
    modifier: Modifier = Modifier
) {
    val profile = (profileState as? UiState.Success)?.data
    val progressMap = (progressMapState as? UiState.Success)?.data ?: emptyMap()
    val highestUnlocked = (profile?.highestUnlockedLevel ?: 1).coerceIn(1, 5)
    val skin = RunnerSkins.byIndex(profile?.runnerSkinIndex ?: 0)

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        val isLandscape = maxWidth > maxHeight
        val heroHeight = if (isLandscape) 136.dp else 176.dp

        LazyColumn(
            modifier = Modifier
                .widthIn(max = 840.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                // Hero Greeting & Career Summary Card
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(heroHeight)
                        .clip(RoundedCornerShape(24.dp))
                        .border(1.dp, skin.primaryColor.copy(alpha = 0.4f), RoundedCornerShape(24.dp))
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_hero_runner),
                        contentDescription = "Stride Rush course banner",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        DeepNavy.copy(alpha = 0.94f),
                                        DeepNavy.copy(alpha = 0.72f),
                                        Color.Transparent
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(if (isLandscape) 16.dp else 20.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(skin.primaryColor)
                            )
                            Text(
                                text = profile?.playerName ?: "Sprinter",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Column {
                            Text(
                                text = "TRACK READY",
                                style = MaterialTheme.typography.labelMedium,
                                color = VoltCyan
                            )
                            Text(
                                text = "Choose Your Course",
                                style = MaterialTheme.typography.headlineMedium,
                                color = Color.White
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            StatPill(label = "RUNS", value = "${profile?.totalRuns ?: 0}")
                            StatPill(label = "DISTANCE", value = "${profile?.totalMeters ?: 0}m")
                            StatPill(label = "STAGES", value = "$highestUnlocked/5")
                        }
                    }
                }
            }

            if (profileState is UiState.Loading && progressMapState is UiState.Loading) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(28.dp))
                    }
                }
            }

            if (profileState is UiState.Error) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = profileState.message,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }

            item {
                val endlessProgress = progressMap[GameLevels.ENDLESS_ID]
                EndlessRushCard(
                    bestScore = endlessProgress?.bestScore ?: profile?.bestEndlessScore ?: 0,
                    bestDistance = endlessProgress?.bestDistanceMeters ?: 0,
                    onPlay = { onLaunchLevel(GameLevels.endless) }
                )
            }

            item {
                Text(
                    text = "OBSTACLE COURSES",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            items(GameLevels.stages, key = { it.id }) { stage ->
                val stageNum = stage.number ?: 1
                val isUnlocked = stageNum <= highestUnlocked
                val progress = progressMap[stage.id]
                ObstacleStageCard(
                    level = stage,
                    isUnlocked = isUnlocked,
                    progress = progress,
                    onLaunch = { if (isUnlocked) onLaunchLevel(stage) }
                )
            }
        }
    }
}

@Composable
private fun StatPill(label: String, value: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color(0xFFA3B3D0)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            color = Color.White
        )
    }
}

@Composable
private fun EndlessRushCard(
    bestScore: Int,
    bestDistance: Int,
    onPlay: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("endless_rush_card")
            .clickable(onClick = onPlay),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            Color(0xFF1A254B),
                            Color(0xFF102A3A)
                        )
                    )
                )
                .border(1.dp, VoltCyan.copy(alpha = 0.45f), MaterialTheme.shapes.large)
                .padding(18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AllInclusive,
                            contentDescription = null,
                            tint = VoltCyan,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "COMPETITIVE RANKED",
                            style = MaterialTheme.typography.labelSmall,
                            color = VoltCyan
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = GameLevels.endless.title,
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White
                    )
                    Text(
                        text = GameLevels.endless.subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = if (bestScore > 0) "BEST: $bestScore PTS • ${bestDistance}m" else "NO RECORD YET",
                        style = MaterialTheme.typography.labelMedium,
                        color = TrophyGold
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Button(
                    onClick = onPlay,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("play_endless_button"),
                    shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = VoltCyan,
                        contentColor = DeepNavy
                    )
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.action_endless_rush),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@Composable
private fun ObstacleStageCard(
    level: GameLevel,
    isUnlocked: Boolean,
    progress: LevelProgress?,
    onLaunch: () -> Unit
) {
    val stars = (progress?.stars ?: 0).coerceIn(0, 3)
    val bestScore = progress?.bestScore ?: 0
    val completed = progress?.completed == true

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("stage_card_${level.id}")
            .clickable(enabled = isUnlocked, onClick = onLaunch),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = if (isUnlocked) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surface.copy(alpha = 0.55f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    width = 1.dp,
                    color = if (isUnlocked) level.trackAccent.copy(alpha = 0.35f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                    shape = MaterialTheme.shapes.large
                )
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        if (isUnlocked) level.trackAccent.copy(alpha = 0.18f)
                        else MaterialTheme.colorScheme.surfaceVariant
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (isUnlocked) {
                    Text(
                        text = "0${level.number ?: 1}",
                        style = MaterialTheme.typography.titleLarge,
                        color = level.trackAccent
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = "Locked stage",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = level.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = if (isUnlocked) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (completed) {
                        Surface(
                            color = EmeraldClear.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "CLEAR",
                                style = MaterialTheme.typography.labelSmall,
                                color = EmeraldClear,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Text(
                    text = "${level.targetMeters}m • ${level.subtitle}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        for (i in 1..3) {
                            Icon(
                                imageVector = if (i <= stars) Icons.Filled.Star else Icons.Outlined.StarBorder,
                                contentDescription = null,
                                tint = if (i <= stars) TrophyGold else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    if (bestScore > 0) {
                        Text(
                            text = "PB: $bestScore",
                            style = MaterialTheme.typography.labelMedium,
                            color = level.trackAccent
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Button(
                onClick = onLaunch,
                enabled = isUnlocked,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("play_${level.id}_button"),
                shape = MaterialTheme.shapes.medium,
                colors = ButtonDefaults.buttonColors(
                    containerColor = level.obstacleAccent,
                    contentColor = Color.White
                ),
                contentPadding = PaddingValues(horizontal = 14.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = "Run ${level.title}"
                )
            }
        }
    }
}
