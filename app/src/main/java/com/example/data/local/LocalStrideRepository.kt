package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.GameLevels
import com.example.data.model.LeaderboardEntry
import com.example.data.model.LevelProgress
import com.example.data.model.RunSubmitOutcome
import com.example.data.model.UserProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

private val Context.strideDataStore: DataStore<Preferences> by preferencesDataStore(name = "stride_rush_local_v1")

class LocalStrideRepository(context: Context) {
    private val dataStore = context.applicationContext.strideDataStore

    private object Keys {
        val PLAYER_NAME = stringPreferencesKey("player_name")
        val SKIN_INDEX = intPreferencesKey("runner_skin_index")
        val HIGHEST_STAGE = intPreferencesKey("highest_unlocked_level")
        val TOTAL_RUNS = intPreferencesKey("total_runs")
        val TOTAL_METERS = intPreferencesKey("total_meters")
        val BEST_ENDLESS = intPreferencesKey("best_endless_score")
        val SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
        val PROGRESS_JSON = stringPreferencesKey("level_progress_json")
        val LEADERBOARD_JSON = stringPreferencesKey("leaderboard_json")
    }

    private fun sanitizeName(raw: String?): String {
        val cleaned = raw.orEmpty().trim().replace(Regex("\\s+"), " ")
        return if (cleaned.isBlank()) "Sprinter" else cleaned.take(24)
    }

    fun observeUserProfile(): Flow<UserProfile> = dataStore.data.map { prefs ->
        UserProfile(
            playerName = sanitizeName(prefs[Keys.PLAYER_NAME]),
            runnerSkinIndex = (prefs[Keys.SKIN_INDEX] ?: 0).coerceIn(0, 5),
            highestUnlockedLevel = (prefs[Keys.HIGHEST_STAGE] ?: 1).coerceIn(1, 5),
            totalRuns = (prefs[Keys.TOTAL_RUNS] ?: 0).coerceAtLeast(0),
            totalMeters = (prefs[Keys.TOTAL_METERS] ?: 0).coerceAtLeast(0),
            bestEndlessScore = (prefs[Keys.BEST_ENDLESS] ?: 0).coerceAtLeast(0),
            soundEnabled = prefs[Keys.SOUND_ENABLED] ?: true
        )
    }

    fun observeLevelProgress(): Flow<Map<String, LevelProgress>> = dataStore.data.map { prefs ->
        parseProgressMap(prefs[Keys.PROGRESS_JSON])
    }

    fun observeLeaderboard(levelId: String): Flow<List<LeaderboardEntry>> = dataStore.data.map { prefs ->
        val allBoards = parseLeaderboardMap(prefs[Keys.LEADERBOARD_JSON])
        (allBoards[levelId] ?: emptyList()).sortedWith(
            compareByDescending<LeaderboardEntry> { it.score }
                .thenByDescending { it.distanceMeters }
                .thenBy { it.timestampMillis }
        )
    }

