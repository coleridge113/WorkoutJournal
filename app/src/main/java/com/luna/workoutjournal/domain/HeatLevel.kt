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
    if (earlierVolumes.size < WORKOUTS_NEEDED) return Rating(null, HeatLevel.THREE)

    val usual = Math.round(earlierVolumes.take(USUAL_WORKOUTS).average())
    val level =
        when {
            volumeGrams > earlierVolumes.max() -> HeatLevel.NEW_BEST
            usual == 0L -> HeatLevel.THREE
            else -> levelFor(Math.round((volumeGrams - usual) * 100.0 / usual))
        }
    return Rating(usual, level)
}

private fun levelFor(percent: Long): HeatLevel = when {
    percent >= 5 -> HeatLevel.FOUR
    percent >= 0 -> HeatLevel.THREE
    percent >= -4 -> HeatLevel.TWO
    else -> HeatLevel.ONE
}
