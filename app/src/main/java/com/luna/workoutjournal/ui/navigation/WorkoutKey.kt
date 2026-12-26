package com.luna.workoutjournal.ui.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/** A workout in progress. */
@Serializable
data class WorkoutKey(val workoutId: String) : NavKey
