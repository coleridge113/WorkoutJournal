package com.luna.workoutjournal.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.luna.workoutjournal.data.WorkoutRepository
import com.luna.workoutjournal.ui.splash.SPLASH_MINIMUM_MILLIS
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** How long the splash can be held for the saved data, counted from the launch. */
private const val LIMIT_MILLIS = SPLASH_MINIMUM_MILLIS + 2_000

sealed interface LaunchUiState {
    data object Loading : LaunchUiState

    /** With no [openWorkoutId], the app opens on Home. */
    data class Ready(val openWorkoutId: String?) : LaunchUiState
}

/** Reads what the app should open on, while the splash shows. */
class LaunchViewModel(workouts: WorkoutRepository) : ViewModel() {
    private val state = MutableStateFlow<LaunchUiState>(LaunchUiState.Loading)
    val uiState: StateFlow<LaunchUiState> = state.asStateFlow()

    init {
        // Waited for from outside: a read that can't be stopped must not outlast the limit.
        // A failed one ends in Home too, and its card still offers the workout.
        val read = viewModelScope.async { runCatching { workouts.openWorkout.first()?.id } }
        viewModelScope.launch {
            val id = withTimeoutOrNull(LIMIT_MILLIS) { read.await().getOrNull() }
            read.cancel()
            state.value = LaunchUiState.Ready(id)
        }
    }
}
