package com.example.data.model

import androidx.compose.ui.graphics.Color

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class UserProfile(
    val playerName: String = "Sprinter",
    val runnerSkinIndex: Int = 0,
    val highestUnlockedLevel: Int = 1,
    val totalRuns: Int = 0,
    val totalMeters: Int = 0,
    val bestEndlessScore: Int = 0,
    val soundEnabled: Boolean = true
)

data class LevelProgress(
    val levelId: String = "",
    val bestScore: Int = 0,
    val bestDistanceMeters: Int = 0,
    val stars: Int = 0,
    val completed: Boolean = false,
    val attempts: Int = 0
)

data class LeaderboardEntry(
    val entryId: String = "",
    val levelId: String = "",
    val playerName: String = "Sprinter",
    val runnerSkinIndex: Int = 0,
    val score: Int = 0,
    val distanceMeters: Int = 0,
    val stars: Int = 0,
    val maxCombo: Int = 0,
    val timestampMillis: Long = 0L
)

data class RunnerSkin(
    val index: Int,
    val name: String,
    val primaryColor: Color,
    val secondaryColor: Color,
    val visorColor: Color
)

object RunnerSkins {
    val all: List<RunnerSkin> = listOf(
        RunnerSkin(0, "Solar Flare", Color(0xFFFF5722), Color(0xFF00E5FF), Color(0xFFFFD54F)),
        RunnerSkin(1, "Volt Surge", Color(0xFF00E5FF), Color(0xFF3D5AFE), Color(0xFFFFFFFF)),
        RunnerSkin(2, "Cyber Lime", Color(0xFF00E676), Color(0xFF00B0FF), Color(0xFFEEFF41)),
        RunnerSkin(3, "Plasma Pulse", Color(0xFFE040FB), Color(0xFF00E5FF), Color(0xFFFF80AB)),
        RunnerSkin(4, "Apex Gold", Color(0xFFFFD54F), Color(0xFFFF6D00), Color(0xFF00E5FF)),
        RunnerSkin(5, "Crimson Jet", Color(0xFFFF1744), Color(0xFFFF9100), Color(0xFF80F3FF))
    )

    fun byIndex(index: Int): RunnerSkin = all[index.coerceIn(0, all.lastIndex)]
}

data class GameLevel(
    val id: String,
    val number: Int?, // 1..5 for stages, null for Endless
    val title: String,
    val subtitle: String,
    val targetMeters: Int?, // null for Endless
    val baseSpeed: Float,
    val maxSpeed: Float,
    val skyTop: Color,
    val skyBottom: Color,
    val trackAccent: Color,
    val obstacleAccent: Color,
    val starScore2Threshold: Int,
    val starScore3Threshold: Int
)

object GameLevels {
    const val LEVEL_1_ID = "level_1"
    const val LEVEL_2_ID = "level_2"
    const val LEVEL_3_ID = "level_3"
    const val LEVEL_4_ID = "level_4"
    const val LEVEL_5_ID = "level_5"
    const val ENDLESS_ID = "endless"

    val stages: List<GameLevel> = listOf(
        GameLevel(
            id = LEVEL_1_ID,
            number = 1,
            title = "Neon Rooftops",
            subtitle = "Track hurdles & launch pads",
            targetMeters = 450,
            baseSpeed = 420f,
            maxSpeed = 520f,
            skyTop = Color(0xFF0B1024),
            skyBottom = Color(0xFF1A254B),
            trackAccent = Color(0xFF00E5FF),
            obstacleAccent = Color(0xFFFF5722),
            starScore2Threshold = 1400,
            starScore3Threshold = 2100
        ),
        GameLevel(
            id = LEVEL_2_ID,
            number = 2,
            title = "Metro Tunnel",
            subtitle = "Low-beam slides & double barriers",
            targetMeters = 650,
            baseSpeed = 470f,
            maxSpeed = 590f,
            skyTop = Color(0xFF0E1320),
            skyBottom = Color(0xFF212B42),
            trackAccent = Color(0xFFFFB300),
            obstacleAccent = Color(0xFFFF6D00),
            starScore2Threshold = 2200,
            starScore3Threshold = 3200
        ),
        GameLevel(
            id = LEVEL_3_ID,
            number = 3,
            title = "Cyber Overpass",
            subtitle = "Jump-slide chains & patrol drones",
            targetMeters = 850,
            baseSpeed = 520f,
            maxSpeed = 660f,
            skyTop = Color(0xFF130D2B),
            skyBottom = Color(0xFF281A54),
            trackAccent = Color(0xFFB388FF),
            obstacleAccent = Color(0xFF00E5FF),
            starScore2Threshold = 3100,
            starScore3Threshold = 4300
        ),
        GameLevel(
            id = LEVEL_4_ID,
            number = 4,
            title = "Solar Viaduct",
            subtitle = "High-velocity laser gates",
            targetMeters = 1050,
            baseSpeed = 565f,
            maxSpeed = 720f,
            skyTop = Color(0xFF1F0E1E),
            skyBottom = Color(0xFF3E1B2E),
            trackAccent = Color(0xFFFFD54F),
            obstacleAccent = Color(0xFFFF3D57),
            starScore2Threshold = 4100,
            starScore3Threshold = 5600
        ),
        GameLevel(
            id = LEVEL_5_ID,
            number = 5,
            title = "Apex Skyline",
            subtitle = "Championship parkour gauntlet",
            targetMeters = 1300,
            baseSpeed = 610f,
            maxSpeed = 785f,
            skyTop = Color(0xFF071A1E),
            skyBottom = Color(0xFF11333B),
            trackAccent = Color(0xFF00E676),
            obstacleAccent = Color(0xFFFF4081),
            starScore2Threshold = 5400,
            starScore3Threshold = 7200
        )
    )

    val endless = GameLevel(
        id = ENDLESS_ID,
        number = null,
        title = "Endless Rush",
        subtitle = "Infinite speed scaling for top rank",
        targetMeters = null,
        baseSpeed = 460f,
        maxSpeed = 880f,
        skyTop = Color(0xFF090E1D),
        skyBottom = Color(0xFF1A2245),
        trackAccent = Color(0xFF00E5FF),
        obstacleAccent = Color(0xFFFF5722),
        starScore2Threshold = 3000,
        starScore3Threshold = 6000
    )

    val all: List<GameLevel> = stages + endless

    fun findById(id: String): GameLevel = all.firstOrNull { it.id == id } ?: stages.first()
}

data class RunSubmitOutcome(
    val isNewPersonalBest: Boolean,
    val unlockedNextStage: Int?,
    val syncedToCloud: Boolean,
    val errorMessage: String? = null
)
