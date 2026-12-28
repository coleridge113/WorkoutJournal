package com.luna.workoutjournal.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

const val WEEKS_SHOWN = 8

/** The Sunday its week starts on, as on Home. */
fun weekStart(date: LocalDate): LocalDate =
    date.with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY))

/** The Sunday of the oldest week shown. */
fun firstDayShown(today: LocalDate): LocalDate = weekStart(today).minusWeeks(WEEKS_SHOWN - 1L)

/** The working sets of one muscle on one day, as the database counts them. */
data class MuscleDay(val muscle: String, val date: LocalDate, val sets: Int)

/** [muscles] are all those of the exercise list, with sets or without. */
data class MuscleSets(val days: List<MuscleDay>, val muscles: List<String>)

/** The sets of one muscle in each week shown, the oldest first. */
data class MuscleWeeks(val muscle: String, val sets: List<Int>) {
    val thisWeek: Int get() = sets[WEEKS_SHOWN - 1]
    val lastWeek: Int get() = sets[WEEKS_SHOWN - 2]
}

data class WeeklySets(val rows: List<MuscleWeeks>, val without: List<String>) {
    /** The highest count of any muscle in any week. */
    val most: Int get() = rows.maxOfOrNull { it.sets.max() } ?: 0
}

/**
 * The eight weeks up to today's, ignoring any other day. The most sets come
 * first, then A to Z; the muscles with none are named A to Z.
 */
fun weeklySets(read: MuscleSets, today: LocalDate): WeeklySets {
    val first = firstDayShown(today)
    val shown = first..weekStart(today).plusDays(6)
    val rows =
        read.days
            .filter { it.date in shown }
            .groupBy { it.muscle }
            .map { (muscle, days) ->
                val sets = MutableList(WEEKS_SHOWN) { 0 }
                days.forEach {
                    sets[ChronoUnit.WEEKS.between(first, it.date).toInt()] += it.sets
                }
                MuscleWeeks(muscle, sets)
            }
            .sortedWith(
                compareByDescending<MuscleWeeks> { it.sets.sum() }.thenBy { it.muscle }
            )
    val trained = rows.map { it.muscle }.toSet()
    return WeeklySets(rows, read.muscles.filterNot { it in trained }.sorted())
}

/** Each count against [most], from 0 to 1; all 0 when there is nothing to show. */
fun barHeights(sets: List<Int>, most: Int): List<Float> =
    sets.map { if (most == 0) 0f else it.toFloat() / most }
