package com.luna.workoutjournal.data

import androidx.room3.withWriteTransaction
import com.luna.workoutjournal.data.db.AppDatabase
import com.luna.workoutjournal.data.db.ExerciseEntity
import com.luna.workoutjournal.data.db.SyncKind
import com.luna.workoutjournal.domain.Exercise
import com.luna.workoutjournal.domain.NameCheck
import com.luna.workoutjournal.domain.checkName
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

interface ExerciseRepository {
    /** The exercises not hidden, in no particular order. */
    val exercises: Flow<List<Exercise>>

    /** The exercises in any playlist that isn't deleted. */
    val usedIds: Flow<Set<String>>

    /** Saves whatever is missing from the built-in list. */
    suspend fun loadBuiltIn()

    suspend fun createOwn(name: String, muscle: String, sharePercent: Int): CreateResult

    /** [percent] is 0 to 100. Sets already logged keep their share. */
    suspend fun setShare(exerciseId: String, percent: Int)
}

class RoomExerciseRepository(
    private val database: AppDatabase,
    private val seeder: ExerciseSeeder,
    private val now: () -> Instant
) : ExerciseRepository {
    private val dao = database.exerciseDao()
    private val playlistDao = database.playlistDao()
    private val sync = database.syncDao()

    override val exercises: Flow<List<Exercise>>
        get() = dao.visible().map { entities -> entities.map { it.toExercise() } }

    override val usedIds: Flow<Set<String>>
        get() = playlistDao.usedExerciseIds().map { it.toSet() }

    override suspend fun loadBuiltIn() = seeder.seed()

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
                    sync.markNow(SyncKind.EXERCISE, id, now)
                    CreateResult.Created(id)
                }

                else -> CreateResult.Refused(check)
            }
        }
    }

    override suspend fun setShare(exerciseId: String, percent: Int) {
        database.withWriteTransaction {
            dao.changeShare(exerciseId, percent) { sync.markNow(SyncKind.EXERCISE, it, now) }
        }
    }
}

private fun ExerciseEntity.toExercise() =
    Exercise(id, name, muscle, bodyWeightSharePercent, isCustom)
