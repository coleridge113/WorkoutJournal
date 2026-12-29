package com.luna.workoutjournal.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import com.luna.workoutjournal.domain.WeightUnit

/** The unit weights are shown and typed in, provided at the root of the app. */
val LocalWeightUnit = compositionLocalOf<WeightUnit> { error("No weight unit provided") }

/** The unit a weight is shown in: an exercise's own, or [appUnit] where it has none. */
fun WeightUnit?.orApp(appUnit: WeightUnit): WeightUnit = this ?: appUnit

@Composable
fun WeightUnit?.orApp(): WeightUnit = orApp(LocalWeightUnit.current)
