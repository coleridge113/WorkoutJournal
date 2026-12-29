package com.luna.workoutjournal.ui.workout

import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalResources
import com.luna.workoutjournal.R
import com.luna.workoutjournal.domain.Weight
import com.luna.workoutjournal.domain.WeightUnit
import com.luna.workoutjournal.ui.components.LocalWeightUnit
import com.luna.workoutjournal.ui.components.amountString
import com.luna.workoutjournal.ui.components.markedWeight
import com.luna.workoutjournal.ui.components.orApp

/** The words a set is written with, so tests can write one without Android. */
interface SetWords {
    fun weighted(weight: String, reps: Int): String

    fun body(reps: Int): String

    fun bodyAdded(weight: String, reps: Int): String

    /** A number with its unit. */
    fun withUnit(number: String, unit: WeightUnit): String
}

/**
 * A share above 0 means the weight is added to the body's. [unit] is the
 * exercise's own, or null for [appUnit]; one that differs from it is written.
 */
fun setText(
    weight: Weight,
    reps: Int,
    sharePercent: Int?,
    unit: WeightUnit?,
    appUnit: WeightUnit,
    words: SetWords
): String {
    val shown = unit.orApp(appUnit)
    val number = markedWeight(weight, shown)
    val written = if (shown == appUnit) number else words.withUnit(number, shown)
    return when {
        sharePercent == null || sharePercent == 0 -> words.weighted(written, reps)
        weight.grams == 0L -> words.body(reps)
        else -> words.bodyAdded(written, reps)
    }
}

@Composable
fun setText(weight: Weight, reps: Int, sharePercent: Int?, unit: WeightUnit?): String = setText(
    weight,
    reps,
    sharePercent,
    unit,
    LocalWeightUnit.current,
    ResourceSetWords(LocalResources.current)
)

internal class ResourceSetWords(private val resources: Resources) : SetWords {
    override fun weighted(weight: String, reps: Int) =
        resources.getString(R.string.set_weighted, weight, reps)

    override fun body(reps: Int) = resources.getString(R.string.set_body, reps)

    override fun bodyAdded(weight: String, reps: Int) =
        resources.getString(R.string.set_body_added, weight, reps)

    override fun withUnit(number: String, unit: WeightUnit) =
        resources.getString(amountString(unit), number)
}
