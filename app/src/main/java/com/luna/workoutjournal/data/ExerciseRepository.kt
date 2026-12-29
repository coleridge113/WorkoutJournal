package com.luna.workoutjournal.data

import androidx.room3.withWriteTransaction
import com.luna.workoutjournal.data.db.AppDatabase
import com.luna.workoutjournal.data.db.ExerciseEntity
import com.luna.workoutjournal.data.db.SyncKind
import com.luna.workoutjournal.domain.BAR_GRAMS
import com.luna.workoutjournal.domain.EXERCISE_NOTE_LENGTH
import com.luna.workoutjournal.domain.Exercise
import com.luna.workoutjournal.domain.Loading
import com.luna.workoutjournal.domain.NameCheck
import com.luna.workoutjournal.domain.WeightUnit
import com.luna.workoutjournal.domain.checkName
import com.luna.workoutjournal.domain.cleanNote
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

interface ExerciseRepository {
    /** The exercises not hidden, in no particular order. */
    val exercises: Flow<List<Exercise>>

    /** The exercises in any playlist that isn't deleted. */
    val usedIds: Flow<Set<String>>

    /** Saves whatever is missing from the built-in list. */
    suspend fun loadBuiltIn()

    suspend fun createOwn(name: String, muscle: String, sharePercent: Int): CreateResult

    /**
     * Changes one of your own exercises. [NameCheck.Ok] means it is saved; any
     * other check means nothing changed, as does null: it is deleted or missing.
     * Refused: a built-in one. Sets already logged keep their share.
     */
    suspend fun editOwn(id: String, name: String, muscle: String, sharePercent: Int): NameCheck?

    /**
     * Deletes one of your own exercises and takes it out of every playlist that
     * isn't deleted. Workouts keep it. Does nothing if it is deleted already or
     * missing. Refused: a built-in one.
     */
    suspend fun deleteOwn(id: String)

    /** The names of the playlists, not deleted, that hold the exercise: A to Z. */
    suspend fun playlistsWith(id: String): List<String>

    /** A deleted one too. Null if there is none. */
    suspend fun exercise(id: String): Exercise?

    /** [percent] is 0 to 100. Sets already logged keep their share. */
    suspend fun setShare(exerciseId: String, percent: Int)

    /**
     * Saves [note] as [cleanNote] leaves it; a blank one removes the note. Refused:
     * one that is then too long, and a missing exercise.
     */
    suspend fun setNote(exerciseId: String, note: String)

    /**
     * The unit its weights are shown and typed in; null is the app's. Saved sets
     * and plans stay as they are. Refused: a missing exercise.
     */
    suspend fun setUnit(exerciseId: String, unit: WeightUnit?)

    /**
     * Whether it is typed per side, and on what bar; a null bar is none picked.
     * Refused: a bar outside [BAR_GRAMS], and a missing exercise.
     */
    suspend fun setLoading(exerciseId: String, perSide: Boolean, barGrams: Long?)
}

class RoomExerciseRepository(
    private val database: AppDatabase,
    private val seeder: ExerciseSeeder,
    private val now: () -> Instant
) : ExerciseRepository {
    private val dao = database.exerciseDao()
    private val playlistDao = database.playlistDao()
    private val sync = database.syncDao()

    /**
     * Room moves a write to another thread before it queues, so two choices made
     * close together could land reversed. This is taken first, and is fair.
     */
    private val choosing = Mutex()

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

    override suspend fun editOwn(
        id: String,
        name: String,
        muscle: String,
        sharePercent: Int
    ): NameCheck? {
        requireShare(sharePercent)
        return database.withWriteTransaction {
            val saved = dao.get(id)?.takeIf { it.hiddenAt == null }
                ?: return@withWriteTransaction null
            require(saved.isCustom) { "A built-in exercise can't be edited" }
            // Two exercises from the cloud may share a name already.
            val check = if (name.trim() == saved.name) {
                NameCheck.Ok(saved.name)
            } else {
                checkName(name, dao.visibleNamesBut(id))
            }
            if (check is NameCheck.Ok) {
                sync.markingChange(SyncKind.EXERCISE, id, now, read = { dao.get(id) }) {
                    dao.edit(id, check.name, muscle, sharePercent)
                }
            }
            check
        }
    }

    override suspend fun deleteOwn(id: String) {
        database.withWriteTransaction {
            val saved = dao.get(id)?.takeIf { it.hiddenAt == null }
                ?: return@withWriteTransaction
            require(saved.isCustom) { "A built-in exercise can't be deleted" }
            dao.hide(id, now().toEpochMilli())
            sync.markNow(SyncKind.EXERCISE, id, now)
            playlistDao.holding(id).forEach { playlist ->
                sync.markingChange(
                    SyncKind.PLAYLIST,
                    playlist.id,
                    now,
                    read = { playlistDao.exercises(playlist.id) }
                ) {
                    playlistDao.removeExercise(playlist.id, id)
                }
            }
        }
    }

    override suspend fun playlistsWith(id: String): List<String> =
        playlistDao.holding(id).map { it.name }

    override suspend fun exercise(id: String): Exercise? = dao.get(id)?.toExercise()

    override suspend fun setShare(exerciseId: String, percent: Int) {
        database.withWriteTransaction {
            dao.changeShare(exerciseId, percent) { sync.markNow(SyncKind.EXERCISE, it, now) }
        }
    }

    override suspend fun setNote(exerciseId: String, note: String) {
        val saved = requireNote(note, EXERCISE_NOTE_LENGTH)
        database.withWriteTransaction {
            requireNotNull(dao.get(exerciseId)) { "No exercise" }
            sync.markingChange(
                SyncKind.EXERCISE,
                exerciseId,
                now,
                read = { dao.get(exerciseId)?.note }
            ) {
                dao.setNote(exerciseId, saved)
            }
        }
    }

    override suspend fun setUnit(exerciseId: String, unit: WeightUnit?) {
        choosing.withLock {
            database.withWriteTransaction {
                requireNotNull(dao.get(exerciseId)) { "No exercise" }
                sync.markingChange(
                    SyncKind.EXERCISE,
                    exerciseId,
                    now,
                    read = { dao.get(exerciseId)?.weightUnit }
                ) {
                    dao.setUnit(exerciseId, unit)
                }
            }
        }
    }

    override suspend fun setLoading(exerciseId: String, perSide: Boolean, barGrams: Long?) {
        require(barGrams == null || barGrams in BAR_GRAMS) { "A bar is 0 to 100,000 g" }
        choosing.withLock {
            database.withWriteTransaction {
                requireNotNull(dao.get(exerciseId)) { "No exercise" }
                sync.markingChange(
                    SyncKind.EXERCISE,
                    exerciseId,
                    now,
                    read = { dao.get(exerciseId)?.let { it.perSide to it.barGrams } }
                ) {
                    dao.setLoading(exerciseId, perSide, barGrams)
                }
            }
        }
    }
}

/** How the exercise is loaded, as every read gives it. */
internal fun ExerciseEntity.loading() =
    Loading(perSide, barGrams, isBarbell = equipment == "barbell")

private fun ExerciseEntity.toExercise() =
    Exercise(id, name, muscle, bodyWeightSharePercent, isCustom)

/** The note as it is saved, if it is at most [length] long. */
internal fun requireNote(typed: String, length: Int): String? {
    val note = cleanNote(typed)
    require((note?.length ?: 0) <= length) { "A note is at most $length characters" }
    return note
}
