package com.luna.workoutjournal.ui.playlists

import com.luna.workoutjournal.domain.DayWorkout
import com.luna.workoutjournal.domain.HeatLevel
import com.luna.workoutjournal.domain.playlistRecord
import java.time.LocalDate

/** The record of a playlist with [count] finished workouts, one a day. */
internal fun record(count: Int) = playlistRecord(
    (count downTo 1).map {
        DayWorkout("w$it", LocalDate.of(2026, 12, it), "Pull day", it * 1_000L, HeatLevel.THREE)
    }
)
