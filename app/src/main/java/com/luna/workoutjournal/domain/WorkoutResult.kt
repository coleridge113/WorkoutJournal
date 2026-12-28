package com.luna.workoutjournal.domain

import java.time.LocalDate

/** A finished workout with what it is compared with. */
data class FinishedWorkout(
    val playlistName: String,
    /** The local date the workout started on. */
    val date: LocalDate,
    val volumeGrams: Long,
    /** As saved when it was finished. */
    val rating: Rating,
    /** Of the other finished workouts of this playlist, newest first. */
    val earlierVolumes: List<Long>,
    /** Today's list, in order. */
    val exercises: List<ResultExercise>,
    val note: String? = null
) {
    /** Null the first time a playlist is done. */
    val previousVolumeGrams: Long?
        get() = earlierVolumes.firstOrNull()
}

/** An exercise's sets in this workout and in the previous one of the playlist. */
data class ResultExercise(
    val exerciseId: String,
    val name: String,
    val sets: List<SetValues>,
    val lastTimeSets: List<SetValues>,
    /** The exercise's own; null is the app's. */
    val unit: WeightUnit? = null
)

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

    return compareWithUsual(volumeGrams, usual)
}

/** Above, below or the same as the usual, in the percent the color is picked by. */
fun compareWithUsual(volumeGrams: Long, usual: Long): ResultLine {
    val percent = percentOfUsual(volumeGrams, usual)
    return when {
        percent > 0 -> ResultLine.AboveUsual(percent)
        percent < 0 -> ResultLine.BelowUsual(-percent)
        else -> ResultLine.SameAsUsual
    }
}

/** How an exercise differs from last time; below 0 is a drop. */
sealed interface ExerciseChange {
    /** [amount] is a difference in [shownAmount]. */
    data class Weight(val amount: Long) : ExerciseChange

    data class Reps(val count: Int) : ExerciseChange
}

/**
 * Weights that used body weight otherwise aren't compared.
 *
 * The change in the heaviest set or, with the same weight as [unit] shows it, in
 * the total reps. Null when neither differs, or the exercise is missing on one side.
 */
fun exerciseChange(
    today: List<SetValues>,
    lastTime: List<SetValues>,
    unit: WeightUnit
): ExerciseChange? {
    if (today.isEmpty() || lastTime.isEmpty()) return null

    val comparable = (today + lastTime).all {
        sameWeightMeaning(it.sharePercent, today.first().sharePercent)
    }
    val weight = if (!comparable) {
        0L
    } else {
        shownAmount(today.maxOf { it.weight.grams }, unit) -
            shownAmount(lastTime.maxOf { it.weight.grams }, unit)
    }
    if (weight != 0L) return ExerciseChange.Weight(weight)
    val reps = today.sumOf { it.reps } - lastTime.sumOf { it.reps }
    return if (reps == 0) null else ExerciseChange.Reps(reps)
}
