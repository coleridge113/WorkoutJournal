package com.luna.workoutjournal.domain

/** A set as it was logged. */
data class SetValues(val setNumber: Int, val weightGrams: Long, val reps: Int)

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
 * time. [planned] applies only to an exercise that was never logged.
 */
fun preFill(
    setNumber: Int,
    lastTimeSets: List<SetValues>,
    todaySets: List<SetValues>,
    planned: PreFill
): PreFill {
    val neverLogged = lastTimeSets.isEmpty()
    val sameSet = lastTimeSets.firstOrNull { it.setNumber == setNumber }
    val previousToday = todaySets.filter { it.setNumber < setNumber }.maxByOrNull { it.setNumber }

    val weight = if (setNumber == 1) sameSet?.weightGrams else previousToday?.weightGrams
    return PreFill(
        weightGrams = weight ?: planned.weightGrams.takeIf { neverLogged },
        reps = if (neverLogged) planned.reps else sameSet?.reps
    )
}
