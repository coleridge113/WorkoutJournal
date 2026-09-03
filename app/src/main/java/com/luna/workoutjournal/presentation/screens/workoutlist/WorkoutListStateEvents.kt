package com.luna.workoutjournal.presentation.screens.workoutlist

import com.luna.workoutjournal.domain.model.WorkoutTemplate

sealed interface UiState {

    data object Loading : UiState
    data class Success(
        val dialog: Dialog?,
        val workouts: List<WorkoutTemplate> = emptyList()
    ) : UiState
}

sealed interface Events {
    data object OnClickAddWorkout : Events
    data class OnClickWorkoutCard(val id: Long) : Events
}

sealed interface Dialog {

    data object ConfirmationDialog : Dialog
}

sealed interface Navigation {

    data class GotoWorkoutDetails(val id: Long) : Navigation
}
