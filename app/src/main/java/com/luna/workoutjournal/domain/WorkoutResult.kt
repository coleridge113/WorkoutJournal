package com.luna.workoutjournal.domain

/** How a finished workout compares, in one line. */
sealed interface ResultLine {
    data object NewBest : ResultLine

    /** Too few workouts to have a usual; [finished] so far, this one included. */
    data class NeedsMore(val finished: Int) : ResultLine

    /** This was the last workout needed: the next one has a usual. */
    data object NextTime : ResultLine

    data object MatchesBest : ResultLine

    data class AboveUsual(val percent: Long) : ResultLine

    data class BelowUsual(val percent: Long) : ResultLine

    data object SameAsUsual : ResultLine
}

/** [rating] is the one saved with the workout. [earlierVolumes] are newest first. */
fun resultLine(volumeGrams: Long, rating: Rating, earlierVolumes: List<Long>): ResultLine {
    if (rating.level == HeatLevel.NEW_BEST) return ResultLine.NewBest
    val usual = rating.usualGrams
    if (usual == null) {
        val finished = earlierVolumes.size + 1
        // Still no usual for the next one unless this was at least the third.
        return if (usualOf(earlierVolumes + volumeGrams) == null) {
            ResultLine.NeedsMore(finished)
        } else {
            ResultLine.NextTime
        }
    }
    if (volumeGrams == earlierVolumes.maxOrNull()) return ResultLine.MatchesBest

    val percent = percentOfUsual(volumeGrams, usual)
    return when {
        percent > 0 -> ResultLine.AboveUsual(percent)
        percent < 0 -> ResultLine.BelowUsual(-percent)
        else -> ResultLine.SameAsUsual
    }
}

/** How an exercise differs from last time; below 0 is a drop. */
sealed interface ExerciseChange {
    data class Weight(val grams: Long) : ExerciseChange

    data class Reps(val count: Int) : ExerciseChange
}

/**
 * The change in the heaviest set or, with the same weight, in the total reps.
 * Null when neither differs, or the exercise is missing on one side.
 */
fun exerciseChange(today: List<SetValues>, lastTime: List<SetValues>): ExerciseChange? {
    if (today.isEmpty() || lastTime.isEmpty()) return null

    val weight = today.maxOf { it.weightGrams } - lastTime.maxOf { it.weightGrams }
    if (weight != 0L) return ExerciseChange.Weight(weight)
    val reps = today.sumOf { it.reps } - lastTime.sumOf { it.reps }
    return if (reps == 0) null else ExerciseChange.Reps(reps)
}

/** In whole kg, between the two totals as they are shown. */
fun totalDifferenceKg(volumeGrams: Long, previousGrams: Long): Long =
    wholeKg(volumeGrams) - wholeKg(previousGrams)
