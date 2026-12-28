package com.luna.workoutjournal.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import com.luna.workoutjournal.domain.WeightUnit

/** A new box for another unit, so text typed in one is never read in the other. */
@Composable
internal fun PerUnit(unit: WeightUnit, content: @Composable () -> Unit) {
    key(unit) { content() }
}
