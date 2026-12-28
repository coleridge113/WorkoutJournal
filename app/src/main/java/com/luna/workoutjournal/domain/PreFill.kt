package com.luna.workoutjournal.domain

/** A set as it was logged, with the share it was saved with. */
data class SetValues(
    val setNumber: Int,
    val weightGrams: Long,
    val reps: Int,
    val sharePercent: Int
)

/**
 * Whether a weight at one share means the same at the other: added to body
 * weight above 0, else all of the load. Only then is it carried or compared.
 */
fun sameWeightMeaning(share: Int, other: Int): Boolean = (share > 0) == (other > 0)

/** What a set starts out showing. Null is blank. */
data class PreFill(val weightGrams: Long? = null, val reps: Int? = null) {
    // A set keeps to the same limits and steps as a plan.
    private val asPlan get() = Plan(reps = reps, weightGrams = weightGrams)

    fun lighter(unit: WeightUnit): PreFill = copy(weightGrams = asPlan.lighter(unit).weightGrams)

    fun heavier(unit: WeightUnit): PreFill = copy(weightGrams = asPlan.heavier(unit).weightGrams)

    fun withReps(reps: Int): PreFill = copy(reps = asPlan.withReps(reps).reps)
}

/**
 * Weight follows the previous set today. Reps follow the same set number last
 * time. [planned] applies only to an exercise that was never logged. The weight
 * of a set that used body weight otherwise than [sharePercent] does is left blank.
 */
fun preFill(
    setNumber: Int,
    lastTimeSets: List<SetValues>,
    todaySets: List<SetValues>,
    planned: PreFill,
    sharePercent: Int?
): PreFill {
    val neverLogged = lastTimeSets.isEmpty()
    val sameSet = lastTimeSets.firstOrNull { it.setNumber == setNumber }
    val previousToday = todaySets.filter { it.setNumber < setNumber }.maxByOrNull { it.setNumber }

    val previous = if (setNumber == 1) sameSet else previousToday
    val weight = if (previous == null) {
        planned.weightGrams.takeIf { neverLogged }
    } else {
        previous.weightGrams.takeIf {
            sameWeightMeaning(previous.sharePercent, sharePercent ?: 0)
        }
    }
    return PreFill(
        weightGrams = weight,
        reps = if (neverLogged) planned.reps else sameSet?.reps
    )
}
