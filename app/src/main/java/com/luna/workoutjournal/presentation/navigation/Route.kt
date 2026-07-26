package com.luna.workoutjournal.presentation.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

sealed interface Route: NavKey {

    @Serializable
    data object WorkoutList: Route, NavKey

    @Serializable
    data class WorkoutDetails(val id: Long): Route, NavKey

    @Serializable
    data object ExerciseList: Route, NavKey

    @Serializable
    data class ExerciseDetails(val id: Long): Route, NavKey

}
