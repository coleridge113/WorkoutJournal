package com.luna.workoutjournal.ui.components

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.luna.workoutjournal.R
import com.luna.workoutjournal.domain.WeightUnit
import com.luna.workoutjournal.domain.distanceText
import com.luna.workoutjournal.domain.formatWeight
import com.luna.workoutjournal.domain.volumeText

// The one place that picks between a kg string and its pound twin.

// [unit] is the exercise's own, or null for the app's. It has no default, so each
// caller says which.

/** A weight with its unit, as "62.5 kg" or "137.8 lb". */
@Composable
fun weightWithUnit(grams: Long, unit: WeightUnit?): String =
    withUnit(formatWeight(grams, unit ?: LocalWeightUnit.current), unit)

/** A volume with its unit, as "6,830 kg". */
@Composable
fun volumeWithUnit(grams: Long): String = withUnit(volumeText(grams, LocalWeightUnit.current), null)

/** A distance still to lift with its unit. */
@Composable
fun distanceWithUnit(grams: Long): String =
    withUnit(distanceText(grams, LocalWeightUnit.current), null)

/** A number already written, followed by the unit. */
@Composable
fun withUnit(number: String, unit: WeightUnit?): String =
    stringResource(amountString(unit ?: LocalWeightUnit.current), number)

@StringRes
fun amountString(unit: WeightUnit): Int = unit.pick(R.string.amount_kg, R.string.amount_lb)

/** Under Home's total. */
@StringRes
fun liftedIn(unit: WeightUnit): Int = unit.pick(R.string.lifted_in_kg, R.string.lifted_in_lb)

/** How a playlist's recent totals are read out. */
@StringRes
fun recentTotals(unit: WeightUnit): Int =
    unit.pick(R.string.recent_totals_kg, R.string.recent_totals_lb)

@StringRes
fun weightLabel(unit: WeightUnit): Int = unit.pick(R.string.weight_kg, R.string.weight_lb)

/** Where the body weight of a past day is set. */
@StringRes
fun dayBodyWeightLabel(unit: WeightUnit): Int =
    unit.pick(R.string.past_body_weight_kg, R.string.past_body_weight_lb)

/** Says how the sets under it are written. */
@StringRes
fun setsHeading(unit: WeightUnit): Int = unit.pick(R.string.lift_sets_kg, R.string.lift_sets_lb)

/** For a weight added to the body's. */
@StringRes
fun addedWeightLabel(unit: WeightUnit): Int = unit.pick(R.string.added_kg, R.string.added_lb)

@StringRes
fun unitLabel(unit: WeightUnit): Int = unit.pick(R.string.kg, R.string.lb)

/** Over a box that holds one side's plates. */
@StringRes
fun perSideLabel(unit: WeightUnit): Int = unit.pick(R.string.per_side_kg, R.string.per_side_lb)

/** Where a bar is typed. */
@StringRes
fun barOwnLabel(unit: WeightUnit): Int = unit.pick(R.string.bar_own_kg, R.string.bar_own_lb)

/** Opens the box of a second unit, and steps in it. */
@StringRes
fun addUnitLabel(unit: WeightUnit): Int = unit.pick(R.string.add_kg, R.string.add_lb)

@StringRes
fun lessUnitLabel(unit: WeightUnit): Int = unit.pick(R.string.less_kg, R.string.less_lb)

@StringRes
fun moreUnitLabel(unit: WeightUnit): Int = unit.pick(R.string.more_kg, R.string.more_lb)

/** The unit's name where it is chosen. */
@StringRes
fun unitChoice(unit: WeightUnit): Int = unit.pick(R.string.kg, R.string.lbs)

@StringRes
fun bodyWeightRange(unit: WeightUnit): Int =
    unit.pick(R.string.body_weight_range_kg, R.string.body_weight_range_lb)

private fun WeightUnit.pick(kg: Int, lb: Int) = when (this) {
    WeightUnit.KG -> kg
    WeightUnit.LBS -> lb
}
