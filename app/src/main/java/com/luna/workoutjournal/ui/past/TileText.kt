package com.luna.workoutjournal.ui.past

import com.luna.workoutjournal.domain.WeightUnit
import com.luna.workoutjournal.domain.formatWeight

/** The words a set's tile is written with, so tests can write one without Android. */
interface TileWords {
    fun weighted(weight: String, unit: WeightUnit): String

    fun body(): String

    fun bodyAdded(weight: String): String

    /** In the place of a weight that is blank. */
    fun blank(): String
}

/** The weight line of a tile. A share above 0 means it is added to the body's. */
fun tileWeight(grams: Long?, sharePercent: Int?, unit: WeightUnit, words: TileWords): String =
    when {
        grams == null -> words.weighted(words.blank(), unit)

        sharePercent == null || sharePercent == 0 ->
            words.weighted(formatWeight(grams, unit), unit)

        grams == 0L -> words.body()

        else -> words.bodyAdded(formatWeight(grams, unit))
    }
