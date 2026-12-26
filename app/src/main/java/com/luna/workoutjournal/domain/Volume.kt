package com.luna.workoutjournal.domain

/** (body weight × share + weight) × reps, to the nearest gram. */
fun setVolumeGrams(weightGrams: Long, reps: Int, bodyWeightGrams: Long, sharePercent: Int): Long {
    // Kept in hundredths of a gram until the end, so the share loses nothing.
    val hundredths = (bodyWeightGrams * sharePercent + weightGrams * 100) * reps
    return (hundredths + 50) / 100
}