    suspend fun updateProfileSettings(
        playerName: String,
        runnerSkinIndex: Int,
        soundEnabled: Boolean
    ): Result<Unit> {
        return try {
            val validName = sanitizeName(playerName)
            val validSkin = runnerSkinIndex.coerceIn(0, 5)
            dataStore.edit { prefs ->
                prefs[Keys.PLAYER_NAME] = validName
                prefs[Keys.SKIN_INDEX] = validSkin
                prefs[Keys.SOUND_ENABLED] = soundEnabled
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun recordRunResult(
        levelId: String,
        levelNumber: Int?,
        score: Int,
        distanceMeters: Int,
        stars: Int,
        maxCombo: Int,
        completed: Boolean,
        playerName: String,
        runnerSkinIndex: Int
    ): Result<RunSubmitOutcome> {
        return try {
            val safeScore = score.coerceAtLeast(0)
            val safeDistance = distanceMeters.coerceAtLeast(0)
            val safeStars = stars.coerceIn(0, 3)
            val safeCombo = maxCombo.coerceAtLeast(0)
            val validName = sanitizeName(playerName)
            val validSkin = runnerSkinIndex.coerceIn(0, 5)

            var isNewPersonalBest = false
            var unlockedNext: Int? = null

            dataStore.edit { prefs ->
                val prevHighest = (prefs[Keys.HIGHEST_STAGE] ?: 1).coerceIn(1, 5)
                val nextHighest = if (completed && levelNumber != null && levelNumber in 1..4) {
                    maxOf(prevHighest, levelNumber + 1)
                } else {
                    prevHighest
                }
                if (nextHighest > prevHighest) {
                    unlockedNext = nextHighest
                }
                prefs[Keys.HIGHEST_STAGE] = nextHighest
                prefs[Keys.TOTAL_RUNS] = (prefs[Keys.TOTAL_RUNS] ?: 0) + 1
                prefs[Keys.TOTAL_METERS] = (prefs[Keys.TOTAL_METERS] ?: 0) + safeDistance
                if (levelId == GameLevels.ENDLESS_ID) {
                    val prevEndless = prefs[Keys.BEST_ENDLESS] ?: 0
                    prefs[Keys.BEST_ENDLESS] = maxOf(prevEndless, safeScore)
                }

                // Update course progress
                val progressMap = parseProgressMap(prefs[Keys.PROGRESS_JSON]).toMutableMap()
                val prevProg = progressMap[levelId]
                isNewPersonalBest = safeScore > (prevProg?.bestScore ?: 0)
                progressMap[levelId] = LevelProgress(
                    levelId = levelId,
                    bestScore = maxOf(prevProg?.bestScore ?: 0, safeScore),
                    bestDistanceMeters = maxOf(prevProg?.bestDistanceMeters ?: 0, safeDistance),
                    stars = maxOf(prevProg?.stars ?: 0, safeStars),
                    completed = (prevProg?.completed == true) || completed,
                    attempts = (prevProg?.attempts ?: 0) + 1
                )
                prefs[Keys.PROGRESS_JSON] = encodeProgressMap(progressMap)

                // Record into local board (keep top 30 runs per course)
                if (safeScore > 0) {
                    val boards = parseLeaderboardMap(prefs[Keys.LEADERBOARD_JSON]).toMutableMap()
                    val existingList = boards[levelId]?.toMutableList() ?: mutableListOf()
                    existingList.add(
                        LeaderboardEntry(
                            entryId = UUID.randomUUID().toString(),
                            levelId = levelId,
                            playerName = validName,
                            runnerSkinIndex = validSkin,
                            score = safeScore,
                            distanceMeters = safeDistance,
                            stars = safeStars,
                            maxCombo = safeCombo,
                            timestampMillis = System.currentTimeMillis()
                        )
                    )
                    val trimmed = existingList.sortedWith(
                        compareByDescending<LeaderboardEntry> { it.score }
                            .thenByDescending { it.distanceMeters }
                            .thenBy { it.timestampMillis }
                    ).take(30)
                    boards[levelId] = trimmed
                    prefs[Keys.LEADERBOARD_JSON] = encodeLeaderboardMap(boards)
                }
            }

            Result.success(
                RunSubmitOutcome(
                    isNewPersonalBest = isNewPersonalBest,
                    unlockedNextStage = unlockedNext,
                    syncedToCloud = true
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun parseProgressMap(json: String?): Map<String, LevelProgress> {
        if (json.isNullOrBlank()) return emptyMap()
        return try {
            val root = JSONObject(json)
            val result = mutableMapOf<String, LevelProgress>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val id = keys.next()
                val obj = root.getJSONObject(id)
                result[id] = LevelProgress(
                    levelId = id,
                    bestScore = obj.optInt("bestScore", 0),
                    bestDistanceMeters = obj.optInt("bestDistanceMeters", 0),
                    stars = obj.optInt("stars", 0),
                    completed = obj.optBoolean("completed", false),
                    attempts = obj.optInt("attempts", 0)
                )
            }
            result
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private fun encodeProgressMap(map: Map<String, LevelProgress>): String {
        val root = JSONObject()
        map.forEach { (id, p) ->
            root.put(
                id,
                JSONObject().apply {
                    put("bestScore", p.bestScore)
                    put("bestDistanceMeters", p.bestDistanceMeters)
                    put("stars", p.stars)
                    put("completed", p.completed)
                    put("attempts", p.attempts)
                }
            )
        }
        return root.toString()
    }

    private fun parseLeaderboardMap(json: String?): Map<String, List<LeaderboardEntry>> {
        if (json.isNullOrBlank()) return emptyMap()
        return try {
            val root = JSONObject(json)
            val result = mutableMapOf<String, List<LeaderboardEntry>>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val levelId = keys.next()
                val arr = root.getJSONArray(levelId)
                val entries = mutableListOf<LeaderboardEntry>()
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    entries.add(
                        LeaderboardEntry(
                            entryId = obj.optString("entryId", "$levelId-$i"),
                            levelId = levelId,
                            playerName = obj.optString("playerName", "Sprinter"),
                            runnerSkinIndex = obj.optInt("runnerSkinIndex", 0),
                            score = obj.optInt("score", 0),
                            distanceMeters = obj.optInt("distanceMeters", 0),
                            stars = obj.optInt("stars", 0),
                            maxCombo = obj.optInt("maxCombo", 0),
                            timestampMillis = obj.optLong("timestampMillis", 0L)
                        )
                    )
                }
                result[levelId] = entries
            }
            result
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private fun encodeLeaderboardMap(map: Map<String, List<LeaderboardEntry>>): String {
        val root = JSONObject()
        map.forEach { (levelId, list) ->
            val arr = JSONArray()
            list.forEach { e ->
                arr.put(
                    JSONObject().apply {
                        put("entryId", e.entryId)
                        put("playerName", e.playerName)
                        put("runnerSkinIndex", e.runnerSkinIndex)
                        put("score", e.score)
                        put("distanceMeters", e.distanceMeters)
                        put("stars", e.stars)
                        put("maxCombo", e.maxCombo)
                        put("timestampMillis", e.timestampMillis)
                    }
                )
            }
            root.put(levelId, arr)
        }
        return root.toString()
    }
}
