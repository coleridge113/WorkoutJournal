package com.luna.workoutjournal.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.luna.workoutjournal.data.AppSettings
import com.luna.workoutjournal.data.SettingsRepository
import com.luna.workoutjournal.data.WorkoutRepository
import com.luna.workoutjournal.domain.BODY_WEIGHT_GRAMS
import com.luna.workoutjournal.domain.WeightUnit
import com.luna.workoutjournal.domain.longerRest
import com.luna.workoutjournal.domain.shorterRest
import com.luna.workoutjournal.ui.workout.BodyWeightQuestion
import com.luna.workoutjournal.ui.workout.WorkoutQueue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface SettingsUiState {
    data object Loading : SettingsUiState

    data object Failed : SettingsUiState

    data class Page(
        val unit: WeightUnit,
        /** Null until it is given. */
        val bodyWeightGrams: Long?,
        /** The default rest; 0 is off. */
        val restSeconds: Int,
        /** Set while asking for the body weight. */
        val bodyWeight: BodyWeightQuestion? = null,
        val saveFailed: Boolean = false
    ) : SettingsUiState
}

private data class Screen(
    /** Tapped here, which is ahead of the saved one while saving. */
    val unit: WeightUnit? = null,
    val restSeconds: Int? = null,
    val bodyWeightOpen: Boolean = false,
    val bodyWeightSaving: Boolean = false,
    val bodyWeightFailed: Boolean = false,
    val saveFailed: Boolean = false
)

/** The Settings page. Saves go through [queue], so they land in order and outlive the page. */
class SettingsViewModel(
    private val settings: SettingsRepository,
    private val workouts: WorkoutRepository,
    private val queue: WorkoutQueue
) : ViewModel() {
    private val screen = MutableStateFlow(Screen())
    private val attempt = MutableStateFlow(0)

    /** What is saved, as of the last read. */
    private var saved: AppSettings? = null

    /** Null while loading. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val read: Flow<Result<AppSettings>?> = attempt.flatMapLatest {
        settings.settings
            .onEach { saved = it }
            .map<AppSettings, Result<AppSettings>?> { Result.success(it) }
            .catch { emit(Result.failure(it)) }
            .onStart { emit(null) }
    }

    val uiState: StateFlow<SettingsUiState> =
        combine(screen, read, ::state)
            .stateIn(viewModelScope, SharingStarted.Lazily, SettingsUiState.Loading)

    private fun state(screen: Screen, read: Result<AppSettings>?): SettingsUiState {
        if (read == null) return SettingsUiState.Loading
        val saved = read.getOrNull() ?: return SettingsUiState.Failed
        return SettingsUiState.Page(
            unit = screen.unit ?: saved.unit,
            bodyWeightGrams = saved.bodyWeightGrams,
            restSeconds = screen.restSeconds ?: saved.defaultRestSeconds,
            bodyWeight =
                BodyWeightQuestion(
                    saved.bodyWeightGrams,
                    screen.bodyWeightSaving,
                    screen.bodyWeightFailed
                ).takeIf { screen.bodyWeightOpen },
            saveFailed = screen.saveFailed
        )
    }

    fun retry() = attempt.update { it + 1 }

    fun setUnit(unit: WeightUnit) {
        val saved = saved ?: return
        if (unit == (screen.value.unit ?: saved.unit)) return
        screen.update { it.copy(unit = unit, saveFailed = false) }
        // A newer tap still being saved keeps what it shows.
        save({ settings.setUnit(unit) }) {
            if (it.unit == unit) it.copy(unit = null) else it
        }
    }

    fun longerRest() = step(::longerRest)

    fun shorterRest() = step(::shorterRest)

    /** Counted from what is shown, so quick taps each count. */
    private fun step(next: (Int) -> Int) {
        val saved = saved ?: return
        val shown = screen.value.restSeconds ?: saved.defaultRestSeconds
        val seconds = next(shown)
        if (seconds == shown) return
        screen.update { it.copy(restSeconds = seconds, saveFailed = false) }
        save({ settings.setDefaultRest(seconds) }) {
            if (it.restSeconds == seconds) it.copy(restSeconds = null) else it
        }
    }

    /** [dropped] takes back what was tapped once it has failed to save. */
    private fun save(write: suspend () -> Unit, dropped: (Screen) -> Screen) {
        val done = queue.submit(write)
        viewModelScope.launch {
            if (done.await().isFailure) screen.update { dropped(it).copy(saveFailed = true) }
        }
    }

    fun askBodyWeight() {
        screen.update { it.copy(bodyWeightOpen = true, bodyWeightFailed = false) }
    }

    fun cancelBodyWeight() {
        screen.update { it.copy(bodyWeightOpen = false, bodyWeightFailed = false) }
    }

    /** Saved by the workouts, which count it for an unfinished one too. */
    fun saveBodyWeight(grams: Long) {
        if (screen.value.bodyWeightSaving || grams !in BODY_WEIGHT_GRAMS) return
        // Held open until the save is done, so a failed one can be tried again.
        screen.update { it.copy(bodyWeightSaving = true, bodyWeightFailed = false) }
        val done = queue.submit { workouts.setBodyWeight(grams) }
        viewModelScope.launch {
            val failed = done.await().isFailure
            screen.update {
                it.copy(
                    bodyWeightSaving = false,
                    bodyWeightFailed = failed,
                    bodyWeightOpen = failed && it.bodyWeightOpen
                )
            }
        }
    }
}
