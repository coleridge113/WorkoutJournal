package com.luna.workoutjournal.data

import com.luna.workoutjournal.data.db.PlaylistDao
import com.luna.workoutjournal.data.db.PlaylistExerciseEntity
import com.luna.workoutjournal.domain.Plan

/**
 * Puts [exerciseIds] into a playlist in that order, from position [start], with
 * the default plan. Only inside a write transaction.
 */
internal suspend fun PlaylistDao.addExercises(
    playlistId: String,
    exerciseIds: List<String>,
    start: Int
) {
    val plan = Plan()
    exerciseIds.forEachIndexed { index, exerciseId ->
        insert(
            PlaylistExerciseEntity(
                id = newId(),
                playlistId = playlistId,
                exerciseId = exerciseId,
                position = start + index,
                plannedSets = plan.sets,
                plannedReps = plan.reps,
                plannedWeightGrams = plan.weightGrams
            )
        )
    }
}

/** Those listed in [ids], in that order, then the others as they were. */
internal fun <T> List<T>.inOrder(ids: List<String>, id: (T) -> String): List<T> {
    val places = ids.distinct().withIndex().associate { it.value to it.index }
    return sortedBy { places[id(it)] ?: places.size }
}

/**
 * Puts these, as held, in the order [inOrder] gives, and [save]s each one whose
 * [position] that changes. Only inside a write transaction.
 */
internal suspend fun <T> List<T>.saveOrder(
    ids: List<String>,
    id: (T) -> String,
    position: (T) -> Int,
    save: suspend (item: T, position: Int) -> Unit
) {
    inOrder(ids, id).forEachIndexed { index, item ->
        if (position(item) != index) save(item, index)
    }
}
