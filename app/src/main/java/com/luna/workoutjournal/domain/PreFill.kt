package com.luna.workoutjournal.domain

/** A set as it was logged. */
data class SetValues(val setNumber: Int, val weightGrams: Long, val reps: Int)

/** What a set starts out showing. Null is blank. */
data class PreFill(val weightGrams: Long? = null, val reps: Int? = null)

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
