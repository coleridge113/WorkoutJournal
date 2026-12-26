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
