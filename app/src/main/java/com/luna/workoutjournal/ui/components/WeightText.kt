package com.luna.workoutjournal.ui.components

import androidx.annotation.StringRes
import com.luna.workoutjournal.R
import com.luna.workoutjournal.domain.WeightUnit

// The one place that picks between a kg string and its pound twin.

@StringRes
fun weightLabel(unit: WeightUnit): Int = unit.pick(R.string.weight_kg, R.string.weight_lb)

/** For a weight added to the body's. */
@StringRes
fun addedWeightLabel(unit: WeightUnit): Int = unit.pick(R.string.added_kg, R.string.added_lb)

@StringRes
fun unitLabel(unit: WeightUnit): Int = unit.pick(R.string.kg, R.string.lb)

@StringRes
fun bodyWeightRange(unit: WeightUnit): Int =
    unit.pick(R.string.body_weight_range_kg, R.string.body_weight_range_lb)

private fun WeightUnit.pick(kg: Int, lb: Int) = when (this) {
    WeightUnit.KG -> kg
    WeightUnit.LBS -> lb
}
