package com.luna.workoutjournal.domain

import java.math.BigDecimal
import java.math.RoundingMode

private val SETS = 1..20
private val REPS = 1..100
private val WEIGHT_GRAMS = 0L..1_000_000L
private const val WEIGHT_STEP_GRAMS = 2_500L
private val REST_SECONDS = 0..600
private const val REST_STEP_SECONDS = 15

/**
 * What an exercise in a playlist plans for the first time it is done. A null
 * weight is blank and a null rest is the default one. Change one with the functions here, which keep to the limits.
 */
data class Plan(
    val sets: Int = 3,
    val reps: Int? = 10,
    val weightGrams: Long? = null,
    val restSeconds: Int? = null
) {
    fun withSets(sets: Int): Plan = copy(sets = sets.coerceIn(SETS))

    fun withReps(reps: Int): Plan = copy(reps = reps.coerceIn(REPS))

    fun withWeight(grams: Long?): Plan = copy(weightGrams = grams?.coerceIn(WEIGHT_GRAMS))

    fun heavier(): Plan = withWeight((weightGrams ?: 0) + WEIGHT_STEP_GRAMS)

    /** A blank weight stays blank. */
    fun lighter(): Plan = withWeight(weightGrams?.minus(WEIGHT_STEP_GRAMS))

    fun withRest(seconds: Int?): Plan = copy(restSeconds = seconds?.coerceIn(REST_SECONDS))

    fun longerRest(defaultRest: Int = DEFAULT_REST_SECONDS): Plan =
        withRest(restLength(restSeconds, defaultRest) + REST_STEP_SECONDS)

    fun shorterRest(defaultRest: Int = DEFAULT_REST_SECONDS): Plan =
        withRest(restLength(restSeconds, defaultRest) - REST_STEP_SECONDS)
}

private val kilograms = Regex("""\d+([.,]\d*)?|[.,]\d+""")

/** Typed kilograms as grams, or null if it isn't a number. The limits are [Plan]'s. */
fun parseKg(text: String): Long? {
    val typed = text.trim()
    if (!kilograms.matches(typed)) return null
    return BigDecimal(typed.replace(',', '.'))
        .movePointRight(3)
        .setScale(0, RoundingMode.HALF_UP)
        .min(BigDecimal.valueOf(Long.MAX_VALUE))
        .toLong()
}
