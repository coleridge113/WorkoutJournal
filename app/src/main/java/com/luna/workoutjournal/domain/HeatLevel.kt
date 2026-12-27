package com.luna.workoutjournal.domain

/**
 * How heavy a workout was against the usual for its playlist. Saved by name, so
 * renaming one needs a database migration.
 */
enum class HeatLevel {
    ONE,
    TWO,
    THREE,
    FOUR,
    NEW_BEST
}

data class Rating(val usualGrams: Long?, val level: HeatLevel)

private const val USUAL_WORKOUTS = 8
private const val WORKOUTS_NEEDED = 3

/**
 * Compares a finished workout with the earlier ones of the same playlist.
 * [earlierVolumes] are newest first.
 */
fun rateWorkout(volumeGrams: Long, earlierVolumes: List<Long>): Rating {
    val usual = usualOf(earlierVolumes) ?: return Rating(null, HeatLevel.THREE)
    val level =
        when {
            volumeGrams > earlierVolumes.max() -> HeatLevel.NEW_BEST
            else -> levelFor(percentOfUsual(volumeGrams, usual))
        }
    return Rating(usual, level)
}

/** The average of the latest workouts, newest first; null with too few. */
fun usualOf(volumes: List<Long>): Long? = if (volumes.size < WORKOUTS_NEEDED) {
    null
} else {
    Math.round(volumes.take(USUAL_WORKOUTS).average())
}

/** How far above or below the usual, in whole percent; 0 with a usual of 0. */
fun percentOfUsual(volumeGrams: Long, usualGrams: Long): Long = if (usualGrams == 0L) {
    0
} else {
    Math.round((volumeGrams - usualGrams) * 100.0 / usualGrams)
}

private fun levelFor(percent: Long): HeatLevel = when {
    percent >= 5 -> HeatLevel.FOUR
    percent >= 0 -> HeatLevel.THREE
    percent >= -4 -> HeatLevel.TWO
    else -> HeatLevel.ONE
}
