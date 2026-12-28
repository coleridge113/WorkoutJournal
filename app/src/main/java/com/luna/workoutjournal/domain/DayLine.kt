package com.luna.workoutjournal.domain

import java.time.LocalDate

/** One line about a tapped day of the heatmap. */
sealed interface DayLine {
    /** [comparison] is null when the workout has no usual. */
    data class Done(val workout: DayWorkout, val comparison: ResultLine?, val newBest: Boolean) :
        DayLine

    data object Rest : DayLine

    data object TodayEmpty : DayLine

    /** Whether a workout is unfinished couldn't be read. */
    data object TodayUnknown : DayLine

    data object TodayUnfinished : DayLine

    data object Ahead : DayLine
}

/** Against the usual saved with the workout; null when it has none. */
val DayWorkout.comparison: ResultLine?
    get() = usualGrams?.let { compareWithUsual(volumeGrams, it) }

/** One per finished workout, in the order they started; otherwise exactly one. */
fun dayLines(day: DaySquare, openWorkoutDate: LocalDate?): List<DayLine> {
    if (day.workouts.isNotEmpty()) {
        return day.workouts.map { workout ->
            DayLine.Done(
                workout = workout,
                comparison = workout.comparison,
                newBest = workout.level == HeatLevel.NEW_BEST
            )
        }
    }
    return listOf(
        when (day.time) {
            DayTime.PAST -> DayLine.Rest

            DayTime.TODAY ->
                if (openWorkoutDate == day.date) DayLine.TodayUnfinished else DayLine.TodayEmpty

            DayTime.FUTURE -> DayLine.Ahead
        }
    )
}
