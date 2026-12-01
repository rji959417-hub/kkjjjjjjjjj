package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.audio.ArcadeSoundEngine
import com.example.data.model.GameLevel
import com.example.data.model.GameLevels
import com.example.data.model.RunSubmitOutcome
import com.example.data.model.RunnerSkin
import com.example.game.EngineEvent
import com.example.game.GameStatus
import com.example.game.RunnerCanvas
import com.example.game.RunnerEngine
import com.example.game.RunnerSnapshot
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.EmeraldClear
import com.example.ui.theme.TrophyGold
import com.example.ui.theme.VoltCyan

@Composable
fun GameScreen(
    level: GameLevel,
    skin: RunnerSkin,
    initialSoundEnabled: Boolean,
    isSubmittingRun: Boolean,
    lastRunOutcome: RunSubmitOutcome?,
    onRunFinished: (score: Int, distanceMeters: Int, stars: Int, maxCombo: Int, completed: Boolean) -> Unit,
    onRetryClearOutcome: () -> Unit,
    onSelectNextStage: (GameLevel) -> Unit,
    onOpenLeaderboard: (String) -> Unit,
    onExitToHub: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    val soundEngine = remember { ArcadeSoundEngine() }
    var soundEnabled by remember(initialSoundEnabled) { mutableStateOf(initialSoundEnabled) }
    soundEngine.enabled = soundEnabled

    var attemptKey by remember(level.id) { mutableIntStateOf(0) }
    var engine by remember(level.id, attemptKey) { mutableStateOf(RunnerEngine(level)) }
    var snapshot by remember(level.id, attemptKey) { mutableStateOf(engine.snapshot()) }
    var isPaused by remember(level.id, attemptKey) { mutableStateOf(false) }
    var hasSubmittedResult by remember(level.id, attemptKey) { mutableStateOf(false) }

    val pendingEvents = remember(level.id, attemptKey) { mutableListOf<EngineEvent>() }

    BackHandler {
        if (snapshot.status == GameStatus.VICTORY || snapshot.status == GameStatus.GAME_OVER) {
            onExitToHub()
        } else {
            isPaused = !isPaused
            engine.setPaused(isPaused)
            snapshot = engine.snapshot()
        }
    }

    LaunchedEffect(level.id, attemptKey, isPaused) {
        engine.setPaused(isPaused)
        var lastNanos = 0L
        while (true) {
            val frameNanos = withFrameNanos { it }
            if (lastNanos != 0L) {
                val dt = (frameNanos - lastNanos) / 1_000_000_000f
                val (nextSnap, frameEvents) = engine.step(dt)
                snapshot = nextSnap

                val allEvents = buildList {
                    synchronized(pendingEvents) {
                        addAll(pendingEvents)
                        pendingEvents.clear()
                    }
                    addAll(frameEvents)
                }

                for (ev in allEvents) {
                    when (ev) {
                        is EngineEvent.Jumped -> {
                            soundEngine.playJump(ev.isDouble)
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        EngineEvent.LaneChanged -> {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        EngineEvent.Slid -> soundEngine.playSlide()
                        EngineEvent.CollectedOrb -> soundEngine.playOrb()
                        EngineEvent.ActivatedTurbo -> {
                            soundEngine.playTurbo()
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        EngineEvent.HitObstacle -> {
                            soundEngine.playHit()
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        EngineEvent.StageCleared -> {
                            soundEngine.playVictory()
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                    }
                }

                if (!hasSubmittedResult && (nextSnap.status == GameStatus.VICTORY || nextSnap.status == GameStatus.GAME_OVER)) {
                    hasSubmittedResult = true
                    onRunFinished(
                        nextSnap.score,
                        nextSnap.distanceMeters,
                        nextSnap.starsEarned,
                        nextSnap.maxCombo,
                        nextSnap.status == GameStatus.VICTORY
                    )
                }

                if (nextSnap.status == GameStatus.VICTORY || nextSnap.status == GameStatus.GAME_OVER) {
                    break
                }
            }
            lastNanos = frameNanos
        }
    }

    fun triggerLane(delta: Int) {
        synchronized(pendingEvents) {
            engine.requestMoveLane(delta, pendingEvents)
        }
    }

    fun triggerJump() {
        synchronized(pendingEvents) {
            engine.requestJump(pendingEvents)
        }
    }

    fun triggerSlideTap() {
        synchronized(pendingEvents) {
            engine.requestSlideTap(pendingEvents)
        }
    }

    fun triggerSlideHold(held: Boolean) {
        synchronized(pendingEvents) {
            engine.setSlideHeld(held, pendingEvents)
        }
    }

    fun triggerTurbo() {
        synchronized(pendingEvents) {
            engine.requestTurbo(pendingEvents)
        }
    }

    fun restartRun() {
        onRetryClearOutcome()
        isPaused = false
        attemptKey += 1
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(DeepNavy)
    ) {
        val isCompactHeight = maxHeight < 480.dp

        // Full-bleed 3D Canvas Arena with 4-way swipe support
        RunnerCanvas(
            snapshot = snapshot,
            level = level,
            skin = skin,
            onSwipeUp = { triggerJump() },
            onSwipeDown = { triggerSlideTap() },
            onSwipeLeft = { triggerLane(-1) },
            onSwipeRight = { triggerLane(1) }
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            TopGameHud(
                level = level,
                snapshot = snapshot,
                soundEnabled = soundEnabled,
                compact = isCompactHeight,
                onToggleSound = { soundEnabled = !soundEnabled },
                onTogglePause = {
                    if (snapshot.status == GameStatus.RUNNING || snapshot.status == GameStatus.PAUSED) {
                        isPaused = !isPaused
                        engine.setPaused(isPaused)
                        snapshot = engine.snapshot()
                    }
                },
                modifier = Modifier.align(Alignment.TopCenter)
            )

            if (snapshot.status == GameStatus.RUNNING) {
                Bottom3DControls(
                    turboEnergy = snapshot.turboEnergy,
                    isTurboActive = snapshot.isTurboActive,
                    isSliding = snapshot.isSliding,
                    compact = isCompactHeight,
                    onMoveLeft = { triggerLane(-1) },
                    onMoveRight = { triggerLane(1) },
                    onSlideHold = { held -> triggerSlideHold(held) },
                    onTurbo = { triggerTurbo() },
                    onJump = { triggerJump() },
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
        }

        AnimatedVisibility(
            visible = isPaused && snapshot.status == GameStatus.PAUSED,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            PauseOverlay(
                level = level,
                distanceMeters = snapshot.distanceMeters,
                score = snapshot.score,
                onResume = {
                    isPaused = false
                    engine.setPaused(false)
                },
                onRestart = { restartRun() },
                onExit = onExitToHub
            )
        }

        AnimatedVisibility(
            visible = snapshot.status == GameStatus.VICTORY || snapshot.status == GameStatus.GAME_OVER,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            RunResultOverlay(
                level = level,
                snapshot = snapshot,
                isSubmittingRun = isSubmittingRun,
                outcome = lastRunOutcome,
                onRetry = { restartRun() },
                onNextStage = {
                    val nextNum = (level.number ?: 0) + 1
                    val nextLevel = GameLevels.stages.firstOrNull { it.number == nextNum }
                    if (nextLevel != null) {
                        onRetryClearOutcome()
                        onSelectNextStage(nextLevel)
                    }
                },
                onLeaderboard = { onOpenLeaderboard(level.id) },
                onExit = onExitToHub
            )
        }
    }
}

@Composable
private fun TopGameHud(
    level: GameLevel,
    snapshot: RunnerSnapshot,
    soundEnabled: Boolean,
    compact: Boolean,
    onToggleSound: () -> Unit,
    onTogglePause: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (compact) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            HeartsPill(hearts = snapshot.hearts, maxHearts = snapshot.maxHearts, hasShield = snapshot.hasShield)

            Surface(
                color = DeepNavy.copy(alpha = 0.74f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = level.title.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = level.trackAccent
                        )
                        Text(
                            text = if (snapshot.targetMeters != null) "${snapshot.distanceMeters}m / ${snapshot.targetMeters}m" else "${snapshot.distanceMeters}m",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White
                        )
                    }
                    if (snapshot.targetMeters != null && snapshot.targetMeters > 0) {
                        Spacer(Modifier.height(3.dp))
                        LinearProgressIndicator(
                            progress = { (snapshot.distanceMeters.toFloat() / snapshot.targetMeters.toFloat()).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = level.trackAccent,
                            trackColor = Color.White.copy(alpha = 0.14f)
                        )
                    }
                }
            }

            ScorePill(score = snapshot.score, combo = snapshot.combo, accent = level.trackAccent)
            HudIconButtons(soundEnabled, onToggleSound, onTogglePause)
        }
    } else {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                HeartsPill(hearts = snapshot.hearts, maxHearts = snapshot.maxHearts, hasShield = snapshot.hasShield)
                ScorePill(score = snapshot.score, combo = snapshot.combo, accent = level.trackAccent)
                HudIconButtons(soundEnabled, onToggleSound, onTogglePause)
            }

            Surface(
                color = DeepNavy.copy(alpha = 0.72f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${level.title.uppercase()} • 3D",
                            style = MaterialTheme.typography.labelSmall,
                            color = level.trackAccent
                        )
                        Text(
                            text = if (snapshot.targetMeters != null) {
                                "${snapshot.distanceMeters}m / ${snapshot.targetMeters}m"
                            } else {
                                "${snapshot.distanceMeters}m"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White
                        )
                    }
                    if (snapshot.targetMeters != null && snapshot.targetMeters > 0) {
                        Spacer(modifier = Modifier.height(4.dp))
                        LinearProgressIndicator(
                            progress = { (snapshot.distanceMeters.toFloat() / snapshot.targetMeters.toFloat()).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = level.trackAccent,
                            trackColor = Color.White.copy(alpha = 0.14f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeartsPill(hearts: Int, maxHearts: Int, hasShield: Boolean) {
    Surface(
        color = DeepNavy.copy(alpha = 0.78f),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(14.dp))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            for (i in 1..maxHearts) {
                Icon(
                    imageVector = if (i <= hearts) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    contentDescription = null,
                    tint = if (i <= hearts) CrimsonAlert else Color.White.copy(alpha = 0.3f),
                    modifier = Modifier.size(18.dp)
                )
            }
            if (hasShield) {
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Filled.Shield,
                    contentDescription = "Shield active",
                    tint = EmeraldClear,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun ScorePill(score: Int, combo: Int, accent: Color) {
    Surface(
        color = DeepNavy.copy(alpha = 0.82f),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "$score",
                style = MaterialTheme.typography.titleLarge,
                color = Color.White
            )
            if (combo >= 2) {
                Surface(
                    color = TrophyGold.copy(alpha = 0.2f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = "x$combo",
                        style = MaterialTheme.typography.labelMedium,
                        color = TrophyGold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun HudIconButtons(
    soundEnabled: Boolean,
    onToggleSound: () -> Unit,
    onTogglePause: () -> Unit
) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Surface(
            color = DeepNavy.copy(alpha = 0.78f),
            shape = CircleShape
        ) {
            IconButton(
                onClick = onToggleSound,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("toggle_sound_button")
            ) {
                Icon(
                    imageVector = if (soundEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                    contentDescription = if (soundEnabled) "Mute sound" else "Unmute sound",
                    tint = Color.White
                )
            }
        }
        Surface(
            color = DeepNavy.copy(alpha = 0.78f),
            shape = CircleShape
        ) {
            IconButton(
                onClick = onTogglePause,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("pause_game_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Pause,
                    contentDescription = "Pause game",
                    tint = Color.White
                )
            }
        }
    }
}

@Composable
private fun Bottom3DControls(
    turboEnergy: Float,
    isTurboActive: Boolean,
    isSliding: Boolean,
    compact: Boolean,
    onMoveLeft: () -> Unit,
    onMoveRight: () -> Unit,
    onSlideHold: (Boolean) -> Unit,
    onTurbo: () -> Unit,
    onJump: () -> Unit,
    modifier: Modifier = Modifier
) {
    val turboReady = turboEnergy >= 100f && !isTurboActive
    val btnSize = if (compact) 52.dp else 58.dp
    val turboSize = if (compact) 52.dp else 60.dp

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = if (compact) 10.dp else 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left cluster: Lane Left & Lane Right
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Surface(
                color = DeepNavy.copy(alpha = 0.78f),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .size(btnSize)
                    .border(1.5.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
                    .testTag("control_left_button")
                    .pointerInput(Unit) {
                        detectTapGestures(onPress = { onMoveLeft() })
                    }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = "Move Left Lane",
                        tint = Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }

            Surface(
                color = DeepNavy.copy(alpha = 0.78f),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .size(btnSize)
                    .border(1.5.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
                    .testTag("control_right_button")
                    .pointerInput(Unit) {
                        detectTapGestures(onPress = { onMoveRight() })
                    }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "Move Right Lane",
                        tint = Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
        }

        // Center: Turbo Dash
        Surface(
            color = when {
                isTurboActive -> VoltCyan
                turboReady -> TrophyGold
                else -> DeepNavy.copy(alpha = 0.76f)
            },
            shape = CircleShape,
            modifier = Modifier
                .size(turboSize)
                .border(
                    width = 2.dp,
                    color = if (turboReady || isTurboActive) Color.White else VoltCyan.copy(alpha = 0.4f),
                    shape = CircleShape
                )
                .testTag("control_turbo_button")
                .pointerInput(turboReady) {
                    detectTapGestures(
                        onPress = {
                            if (turboReady) onTurbo()
                        }
                    )
                }
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Filled.Bolt,
                    contentDescription = "Turbo Dash",
                    tint = if (turboReady || isTurboActive) DeepNavy else VoltCyan,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = if (isTurboActive) "MAX" else "${turboEnergy.toInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (turboReady || isTurboActive) DeepNavy else Color.White
                )
            }
        }

        // Right cluster: Slide & Jump
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Surface(
                color = if (isSliding) VoltCyan.copy(alpha = 0.35f) else DeepNavy.copy(alpha = 0.78f),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .size(btnSize)
                    .border(
                        width = 1.5.dp,
                        color = if (isSliding) VoltCyan else Color.White.copy(alpha = 0.25f),
                        shape = RoundedCornerShape(16.dp)
                    )
                    .testTag("control_slide_button")
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onPress = {
                                onSlideHold(true)
                                tryAwaitRelease()
                                onSlideHold(false)
                            }
                        )
                    }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.ArrowDownward,
                        contentDescription = "Slide",
                        tint = Color.White,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.90f),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .size(btnSize)
                    .border(1.5.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                    .testTag("control_jump_button")
                    .pointerInput(Unit) {
                        detectTapGestures(onPress = { onJump() })
                    }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.ArrowUpward,
                        contentDescription = "Jump",
                        tint = Color.White,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun PauseOverlay(
    level: GameLevel,
    distanceMeters: Int,
    score: Int,
    onResume: () -> Unit,
    onRestart: () -> Unit,
    onExit: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DeepNavy.copy(alpha = 0.82f))
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = MaterialTheme.shapes.extraLarge,
            modifier = Modifier
                .widthIn(max = 400.dp)
                .fillMaxWidth()
                .padding(20.dp)
                .border(1.dp, VoltCyan.copy(alpha = 0.35f), MaterialTheme.shapes.extraLarge)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("PAUSED", style = MaterialTheme.typography.headlineMedium, color = VoltCyan)
                Text(
                    text = "${level.title} • ${distanceMeters}m • $score PTS",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Button(
                    onClick = onResume,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("resume_game_button"),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Resume Run")
                }

                OutlinedButton(
                    onClick = onRestart,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("restart_from_pause_button"),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Restart Course")
                }

                OutlinedButton(
                    onClick = onExit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("exit_from_pause_button"),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Icon(Icons.Filled.Close, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Exit to Courses")
                }
            }
        }
    }
}

@Composable
private fun RunResultOverlay(
    level: GameLevel,
    snapshot: RunnerSnapshot,
    isSubmittingRun: Boolean,
    outcome: RunSubmitOutcome?,
    onRetry: () -> Unit,
    onNextStage: () -> Unit,
    onLeaderboard: () -> Unit,
    onExit: () -> Unit
) {
    val isVictory = snapshot.status == GameStatus.VICTORY
    val hasNextStage = isVictory && level.number != null && level.number < 5

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DeepNavy.copy(alpha = 0.86f))
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = MaterialTheme.shapes.extraLarge,
            modifier = Modifier
                .widthIn(max = 440.dp)
                .fillMaxWidth()
                .padding(16.dp)
                .border(
                    1.5.dp,
                    if (isVictory) EmeraldClear.copy(alpha = 0.55f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                    MaterialTheme.shapes.extraLarge
                )
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (isVictory) "COURSE CLEARED!" else if (level.targetMeters == null) "ENDLESS RUN COMPLETE" else "STUMBLED OUT",
                    style = MaterialTheme.typography.headlineMedium,
                    color = if (isVictory) EmeraldClear else MaterialTheme.colorScheme.primary
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (i in 1..3) {
                        Icon(
                            imageVector = if (i <= snapshot.starsEarned) Icons.Filled.Star else Icons.Outlined.StarBorder,
                            contentDescription = null,
                            tint = if (i <= snapshot.starsEarned) TrophyGold else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }

                if (outcome?.isNewPersonalBest == true) {
                    Surface(
                        color = TrophyGold.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = "NEW PERSONAL BEST!",
                            style = MaterialTheme.typography.labelMedium,
                            color = TrophyGold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                }
                if (outcome?.unlockedNextStage != null) {
                    Surface(
                        color = EmeraldClear.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = "STAGE 0${outcome.unlockedNextStage} UNLOCKED!",
                            style = MaterialTheme.typography.labelMedium,
                            color = EmeraldClear,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                }

                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp, horizontal = 10.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        ResultMetric("SCORE", "${snapshot.score}")
                        ResultMetric("DISTANCE", "${snapshot.distanceMeters}m")
                        ResultMetric("MAX COMBO", "x${snapshot.maxCombo}")
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isSubmittingRun) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Text(
                            text = "Saving score...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else if (outcome?.syncedToCloud == true) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = EmeraldClear,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Leaderboard & progress saved",
                            style = MaterialTheme.typography.bodyMedium,
                            color = EmeraldClear
                        )
                    }
                }

                if (hasNextStage) {
                    Button(
                        onClick = onNextStage,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("next_stage_button"),
                        shape = MaterialTheme.shapes.medium,
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldClear, contentColor = DeepNavy)
                    ) {
                        Text(stringResource(R.string.action_next_stage), style = MaterialTheme.typography.labelLarge)
                        Spacer(Modifier.width(8.dp))
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onRetry,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("retry_run_button"),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.action_retry))
                    }

                    OutlinedButton(
                        onClick = onLeaderboard,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("result_leaderboard_button"),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Icon(Icons.Filled.EmojiEvents, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Ranks")
                    }
                }

                OutlinedButton(
                    onClick = onExit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("result_exit_button"),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Text("Back to Courses")
                }
            }
        }
    }
}

@Composable
private fun ResultMetric(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(2.dp))
        Text(value, style = MaterialTheme.typography.titleLarge, color = Color.White)
    }
}
