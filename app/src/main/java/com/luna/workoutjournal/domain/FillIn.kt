package com.luna.workoutjournal.domain

import java.time.LocalDate

/** What the page for adding a workout to a day starts from. */
data class FillIn(
    val playlistName: String,
    /** The day the numbers are from; null if the playlist wasn't done before. */
    val lastDate: LocalDate?,
    /** The saved one. */
    val bodyWeightGrams: Long?,
    /**
     * Of the finished workouts the added one will be rated against, newest
     * first.
     */
    val earlierVolumes: List<Long>,
    /** The playlist's, in order. */
    val exercises: List<DraftExercise>
)

/** By playlist id, when it was last done before [date]. [history] is newest first. */
fun lastDoneBefore(history: List<PlaylistWorkout>, date: LocalDate): Map<String, LocalDate> =
    history.filter { it.workout.date < date }
        .groupBy { it.playlistId }
        .mapValues { it.value.first().workout.date }
