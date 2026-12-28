package com.luna.workoutjournal.domain

/**
 * The weight to suggest going up from: last time's, if every set of the plan it
 * had and of today's, whichever asks more, was done with its reps at that one
 * total. It is set 1's weight, parts included. Null otherwise, without planned
 * reps last time, and if a set used body weight otherwise than [sharePercent]
 * does.
 */
fun earnedWeight(
    lastTimeSets: List<SetValues>,
    lastTimePlan: Plan?,
    plan: Plan,
    sharePercent: Int?
): Weight? {
    val lastReps = lastTimePlan?.reps ?: return null
    val reps = maxOf(lastReps, plan.reps ?: 0)
    val bySet = lastTimeSets.associateBy { it.setNumber }
    val planned = (1..maxOf(lastTimePlan.sets, plan.sets)).map { bySet[it] ?: return null }
    val weight = planned.firstOrNull()?.weight ?: return null
    return weight.takeIf {
        it.grams > 0 && it.grams < WEIGHT_GRAMS.last &&
            planned.all { set ->
                set.weight.grams == weight.grams && set.reps >= reps &&
                    sameWeightMeaning(set.sharePercent, sharePercent ?: 0)
            }
    }
}
