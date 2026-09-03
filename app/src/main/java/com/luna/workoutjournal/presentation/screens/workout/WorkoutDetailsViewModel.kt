package com.luna.workoutjournal.presentation.screens.workout

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.luna.workoutjournal.domain.model.Exercise
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.WhileSubscribed
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

class WorkoutDetailsViewModel(
    private val workoutId: Long
) : ViewModel() {
    private val _navigation = Channel<Navigation>()
    val navigation = _navigation.receiveAsFlow()

    private val _exercisesFlow = MutableStateFlow<List<Exercise>>(emptyList())
    private val _dialog = MutableStateFlow<Dialog?>(null)

    private val success = combine(
        _exercisesFlow,
        _dialog
    ) { exercises, dialog ->
        UiState.Success(
            exercises = exercises,
            dialog = dialog,
            workoutId = workoutId
        )
    }
    
    val state = success.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000.milliseconds),
        initialValue = UiState.Loading
    )

    fun onEvent(event: Events) {
        when (event) {
            is Events.OnClickBack -> navigateBack()
        }
    }

    private fun navigateBack() {
        viewModelScope.launch {
            _navigation.send(Navigation.NavigateBack)
        }
    }
}
