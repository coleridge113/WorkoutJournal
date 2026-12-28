package com.luna.workoutjournal.domain

/** A finished workout as its page shows it. */
data class PastWorkout(
    /** With the results as they are saved. */
    val workout: DayWorkout,
    /** The workout's own list, in order. */
    val exercises: List<PastExercise>,
    val note: String? = null
)

/** One exercise of a finished workout. A null share is unknown. */
data class PastExercise(
    val exerciseId: String,
    val name: String,
    val sharePercent: Int?,
    val plan: Plan,
    /** The working sets, by set number. */
    val sets: List<WorkoutSet>,
    /** Null when a missed set of it can't be counted. */
    val basis: SetBasis?,
    /** By their own numbers. */
    val warmUps: List<WorkoutSet> = emptyList(),
    /** The exercise's own; null is the app's. */
    val unit: WeightUnit? = null,
    val loading: Loading = Loading()
)

/** The body weight and share a missed set counts. */
data class SetBasis(val bodyWeightGrams: Long, val sharePercent: Int)

/**
 * A missed set counts what the exercise's last logged set in the workout, of
 * either kind, counted. With none, it takes [sharePercent], the exercise's share
 * now, and the body weight of the workout's latest set that has one, else
 * [savedBodyWeightGrams].
 */
fun setBasis(
    exerciseSets: List<WorkoutSet>,
    workoutSets: List<WorkoutSet>,
    sharePercent: Int?,
    savedBodyWeightGrams: Long?
): SetBasis? {
    exerciseSets.maxByOrNull { it.sequence }?.let {
        return SetBasis(it.bodyWeightGrams, it.sharePercent)
    }
    if (sharePercent == null) return null
    // A set logged with no body weight known holds 0.
    val bodyWeight =
        workoutSets.filter { it.bodyWeightGrams > 0 }.maxByOrNull { it.sequence }?.bodyWeightGrams
            ?: savedBodyWeightGrams
    if (bodyWeight == null && sharePercent > 0) return null
    return SetBasis(bodyWeight ?: 0, sharePercent)
}
