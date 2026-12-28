package com.luna.workoutjournal.ui.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/** One exercise's history. */
@Serializable
data class LiftKey(val exerciseId: String) : NavKey
