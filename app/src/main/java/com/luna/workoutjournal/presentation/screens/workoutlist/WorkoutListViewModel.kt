package com.luna.workoutjournal.presentation.screens.workoutlist

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.luna.workoutjournal.domain.model.WorkoutTemplate
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.WhileSubscribed
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.collections.emptyList
import kotlin.time.Duration.Companion.milliseconds

class WorkoutListViewModel(): ViewModel() {
    private val _navigation = Channel<Navigation>()
    val navigation = _navigation.receiveAsFlow()

    private val _dialogFlow = MutableStateFlow<Dialog?>(null)
    private val _workoutsFlow = MutableStateFlow<List<WorkoutTemplate>>(emptyList())

    private val success = combine(
        _dialogFlow,
        _workoutsFlow
    ) { dialog, workouts ->
        UiState.Success(
            dialog = dialog,
            workouts = workouts
        )
    }

    val state: StateFlow<UiState> = success.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000.milliseconds),
        initialValue = UiState.Loading
    )

    init {
        viewModelScope.launch {
            _workoutsFlow.update {
                listOf(
                    WorkoutTemplate(1, "Push", emptyList()),
                    WorkoutTemplate(2, "Pull", emptyList()),
                    WorkoutTemplate(3, "Leg", emptyList())
                )
            }
        }
    }

    fun onEvent(event: Events) {
        when (event) {
            is Events.OnClickAddWorkout -> {}
            is Events.OnClickWorkoutCard -> navigateToWorkoutDetails(event.id)
        }
    }

    private fun navigateToWorkoutDetails(workoutId: Long) {
        viewModelScope.launch {
            _navigation.send(Navigation.GotoWorkoutDetails(workoutId))
        }
    }
}
