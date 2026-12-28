package com.luna.workoutjournal.domain

private const val REPS_PER_WEIGHT = 30
private const val MOST_REPS = 12

/**
 * The estimated one-rep max, to the nearest gram: the weight × (1 + reps ÷ 30),
 * with one rep as the weight itself and no more than 12 counted. The body weight
 * lifted with it is added for this, and taken off again.
 */
fun oneRepMaxGrams(weightGrams: Long, reps: Int, bodyWeightGrams: Long, sharePercent: Int): Long {
    val counted = if (reps <= 1) 0 else minOf(reps, MOST_REPS)
    // In hundredths of a gram, as in [setVolumeGrams].
    val hundredths = bodyWeightGrams * sharePercent + weightGrams * 100
    val step = REPS_PER_WEIGHT * 100L
    return weightGrams + (hundredths * counted + step / 2) / step
}
