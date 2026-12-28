package com.luna.workoutjournal.ui.workout

import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalResources
import com.luna.workoutjournal.R
import com.luna.workoutjournal.domain.WeightUnit
import com.luna.workoutjournal.domain.formatWeight
import com.luna.workoutjournal.ui.components.LocalWeightUnit

/** The words a set is written with, so tests can write one without Android. */
interface SetWords {
    fun weighted(weight: String, reps: Int): String

    fun body(reps: Int): String

    fun bodyAdded(weight: String, reps: Int): String
}

/** A share above 0 means the weight is added to the body's. */
fun setText(
    weightGrams: Long,
    reps: Int,
    sharePercent: Int?,
    unit: WeightUnit,
    words: SetWords
): String = when {
    sharePercent == null || sharePercent == 0 ->
        words.weighted(formatWeight(weightGrams, unit), reps)

    weightGrams == 0L -> words.body(reps)

    else -> words.bodyAdded(formatWeight(weightGrams, unit), reps)
}

@Composable
fun setText(weightGrams: Long, reps: Int, sharePercent: Int?): String = setText(
    weightGrams,
    reps,
    sharePercent,
    LocalWeightUnit.current,
    ResourceSetWords(LocalResources.current)
)

internal class ResourceSetWords(private val resources: Resources) : SetWords {
    override fun weighted(weight: String, reps: Int) =
        resources.getString(R.string.set_weighted, weight, reps)

    override fun body(reps: Int) = resources.getString(R.string.set_body, reps)

    override fun bodyAdded(weight: String, reps: Int) =
        resources.getString(R.string.set_body_added, weight, reps)
}
