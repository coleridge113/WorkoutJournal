package com.luna.workoutjournal.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.luna.workoutjournal.data.SettingsRepository
import com.luna.workoutjournal.data.WorkoutRepository
import com.luna.workoutjournal.data.cloud.AccountService
import com.luna.workoutjournal.data.cloud.SyncMemory
import com.luna.workoutjournal.domain.WeightUnit
import com.luna.workoutjournal.ui.home.HomeSource
import com.luna.workoutjournal.ui.splash.SPLASH_MINIMUM_MILLIS
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** How long the splash can be held for the saved data, counted from the launch. */
private const val LIMIT_MILLIS = SPLASH_MINIMUM_MILLIS + 2_000

/** How long after a failed read of the unit it is read again. */
private const val RETRY_MILLIS = 1_000L

sealed interface LaunchUiState {
    data object Loading : LaunchUiState

    /**
     * With no [openWorkoutId], the app opens on Home. [unit] follows the saved one
     * and is null until it has been read; [openWorkoutId] stays as it was opened.
     * While [askSignIn], Log in shows in place of the app.
     */
    data class Ready(
        val openWorkoutId: String?,
        val unit: WeightUnit?,
        val askSignIn: Boolean = false
    ) : LaunchUiState
}

/** An answer from reading the unit; a null one is a read that failed. */
private data class UnitRead(val unit: WeightUnit?)

/** Reads what the app should open on, while the splash shows. */
class LaunchViewModel(
    workouts: WorkoutRepository,
    home: HomeSource,
    settings: SettingsRepository,
    accounts: AccountService,
    memory: SyncMemory
) : ViewModel() {
    private val state = MutableStateFlow<LaunchUiState>(LaunchUiState.Loading)
    val uiState: StateFlow<LaunchUiState> = state.asStateFlow()

    private val askSignIn = MutableStateFlow(false)

    /** Signing in or staying a guest has been chosen. */
    fun signInAnswered() {
        askSignIn.value = false
    }

    init {
        // Waited for from outside: a read that can't be stopped must not outlast the limit.
        // A failed one ends in Home too, and its card still offers the workout.
        val read = viewModelScope.async { runCatching { workouts.openWorkout.first()?.id } }
        val homeRead = viewModelScope.async { home.data.first { it.settled } }
        // Followed for as long as the app is open. Null until the read answers or fails.
        var readOnce = false
        val unit: StateFlow<UnitRead?> =
            settings.settings
                .map { UnitRead(it.unit) }
                .onEach { readOnce = true }
                // A failed read is tried again, keeping the unit last read.
                .retryWhen { _, _ ->
                    if (!readOnce) emit(UnitRead(null))
                    delay(RETRY_MILLIS)
                    true
                }
                .stateIn(viewModelScope, SharingStarted.Eagerly, null)
        viewModelScope.launch {
            var id: String? = null
            withTimeoutOrNull(LIMIT_MILLIS) {
                id = read.await().getOrNull()
                // An unfinished workout opens without waiting for Home.
                if (id == null) homeRead.await()
                unit.first { it != null }
            }
            // A read that didn't answer can't say that no workout is open.
            val noneOpen = read.isCompleted && read.await().let { it.isSuccess && id == null }
            read.cancel()
            homeRead.cancel()
            askSignIn.value =
                noneOpen && !memory.launchChoiceMade && accounts.account.first() == null
            unit.combine(askSignIn) { saved, ask -> LaunchUiState.Ready(id, saved?.unit, ask) }
                .collect { state.value = it }
        }
    }
}
