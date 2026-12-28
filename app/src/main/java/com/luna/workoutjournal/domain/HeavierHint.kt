package com.luna.workoutjournal.domain

/**
 * The weight to suggest going up from: last time's, if every set of the plan it
 * had and of today's, whichever asks more, was done with its reps at that one
 * weight. Null otherwise, without planned reps last time, and if a set used body
 * weight otherwise than [sharePercent] does.
 */
fun earnedWeight(
    lastTimeSets: List<SetValues>,
    lastTimePlan: Plan?,
    plan: Plan,
    sharePercent: Int?
): Long? {
    val lastReps = lastTimePlan?.reps ?: return null
    val reps = maxOf(lastReps, plan.reps ?: 0)
    val bySet = lastTimeSets.associateBy { it.setNumber }
    val planned = (1..maxOf(lastTimePlan.sets, plan.sets)).map { bySet[it] ?: return null }
    val weight = planned.firstOrNull()?.weightGrams ?: return null
    return weight.takeIf {
        it > 0 && it < WEIGHT_GRAMS.last &&
            planned.all { set ->
                set.weightGrams == weight && set.reps >= reps &&
                    sameWeightMeaning(set.sharePercent, sharePercent ?: 0)
            }
    }
}
