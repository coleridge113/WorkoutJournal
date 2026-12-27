package com.luna.workoutjournal.ui.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/** One finished workout's page. */
@Serializable
data class PastWorkoutKey(val workoutId: String) : NavKey
