package com.luna.workoutjournal.ui.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/** The result of a workout just finished. */
@Serializable
data class FinishKey(val workoutId: String) : NavKey
