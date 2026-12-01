package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.GameLevels
import com.example.data.model.LevelProgress
import com.example.data.model.RunnerSkin
import com.example.data.model.RunnerSkins
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.TrophyGold
import com.example.ui.theme.VoltCyan

@Composable
fun ProfileScreen(
    profileState: UiState<UserProfile?>,
    progressMapState: UiState<Map<String, LevelProgress>>,
    isSaving: Boolean,
    feedbackMessage: String?,
    onSaveSettings: (playerName: String, skinIndex: Int, soundEnabled: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val profile = (profileState as? UiState.Success)?.data
    val progressMap = (progressMapState as? UiState.Success)?.data ?: emptyMap()

    var nameInput by remember { mutableStateOf(profile?.playerName ?: "Sprinter") }
    var selectedSkinIndex by remember { mutableIntStateOf(profile?.runnerSkinIndex ?: 0) }
    var soundEnabled by remember { mutableStateOf(profile?.soundEnabled ?: true) }
    var initializedFromProfile by remember { mutableStateOf(false) }

    LaunchedEffect(profile) {
        if (profile != null && !initializedFromProfile) {
            nameInput = profile.playerName
            selectedSkinIndex = profile.runnerSkinIndex.coerceIn(0, RunnerSkins.all.lastIndex)
            soundEnabled = profile.soundEnabled
            initializedFromProfile = true
        }
    }

    val activeSkin = RunnerSkins.byIndex(selectedSkinIndex)
    val totalStars = GameLevels.stages.sumOf { progressMap[it.id]?.stars ?: 0 }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 840.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "RUNNER GEAR & STATS",
                style = MaterialTheme.typography.labelMedium,
                color = VoltCyan
            )
            Text(
                text = "Runner Profile",
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onBackground
            )

            // Runner Skin Preview Card
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, activeSkin.primaryColor.copy(alpha = 0.45f), MaterialTheme.shapes.large)
            ) {
                Row(
                    modifier = Modifier.padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RunnerPreviewBadge(skin = activeSkin, modifier = Modifier.size(86.dp))
                    Spacer(Modifier.width(16.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = activeSkin.name,
                            style = MaterialTheme.typography.titleLarge,
                            color = activeSkin.primaryColor
                        )
                        Text(
                            text = "${profile?.totalRuns ?: 0} Runs • ${profile?.totalMeters ?: 0}m Total",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Filled.Star, contentDescription = null, tint = TrophyGold, modifier = Modifier.size(16.dp))
                            Text(
                                text = "$totalStars / 15 Course Stars",
                                style = MaterialTheme.typography.labelMedium,
                                color = TrophyGold
                            )
                        }
                    }
                }
            }

            // Customization Controls
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { if (it.length <= 24) nameInput = it },
                        label = { Text("Leaderboard Nickname") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("player_name_input")
                    )

                    Text(
                        text = "Runner Suit Colorway",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        RunnerSkins.all.forEach { skin ->
                            val isSelected = skin.index == selectedSkinIndex
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(skin.primaryColor)
                                    .border(
                                        width = if (isSelected) 3.dp else 1.dp,
                                        color = if (isSelected) Color.White else Color.White.copy(alpha = 0.25f),
                                        shape = CircleShape
                                    )
                                    .testTag("skin_swatch_${skin.index}")
                                    .clickable { selectedSkinIndex = skin.index },
                                contentAlignment = Alignment.Center
                            ) {
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = skin.name,
                                        tint = DeepNavy
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("Arcade Sound Effects", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Synthesized jump, orb, and finish audio",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = soundEnabled,
                            onCheckedChange = { soundEnabled = it },
                            modifier = Modifier.testTag("sound_settings_switch")
                        )
                    }

                    if (feedbackMessage != null) {
                        Text(
                            text = feedbackMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = VoltCyan
                        )
                    }

                    Button(
                        onClick = { onSaveSettings(nameInput, selectedSkinIndex, soundEnabled) },
                        enabled = !isSaving,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("save_profile_button"),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = Color.White)
                            Spacer(Modifier.width(8.dp))
                            Text("Saving...")
                        } else {
                            Icon(Icons.Filled.Save, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Save Runner Profile")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RunnerPreviewBadge(
    skin: RunnerSkin,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(DeepNavy)
            .border(1.dp, skin.secondaryColor.copy(alpha = 0.45f), RoundedCornerShape(20.dp)),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width * 0.5f
            val cy = size.height * 0.54f
            val u = size.minDimension / 100f

            // Back limbs
            drawLine(skin.primaryColor.copy(alpha = 0.55f), Offset(cx - 2 * u, cy), Offset(cx - 18 * u, cy + 16 * u), 7 * u, StrokeCap.Round)
            drawLine(skin.primaryColor.copy(alpha = 0.55f), Offset(cx - 18 * u, cy + 16 * u), Offset(cx - 28 * u, cy + 28 * u), 6 * u, StrokeCap.Round)

            // Torso
            drawLine(skin.primaryColor, Offset(cx - 2 * u, cy), Offset(cx + 8 * u, cy - 22 * u), 9 * u, StrokeCap.Round)

            // Front leg
            drawLine(skin.primaryColor, Offset(cx - 2 * u, cy), Offset(cx + 16 * u, cy + 10 * u), 7 * u, StrokeCap.Round)
            drawLine(skin.primaryColor, Offset(cx + 16 * u, cy + 10 * u), Offset(cx + 10 * u, cy + 30 * u), 6 * u, StrokeCap.Round)
            drawLine(skin.secondaryColor, Offset(cx + 10 * u, cy + 30 * u), Offset(cx + 20 * u, cy + 30 * u), 6 * u, StrokeCap.Round)

            // Front arm
            drawLine(skin.primaryColor, Offset(cx + 8 * u, cy - 22 * u), Offset(cx + 22 * u, cy - 10 * u), 6 * u, StrokeCap.Round)

            // Head & visor
            drawCircle(skin.primaryColor, radius = 9 * u, center = Offset(cx + 12 * u, cy - 34 * u))
            drawLine(skin.visorColor, Offset(cx + 13 * u, cy - 35 * u), Offset(cx + 21 * u, cy - 35 * u), 4 * u, StrokeCap.Round)
        }
    }
}
