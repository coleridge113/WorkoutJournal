package com.luna.workoutjournal.domain

/** A set as it was logged, with the share it was saved with. */
data class SetValues(val setNumber: Int, val weight: Weight, val reps: Int, val sharePercent: Int)

/** Whether an exercise with this share counts the body's weight; null is unknown. */
fun countsBodyWeight(sharePercent: Int?): Boolean = (sharePercent ?: 0) > 0

/**
 * Whether a weight at one share means the same at the other: added to body
 * weight where that counts, else all of the load. Only then is it carried or
 * compared.
 */
fun sameWeightMeaning(share: Int?, other: Int?): Boolean =
    countsBodyWeight(share) == countsBodyWeight(other)

/** What a set starts out showing. Null is blank. */
data class PreFill(val weight: Weight? = null, val reps: Int? = null) {
    fun lighter(box: WeightBox): PreFill = copy(weight = weight.lighter(box))

    fun heavier(box: WeightBox): PreFill = copy(weight = weight.heavier(box))

    // A set keeps to the same limits as a plan.
    fun withReps(reps: Int): PreFill = copy(reps = Plan().withReps(reps).reps)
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
        planned.weight.takeIf { neverLogged }
    } else {
        previous.weight.takeIf {
            sameWeightMeaning(previous.sharePercent, sharePercent)
        }
    }
    return PreFill(
        weight = weight,
        reps = if (neverLogged) planned.reps else sameSet?.reps
    )
}
