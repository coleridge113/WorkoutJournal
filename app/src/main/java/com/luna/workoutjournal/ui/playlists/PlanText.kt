package com.luna.workoutjournal.ui.playlists

import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalResources
import com.luna.workoutjournal.R
import com.luna.workoutjournal.domain.Plan
import com.luna.workoutjournal.domain.WeightUnit
import com.luna.workoutjournal.domain.formatWeight
import com.luna.workoutjournal.domain.readWeight
import com.luna.workoutjournal.ui.components.LocalWeightUnit
import com.luna.workoutjournal.ui.components.amountString

/** The words a plan is written with, so tests can write one without Android. */
interface PlanWords {
    fun sets(sets: Int): String

    fun setsOfReps(sets: Int, reps: Int): String

    fun weight(plan: String, weight: String): String

    fun bodyWeight(plan: String): String

    fun bodyWeightAdded(plan: String, weight: String): String

    /** A number with its unit. */
    fun amount(number: String, unit: WeightUnit): String
}

/** A share above 0 means a weight is added to the body's; an unknown one doesn't. */
fun planText(plan: Plan, sharePercent: Int?, unit: WeightUnit, words: PlanWords): String {
    val base = plan.reps?.let { words.setsOfReps(plan.sets, it) } ?: words.sets(plan.sets)
    val grams = plan.weightGrams
    val weight = grams?.let { words.amount(formatWeight(it, unit), unit) }
    return when {
        sharePercent != null && sharePercent > 0 ->
            if (weight == null || grams == 0L) {
                words.bodyWeight(base)
            } else {
                words.bodyWeightAdded(base, weight)
            }

        weight != null -> words.weight(base, weight)

        else -> base
    }
}

/** [unit] is the exercise's own, or null for the app's. */
@Composable
fun planText(plan: Plan, sharePercent: Int?, unit: WeightUnit?): String = planText(
    plan,
    sharePercent,
    unit ?: LocalWeightUnit.current,
    ResourcePlanWords(LocalResources.current)
)

private class ResourcePlanWords(private val resources: Resources) : PlanWords {
    override fun sets(sets: Int) = resources.getQuantityString(R.plurals.plan_sets, sets, sets)

    override fun setsOfReps(sets: Int, reps: Int) =
        resources.getQuantityString(R.plurals.plan_sets_of_reps, sets, sets, reps)

    override fun weight(plan: String, weight: String) =
        resources.getString(R.string.plan_weight, plan, weight)

    override fun bodyWeight(plan: String) = resources.getString(R.string.plan_body_weight, plan)

    override fun bodyWeightAdded(plan: String, weight: String) =
        resources.getString(R.string.plan_body_weight_added, plan, weight)

    override fun amount(number: String, unit: WeightUnit) =
        resources.getString(amountString(unit), number)
}

/** The numbers of a plan, each of which can be typed. */
enum class PlanField { Sets, Reps, Weight }

/**
 * [plan] with a typed number, taken to the nearest limit. An empty weight is
 * blank; empty sets or reps, and anything unreadable, change nothing. A weight
 * is read in [unit], which only a weight needs, and one that reads as the present
 * weight does is that weight.
 */
fun typedPlan(plan: Plan, field: PlanField, text: String, unit: WeightUnit?): Plan = when (field) {
    PlanField.Sets -> wholeNumber(text)?.let(plan::withSets) ?: plan

    PlanField.Reps -> wholeNumber(text)?.let(plan::withReps) ?: plan

    PlanField.Weight ->
        if (text.isBlank()) {
            plan.withWeight(null)
        } else {
            readWeight(text, checkNotNull(unit), plan.weightGrams)
                ?.let(plan::withWeight)
                ?: plan
        }
}

/** A typed body-weight share, or null unless it is 0 to 100. */
fun parseShare(text: String): Int? = text.trim().toIntOrNull()?.takeIf { it in 0..100 }

/** Digits only; a number too big for an Int is still a big number. */
private fun wholeNumber(text: String): Int? {
    val digits = text.trim()
    if (digits.isEmpty() || !digits.all { it in '0'..'9' }) return null
    return digits.toIntOrNull() ?: Int.MAX_VALUE
}
