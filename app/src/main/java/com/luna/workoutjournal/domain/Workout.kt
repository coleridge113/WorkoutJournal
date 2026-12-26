package com.luna.workoutjournal.domain

import java.time.LocalDate

data class Workout(
    val id: String,
    val playlistId: String,
    /** The local date the workout started on. */
    val date: LocalDate,
    val startedAt: Long,
    val finishedAt: Long? = null
)

sealed interface FinishResult {
    data class Finished(val volumeGrams: Long, val rating: Rating) : FinishResult

    /** Nothing was logged, so there is no workout any more. */
    data object Discarded : FinishResult
}
