package com.luna.workoutjournal.domain

import java.time.LocalDate
import java.time.YearMonth

/** A finished workout as a day of the heatmap shows it. */
data class DayWorkout(
    val id: String,
    /** The local date the workout started on. */
    val date: LocalDate,
    val playlistName: String,
    val volumeGrams: Long,
    val level: HeatLevel,
    /** As saved when it was finished; null with too few earlier workouts. */
    val usualGrams: Long? = null,
    val hasNote: Boolean = false
)

/** A finished workout and the playlist it was done from. */
data class PlaylistWorkout(val playlistId: String, val workout: DayWorkout)

enum class DayTime {
    PAST,
    TODAY,
    FUTURE
}

/** A null [level] is a day without workouts. */
data class DaySquare(
    val date: LocalDate,
    val level: HeatLevel?,
    val workouts: List<DayWorkout>,
    val time: DayTime
)

/** A month laid out in weeks that start on Sunday: [blanks] squares, then the days. */
data class MonthGrid(val blanks: Int, val days: List<DaySquare>) {
    /** Lifted in the month. */
    val totalGrams: Long
        get() = days.sumOf { day -> day.workouts.sumOf { it.volumeGrams } }

    val weeks: Int
        get() = (blanks + days.size + 6) / 7
}

fun monthGrid(month: YearMonth, today: LocalDate, workouts: List<DayWorkout>): MonthGrid {
    val byDate = workouts.groupBy { it.date }
    val days =
        (1..month.lengthOfMonth()).map { day ->
            val date = month.atDay(day)
            val onDay = byDate[date].orEmpty()
            DaySquare(
                date = date,
                level = onDay.maxOfOrNull { it.level },
                workouts = onDay,
                time =
                    when {
                        date < today -> DayTime.PAST
                        date > today -> DayTime.FUTURE
                        else -> DayTime.TODAY
                    }
            )
        }
    // Monday is 1 and Sunday 7.
    return MonthGrid(month.atDay(1).dayOfWeek.value % 7, days)
}
