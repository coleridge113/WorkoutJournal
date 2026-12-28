package com.luna.workoutjournal.domain

import java.time.LocalDate

/** A workout that was done and not logged, as it is to be saved on its [date]. */
data class MissedWorkout(
    /** The workout's id, so that saving it twice adds it once. */
    val id: String,
    val playlistId: String,
    val date: LocalDate,
    /** That day's; only needed with a body-weight exercise. */
    val bodyWeightGrams: Long?,
    /** In order, each with its working sets. */
    val exercises: List<MissedExercise>,
    /** The body-weight shares answered for them, to be saved too. */
    val shares: Map<String, Int> = emptyMap()
)

data class MissedExercise(val exerciseId: String, val plan: Plan, val sets: List<MissedSet>)

data class MissedSet(val weightGrams: Long, val reps: Int)
