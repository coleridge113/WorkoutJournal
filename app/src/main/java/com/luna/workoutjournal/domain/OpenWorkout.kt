package com.luna.workoutjournal.domain

import java.time.LocalDate

private const val STALE_AFTER_MILLIS = 12 * 60 * 60 * 1_000L

/** The unfinished workout, as much as is shown outside its screen. */
data class OpenWorkout(
    val id: String,
    val playlistName: String,
    /** The local date the workout started on. */
    val date: LocalDate,
    /** When the last set was logged, or the start with none. Epoch milliseconds. */
    val lastActivity: Long,
    val setCount: Int
)

/** How far one exercise of a workout has got. */
data class ExerciseProgress(val id: String, val plannedSets: Int, val loggedSets: Int) {
    val setsLeft: Int get() = (plannedSets - loggedSets).coerceAtLeast(0)
}

/** Planned sets [kept] by a swapped-out exercise and [given] to the new one. */
data class SwapSplit(val kept: Int, val given: Int)

/**
 * Whether to ask before continuing. Times are epoch milliseconds; a clock moved
 * back never makes a workout stale.
 */
fun isStale(lastActivity: Long, now: Long): Boolean = now - lastActivity > STALE_AFTER_MILLIS

/**
 * The first exercise with sets left after [currentId], wrapping round to it
 * last. Null when every one is done.
 */
fun nextUnfinished(exercises: List<ExerciseProgress>, currentId: String): String? {
    val after = exercises.indexOfFirst { it.id == currentId } + 1
    val inTurn = exercises.drop(after) + exercises.take(after)
    return inTurn.firstOrNull { it.setsLeft > 0 }?.id
}

/** [currentId] while it has sets left, else the next that does. Null when every one is done. */
fun stayOrNext(exercises: List<ExerciseProgress>, currentId: String): String? =
    exercises.firstOrNull { it.id == currentId && it.setsLeft > 0 }?.id
        ?: nextUnfinished(exercises, currentId)

/** The number an exercise's next set gets, after those in [logged]. */
fun nextSetNumber(logged: Iterable<Int>): Int = (logged.maxOrNull() ?: 0) + 1

fun setsLeft(exercises: List<ExerciseProgress>): Int = exercises.sumOf { it.setsLeft }

/** With no sets [given], there is nothing to swap. */
fun swapSplit(plannedSets: Int, loggedSets: Int): SwapSplit {
    val kept = loggedSets.coerceIn(0, plannedSets)
    return SwapSplit(kept, plannedSets - kept)
}
