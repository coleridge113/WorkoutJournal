package com.luna.workoutjournal.ui.components

import androidx.compose.runtime.compositionLocalOf
import com.luna.workoutjournal.domain.WeightUnit

/** The unit weights are shown and typed in, provided at the root of the app. */
val LocalWeightUnit = compositionLocalOf<WeightUnit> { error("No weight unit provided") }
