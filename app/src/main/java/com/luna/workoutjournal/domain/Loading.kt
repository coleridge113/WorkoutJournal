package com.luna.workoutjournal.domain

import kotlinx.serialization.Serializable

/** A bar, from none to 100 kg. */
val BAR_GRAMS = 0L..100_000L

private const val NO_BAR = 0L
private const val OLYMPIC_KG_BAR = 20_000L

/** 20, 15 and 10 kg. */
private val KG_BARS = listOf(OLYMPIC_KG_BAR, 15_000L, 10_000L, NO_BAR)

/** 45, 35 and 25 lb. */
private val LB_BARS = listOf(20_412L, 15_876L, 11_340L, NO_BAR)

private const val BAR_KG_STEP_GRAMS = 500L
private const val BAR_LB_STEP_TENTHS = 10L

/**
 * How an exercise is loaded: whether its weight is typed as one side's plates,
 * and the bar under them. [pickedBarGrams] is null until one is picked.
 */
@Serializable
data class Loading(
    val perSide: Boolean = false,
    val pickedBarGrams: Long? = null,
    val isBarbell: Boolean = false
) {
    /** The picked bar; else the Olympic one in [shown] on a barbell, and none elsewhere. */
    fun barGrams(shown: WeightUnit): Long =
        pickedBarGrams ?: if (isBarbell) barChoices(shown).first() else NO_BAR

    /**
     * The bar under a weight typed per side, or null where it is typed as a total:
     * with the toggle off, and on an exercise that uses body weight.
     */
    fun barFor(shown: WeightUnit, sharePercent: Int?): Long? =
        barGrams(shown).takeIf { perSide && !countsBodyWeight(sharePercent) }
}

/** The bars to pick from, the Olympic one first. */
fun barChoices(shown: WeightUnit): List<Long> = when (shown) {
    WeightUnit.KG -> KG_BARS
    WeightUnit.LBS -> LB_BARS
}

/** One step up: half a kilogram or a pound. */
fun heavierBar(grams: Long, unit: WeightUnit): Long =
    stepUp(grams, unit, BAR_KG_STEP_GRAMS, BAR_LB_STEP_TENTHS).coerceIn(BAR_GRAMS)

/** As [heavierBar], one step down. */
fun lighterBar(grams: Long, unit: WeightUnit): Long =
    stepDown(grams, unit, BAR_KG_STEP_GRAMS, BAR_LB_STEP_TENTHS).coerceIn(BAR_GRAMS)
