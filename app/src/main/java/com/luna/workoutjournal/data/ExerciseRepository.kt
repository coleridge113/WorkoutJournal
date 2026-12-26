package com.luna.workoutjournal.data

import androidx.room3.withWriteTransaction
import com.luna.workoutjournal.data.db.AppDatabase
import com.luna.workoutjournal.data.db.ExerciseDao
import com.luna.workoutjournal.data.db.ExerciseEntity
import com.luna.workoutjournal.domain.Exercise
import com.luna.workoutjournal.domain.NameCheck
import com.luna.workoutjournal.domain.checkName
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

interface ExerciseRepository {
    /** The exercises not hidden, in no particular order. */
    val exercises: Flow<List<Exercise>>

    /** The exercises in any playlist that isn't deleted. */
    val usedIds: Flow<Set<String>>

    /** Saves whatever is missing from the built-in list. */
    suspend fun loadBuiltIn()

    /**
     * Saves the answered [shares] and adds [exerciseIds] to the end of the
     * playlist in that order, skipping any already there. False, changing
     * nothing, if a share would still be unknown.
     */
    suspend fun addToPlaylist(
        playlistId: String,
        exerciseIds: List<String>,
        shares: Map<String, Int>
    ): Boolean

    suspend fun createOwn(name: String, muscle: String, sharePercent: Int): CreateResult

    /** [percent] is 0 to 100. Sets already logged keep their share. */
    suspend fun setShare(exerciseId: String, percent: Int)
}

class RoomExerciseRepository(
    private val database: AppDatabase,
    private val seeder: ExerciseSeeder
) : ExerciseRepository {
    private val dao = database.exerciseDao()
    private val playlistDao = database.playlistDao()

    override val exercises: Flow<List<Exercise>>
        get() = dao.visible().map { entities -> entities.map { it.toExercise() } }

    override val usedIds: Flow<Set<String>>
        get() = playlistDao.usedExerciseIds().map { it.toSet() }

    override suspend fun loadBuiltIn() = seeder.seed()

    override suspend fun addToPlaylist(
        playlistId: String,
        exerciseIds: List<String>,
        shares: Map<String, Int>
    ): Boolean = database.withWriteTransaction {
        val entries = playlistDao.exercises(playlistId).map { it.exerciseId to it.position }
        dao.appendNew(entries, exerciseIds, shares) { added, start ->
            playlistDao.addExercises(playlistId, added, start)
        }
    }

    override suspend fun createOwn(name: String, muscle: String, sharePercent: Int): CreateResult {
        requireShare(sharePercent)
        return database.withWriteTransaction {
            when (val check = checkName(name, dao.visibleNames())) {
                is NameCheck.Ok -> {
                    val id = newId()
                    dao.insert(
                        ExerciseEntity(
                            id = id,
                            name = check.name,
                            muscle = muscle,
                            equipment = "other",
                            bodyWeightSharePercent = sharePercent,
                            isCustom = true
                        )
                    )
                    CreateResult.Created(id)
                }

                else -> CreateResult.Refused(check)
            }
        }
    }

    override suspend fun setShare(exerciseId: String, percent: Int) {
        requireShare(percent)
        dao.setShare(exerciseId, percent)
    }
}

/**
 * Adds the [exerciseIds] not yet in a list to its end. [entries] are its exercise
 * ids and positions, in order, and [insert] saves the new ones from a position.
 * False, changing nothing, if a share would still be unknown. Only inside a write
 * transaction.
 */
internal suspend fun ExerciseDao.appendNew(
    entries: List<Pair<String, Int>>,
    exerciseIds: List<String>,
    shares: Map<String, Int>,
    insert: suspend (added: List<String>, start: Int) -> Unit
): Boolean {
    val there = entries.map { it.first }.toSet()
    val added = exerciseIds.distinct().filterNot { it in there }
    val known = saveAnsweredShares(added, shares)
    // A removal leaves a gap, so the count isn't the next position.
    if (known) insert(added, (entries.lastOrNull()?.second ?: -1) + 1)
    return known
}

/**
 * For exercises about to be added to a list: saves their answered [shares]. False,
 * saving none, if one of them would still have no share. Only inside a write
 * transaction.
 */
internal suspend fun ExerciseDao.saveAnsweredShares(
    added: List<String>,
    shares: Map<String, Int>
): Boolean {
    val known = added.all { it in shares || checkNotNull(get(it)).bodyWeightSharePercent != null }
    if (known) {
        shares.filterKeys { it in added }.forEach { (id, percent) ->
            requireShare(percent)
            setShare(id, percent)
        }
    }
    return known
}

private fun requireShare(percent: Int) =
    require(percent in 0..100) { "A share is 0 to 100, not $percent" }

private fun ExerciseEntity.toExercise() =
    Exercise(id, name, muscle, bodyWeightSharePercent, isCustom)
