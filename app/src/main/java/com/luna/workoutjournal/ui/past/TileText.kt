package com.luna.workoutjournal.ui.past

import com.luna.workoutjournal.domain.Weight
import com.luna.workoutjournal.domain.WeightUnit
import com.luna.workoutjournal.ui.components.markedWeight
import com.luna.workoutjournal.ui.components.orApp

/** The words a set's tile is written with, so tests can write one without Android. */
interface TileWords {
    fun weighted(weight: String, unit: WeightUnit): String

    fun body(): String

    fun bodyAdded(weight: String): String

    /** In the place of a weight that is blank. */
    fun blank(): String
}

/**
 * The weight line of a tile. A share above 0 means it is added to the body's.
 * [unit] is the exercise's own, or null for [appUnit].
 */
fun tileWeight(
    weight: Weight?,
    sharePercent: Int?,
    unit: WeightUnit?,
    appUnit: WeightUnit,
    words: TileWords
): String {
    val shown = unit.orApp(appUnit)
    return when {
        weight == null -> words.weighted(words.blank(), shown)

        sharePercent == null || sharePercent == 0 ->
            words.weighted(markedWeight(weight, shown), shown)

        weight.grams == 0L -> words.body()

        else -> {
            val number = markedWeight(weight, shown)
            words.bodyAdded(if (shown == appUnit) number else words.weighted(number, shown))
        }
    }
}
