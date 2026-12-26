package com.luna.workoutjournal.domain

/** What came of asking to start a playlist. */
sealed interface StartResult {
    /** A new workout, or the one already open for this playlist. */
    data class Started(val workoutId: String) : StartResult

    /** Another playlist's workout has sets and isn't finished. */
    data class OtherOpen(val workoutId: String, val playlistName: String) : StartResult

    /** The playlist is empty or deleted. */
    data object CannotStart : StartResult
}

/** The finished workout that started last. */
data class FinishedSummary(val playlistName: String, val volumeGrams: Long)

sealed interface FinishResult {
    data class Finished(val volumeGrams: Long, val rating: Rating) : FinishResult

    /** Nothing was logged, so there is no workout any more. */
    data object Discarded : FinishResult
}
