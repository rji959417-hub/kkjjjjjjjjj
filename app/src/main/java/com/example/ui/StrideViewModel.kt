package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.LocalStrideRepository
import com.example.data.model.GameLevel
import com.example.data.model.GameLevels
import com.example.data.model.LeaderboardEntry
import com.example.data.model.LevelProgress
import com.example.data.model.RunSubmitOutcome
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class StrideViewModel(
    private val repository: LocalStrideRepository
) : ViewModel() {

    private val _selectedBoardId = MutableStateFlow(GameLevels.ENDLESS_ID)
    val selectedBoardId: StateFlow<String> = _selectedBoardId.asStateFlow()

    private val _isSavingSettings = MutableStateFlow(false)
    val isSavingSettings: StateFlow<Boolean> = _isSavingSettings.asStateFlow()

    private val _settingsFeedback = MutableStateFlow<String?>(null)
    val settingsFeedback: StateFlow<String?> = _settingsFeedback.asStateFlow()

    private val _lastRunOutcome = MutableStateFlow<RunSubmitOutcome?>(null)
    val lastRunOutcome: StateFlow<RunSubmitOutcome?> = _lastRunOutcome.asStateFlow()

    private val _isSubmittingRun = MutableStateFlow(false)
    val isSubmittingRun: StateFlow<Boolean> = _isSubmittingRun.asStateFlow()

    val profileState: StateFlow<UiState<UserProfile?>> = repository.observeUserProfile()
        .map<UserProfile, UiState<UserProfile?>> { UiState.Success(it) }
        .catch { error ->
            if (error is CancellationException) throw error
            emit(UiState.Error(error.message ?: "Failed to load runner profile"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val progressMapState: StateFlow<UiState<Map<String, LevelProgress>>> = repository.observeLevelProgress()
        .map<Map<String, LevelProgress>, UiState<Map<String, LevelProgress>>> { UiState.Success(it) }
        .catch { error ->
            if (error is CancellationException) throw error
            emit(UiState.Error(error.message ?: "Failed to load course progress"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val leaderboardState: StateFlow<UiState<List<LeaderboardEntry>>> = _selectedBoardId
        .flatMapLatest { levelId ->
            repository.observeLeaderboard(levelId)
                .map<List<LeaderboardEntry>, UiState<List<LeaderboardEntry>>> { UiState.Success(it) }
                .catch { error ->
                    if (error is CancellationException) throw error
                    emit(UiState.Error(error.message ?: "Failed to load leaderboard"))
                }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    fun selectLeaderboardBoard(levelId: String) {
        _selectedBoardId.value = levelId
    }

    fun clearRunOutcome() {
        _lastRunOutcome.value = null
    }

    fun clearSettingsFeedback() {
        _settingsFeedback.value = null
    }

    fun updateProfileSettings(
        playerName: String,
        runnerSkinIndex: Int,
        soundEnabled: Boolean
    ) {
        val trimmed = playerName.trim()
        if (trimmed.isEmpty()) {
            _settingsFeedback.value = "Runner name cannot be empty."
            return
        }
        viewModelScope.launch {
            _isSavingSettings.value = true
            _settingsFeedback.value = null
            val result = repository.updateProfileSettings(
                playerName = trimmed,
                runnerSkinIndex = runnerSkinIndex,
                soundEnabled = soundEnabled
            )
            _isSavingSettings.value = false
            _settingsFeedback.value = result.fold(
                onSuccess = { "Runner profile saved" },
                onFailure = { it.localizedMessage ?: "Failed to save runner profile" }
            )
        }
    }

    fun submitRunResult(
        level: GameLevel,
        score: Int,
        distanceMeters: Int,
        stars: Int,
        maxCombo: Int,
        completed: Boolean
    ) {
        val profile = (profileState.value as? UiState.Success)?.data
        val playerName = profile?.playerName ?: "Sprinter"
        val skinIndex = profile?.runnerSkinIndex ?: 0

        viewModelScope.launch {
            _isSubmittingRun.value = true
            val result = repository.recordRunResult(
                levelId = level.id,
                levelNumber = level.number,
                score = score,
                distanceMeters = distanceMeters,
                stars = stars,
                maxCombo = maxCombo,
                completed = completed,
                playerName = playerName,
                runnerSkinIndex = skinIndex
            )
            _isSubmittingRun.value = false
            _lastRunOutcome.value = result.fold(
                onSuccess = { it },
                onFailure = { err ->
                    RunSubmitOutcome(
                        isNewPersonalBest = false,
                        unlockedNextStage = null,
                        syncedToCloud = false,
                        errorMessage = err.localizedMessage ?: "Failed to save run"
                    )
                }
            )
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
