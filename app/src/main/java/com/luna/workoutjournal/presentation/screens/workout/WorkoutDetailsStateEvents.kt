package com.luna.workoutjournal.presentation.screens.workout

import com.luna.workoutjournal.domain.model.Exercise

sealed interface UiState {
    data object Loading : UiState
    data class Success(
        val dialog: Dialog?,
        val exercises: List<Exercise>,
        val workoutId: Long
    )
}

sealed interface Events {
    data object OnClickBack: Events
}

sealed interface Dialog {
    data object ConfirmationDialog : Dialog
}

sealed interface Navigation {
    data object NavigateBack : Navigation
}