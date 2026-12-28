package com.luna.workoutjournal.data

import com.luna.workoutjournal.data.db.ExerciseDao

/** An exercise's place in a list: a playlist's or today's. */
internal data class ListEntry(val exerciseId: String, val position: Int)

/**
 * Adds the [exerciseIds] not yet in a list, and not deleted, to its end. [entries] are what it
 * holds, in order, and [insert] saves the new ones from a position. False,
 * changing nothing, if a share would still be unknown. [shareChanged] is as for
 * [saveAnsweredShares]. Only inside a write transaction.
 */
internal suspend fun ExerciseDao.appendNew(
    entries: List<ListEntry>,
    exerciseIds: List<String>,
    shares: Map<String, Int>,
    shareChanged: suspend (exerciseId: String) -> Unit,
    insert: suspend (added: List<String>, start: Int) -> Unit
): Boolean {
    val there = entries.map { it.exerciseId }.toSet()
    // One picked may have been deleted since.
    val added = exerciseIds.distinct().filterNot { it in there || isDeleted(it) }
    val known = saveAnsweredShares(added, shares, shareChanged)
    // A removal leaves a gap, so the count isn't the next position.
    if (known) insert(added, (entries.lastOrNull()?.position ?: -1) + 1)
    return known
}

internal suspend fun ExerciseDao.isDeleted(exerciseId: String) = get(exerciseId)?.hiddenAt != null

/**
 * For exercises about to be added to a list: saves their answered [shares]. False,
 * saving none, if one of them would still have no share. [shareChanged] hears of
 * each exercise whose share is now another one. Only inside a write transaction.
 */
internal suspend fun ExerciseDao.saveAnsweredShares(
    added: List<String>,
    shares: Map<String, Int>,
    shareChanged: suspend (exerciseId: String) -> Unit
): Boolean {
    val known = added.all { it in shares || checkNotNull(get(it)).bodyWeightSharePercent != null }
    if (known) {
        shares.filterKeys { it in added }.forEach { (id, percent) ->
            changeShare(id, percent, shareChanged)
        }
    }
    return known
}

/**
 * Saves an exercise's share. [shareChanged] hears of it if it is now another one.
 * Only inside a write transaction.
 */
internal suspend fun ExerciseDao.changeShare(
    exerciseId: String,
    percent: Int,
    shareChanged: suspend (exerciseId: String) -> Unit
) {
    requireShare(percent)
    val before = get(exerciseId) ?: return
    setShare(exerciseId, percent)
    if (before.bodyWeightSharePercent != percent) shareChanged(exerciseId)
}

internal fun requireShare(percent: Int) =
    require(percent in 0..100) { "A share is 0 to 100, not $percent" }
