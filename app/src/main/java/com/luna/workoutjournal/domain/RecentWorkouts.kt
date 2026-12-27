package com.luna.workoutjournal.domain

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** The most recent workouts anything shows of one playlist. */
private const val RECENT_WORKOUTS = 6

/** What the finished workouts of one playlist add up to. */
data class PlaylistRecord(
    /** Includes the latest workout, as the next one is compared with it. */
    val usualGrams: Long?,
    val bestGrams: Long,
    val count: Int,
    /** Oldest first. */
    val recent: List<DayWorkout>
)

/** [newestFirst] is every finished workout of the playlist, and isn't empty. */
fun playlistRecord(newestFirst: List<DayWorkout>): PlaylistRecord {
    val volumes = newestFirst.map { it.volumeGrams }
    return PlaylistRecord(
        usualGrams = usualOf(volumes),
        bestGrams = volumes.max(),
        count = volumes.size,
        recent = newestFirst.take(RECENT_WORKOUTS).reversed()
    )
}

/** How a workout's day is written. */
enum class DayName {
    TODAY,
    WEEKDAY,
    DATE
}

fun dayName(date: LocalDate, today: LocalDate): DayName =
    when (ChronoUnit.DAYS.between(date, today)) {
        0L -> DayName.TODAY
        in 1L..6L -> DayName.WEEKDAY
        else -> DayName.DATE
    }
