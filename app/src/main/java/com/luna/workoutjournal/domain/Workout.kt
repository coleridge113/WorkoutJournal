package com.luna.workoutjournal.domain

import java.time.LocalDate

/** The body weights that can be saved. */
val BODY_WEIGHT_GRAMS = 20_000L..300_000L

/** An unfinished workout as its screen shows it. */
data class WorkoutDetail(
    val id: String,
    val playlistName: String,
    /** The local date the workout started on. */
    val date: LocalDate,
    /** When the last set was logged, or the start with none. Epoch milliseconds. */
    val lastActivity: Long,
    /** The saved body weight; null until it is given. */
    val bodyWeightGrams: Long?,
    /** Of the finished workouts of this playlist, newest first. */
    val earlierVolumes: List<Long>,
    /** Today's list, in order. */
    val exercises: List<WorkoutExercise>,
    /** The app's; an exercise may have its own. */
    val unit: WeightUnit = WeightUnit.KG
) {
    /** Sets of both kinds. */
    val loggedCount: Int
        get() = exercises.sumOf { it.sets.size + it.warmUps.size }

    /** Null before the first working set: warm-ups count in no figure. */
    val volumeGrams: Long?
        get() =
            exercises
                .flatMap { it.sets }
                .takeIf { it.isNotEmpty() }
                ?.sumOf {
                    setVolumeGrams(it.weight.grams, it.reps, it.bodyWeightGrams, it.sharePercent)
                }
}

/** One exercise of today's list. A null share is unknown. */
data class WorkoutExercise(
    val exerciseId: String,
    val name: String,
    val sharePercent: Int?,
    val plan: Plan,
    /** The rest after a set of it, with the default filled in; 0 is off. */
    val restSeconds: Int,
    /** Today's working sets, by set number. */
    val sets: List<WorkoutSet>,
    val lastTimeSets: List<SetValues>,
    /** Today's warm-ups, by their own numbers. */
    val warmUps: List<WorkoutSet> = emptyList(),
    val note: String? = null,
    /**
     * What was planned in the workout [lastTimeSets] is from; null if a later one
     * missed the exercise.
     */
    val lastTimePlan: Plan? = null,
    /** The exercise's own; null is the app's. */
    val unit: WeightUnit? = null,
    val loading: Loading = Loading()
)

/** A set logged today, with the body weight and share it counts. */
data class WorkoutSet(
    val id: String,
    val setNumber: Int,
    val weight: Weight,
    val reps: Int,
    val bodyWeightGrams: Long,
    val sharePercent: Int,
    val loggedAt: Long,
    /** The order logged across the workout; the highest is the newest. */
    val sequence: Int,
    val isWarmUp: Boolean = false
)

/** What came of asking to start a playlist. */
sealed interface StartResult {
    /** A new workout, or the one already open for this playlist. */
    data class Started(val workoutId: String) : StartResult

    /**
     * Another playlist's workout has sets and isn't finished. With only warm-ups
     * it can't be, so [canFinish] is false.
     */
    data class OtherOpen(
        val workoutId: String,
        val playlistName: String,
        val canFinish: Boolean = true
    ) : StartResult

    /** The playlist is empty or deleted. */
    data object CannotStart : StartResult
}

sealed interface FinishResult {
    data class Finished(val volumeGrams: Long, val rating: Rating) : FinishResult

    /** Nothing was logged, so there is no workout any more. */
    data object Discarded : FinishResult

    /** Only warm-ups are logged, so it stays unfinished, unchanged. */
    data object OnlyWarmUps : FinishResult
}
