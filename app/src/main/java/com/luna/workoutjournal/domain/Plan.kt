package com.luna.workoutjournal.domain

// Under their own names, they would be hidden by the ones in [Plan].
import com.luna.workoutjournal.domain.longerRest as oneStepLonger
import com.luna.workoutjournal.domain.shorterRest as oneStepShorter
import kotlinx.serialization.Serializable

private val SETS = 1..20
private val REPS = 1..100
internal val WEIGHT_GRAMS = 0L..1_000_000L

/**
 * What an exercise in a playlist plans for the first time it is done. A null
 * weight is blank and a null rest is the default one. Change one with the
 * functions here, which keep to the limits.
 */
@Serializable
data class Plan(
    val sets: Int = 3,
    val reps: Int? = 10,
    val weightGrams: Long? = null,
    val restSeconds: Int? = null
) {
    fun withSets(sets: Int): Plan = copy(sets = sets.coerceIn(SETS))

    fun withReps(reps: Int): Plan = copy(reps = reps.coerceIn(REPS))

    fun withWeight(grams: Long?): Plan = copy(weightGrams = grams?.coerceIn(WEIGHT_GRAMS))

    fun heavier(unit: WeightUnit): Plan = withWeight(heavier(weightGrams, unit))

    /** A blank weight stays blank. */
    fun lighter(unit: WeightUnit): Plan = withWeight(lighter(weightGrams, unit))

    fun withRest(seconds: Int?): Plan = copy(restSeconds = seconds?.coerceIn(REST_SECONDS))

    fun longerRest(defaultRest: Int): Plan =
        withRest(oneStepLonger(restLength(restSeconds, defaultRest)))

    fun shorterRest(defaultRest: Int): Plan =
        withRest(oneStepShorter(restLength(restSeconds, defaultRest)))
}
