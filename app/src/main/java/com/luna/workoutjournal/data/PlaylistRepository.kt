package com.luna.workoutjournal.data

import androidx.room3.withWriteTransaction
import com.luna.workoutjournal.data.db.AppDatabase
import com.luna.workoutjournal.data.db.PlaylistDetailRow
import com.luna.workoutjournal.data.db.PlaylistEntity
import com.luna.workoutjournal.data.db.RotationItemEntity
import com.luna.workoutjournal.data.db.SETTINGS_SYNC_ID
import com.luna.workoutjournal.data.db.SyncKind
import com.luna.workoutjournal.data.db.getVisible
import com.luna.workoutjournal.domain.NameCheck
import com.luna.workoutjournal.domain.Plan
import com.luna.workoutjournal.domain.PlaylistSummary
import com.luna.workoutjournal.domain.RotationEntry
import com.luna.workoutjournal.domain.StarterPlaylists
import com.luna.workoutjournal.domain.WeightUnit
import com.luna.workoutjournal.domain.checkName
import com.luna.workoutjournal.domain.nextAfterRemoving
import com.luna.workoutjournal.domain.nextAfterRemovingPlaylist
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class PlaylistDetail(val id: String, val name: String, val exercises: List<PlaylistEntry>)

/** An exercise as a playlist holds it. A null share is unknown. */
data class PlaylistEntry(
    val exerciseId: String,
    val name: String,
    val sharePercent: Int?,
    val plan: Plan,
    /** The exercise's, so the same in every playlist. */
    val note: String? = null,
    /** The exercise's own; null is the app's. */
    val unit: WeightUnit? = null
)

interface PlaylistRepository {
    /** The playlists not deleted: in rotation order, then the others A to Z. */
    val playlists: Flow<List<PlaylistSummary>>

    val rotation: Flow<List<RotationEntry>>

    /**
     * Adds a place at the end of the rotation, next if it was empty. Does nothing
     * if the playlist is deleted.
     */
    suspend fun addToRotation(playlistId: String)

    /** If it was next, the one after it is. Does nothing if it is already gone. */
    suspend fun removeFromRotation(itemId: String)

    /** As [reorder], for the places of the rotation. What is next stays. */
    suspend fun reorderRotation(itemIds: List<String>)

    /** Does nothing if the place is gone. */
    suspend fun makeNext(itemId: String)

    /** Null once the playlist is deleted. */
    fun playlist(id: String): Flow<PlaylistDetail?>

    suspend fun create(name: String): CreateResult

    /** [NameCheck.Ok] means it is saved; anything else means nothing changed. */
    suspend fun rename(id: String, name: String): NameCheck

    /** False, changing nothing, if there is a playlist already. */
    suspend fun createStarters(filled: Boolean): Boolean

    /**
     * False, changing nothing, while its unfinished workout has sets. One
     * without sets is dropped with it.
     */
    suspend fun delete(id: String): Boolean

    /**
     * Saves the answered [shares] and adds [exerciseIds] to the end of the
     * playlist in that order, skipping any already there and any deleted. False,
     * changing nothing, if a share would still be unknown.
     */
    suspend fun addExercises(
        playlistId: String,
        exerciseIds: List<String>,
        shares: Map<String, Int>
    ): Boolean

    /**
     * Saves the exercises in the order of [exerciseIds]. Ids not in the playlist are
     * ignored, and exercises not listed keep their order after the listed ones.
     */
    suspend fun reorder(playlistId: String, exerciseIds: List<String>)

    suspend fun savePlan(playlistId: String, exerciseId: String, plan: Plan)

    suspend fun removeExercise(playlistId: String, exerciseId: String)
}

class RoomPlaylistRepository(
    private val database: AppDatabase,
    private val seeder: ExerciseSeeder,
    private val now: () -> Instant
) : PlaylistRepository {
    private val dao = database.playlistDao()
    private val rotationDao = database.rotationDao()
    private val settings = database.settingsDao()
    private val workouts = database.workoutDao()
    private val sync = database.syncDao()

    /**
     * Room moves a write to another thread before it queues, so two orders saved
     * close together could land reversed. This is taken first, and is fair.
     */
    private val ordering = Mutex()

    override val playlists: Flow<List<PlaylistSummary>> get() = dao.summaries()

    override val rotation: Flow<List<RotationEntry>> get() = rotationDao.entries()

    override fun playlist(id: String): Flow<PlaylistDetail?> = dao.detail(id).map { rows ->
        rows.firstOrNull()?.let { first ->
            PlaylistDetail(id, first.playlistName, rows.mapNotNull { it.toEntry() })
        }
    }

    /** As [ordering], for every edit of the rotation, so they land in the order made. */
    private val rotating = Mutex()

    override suspend fun addToRotation(playlistId: String) = editRotation {
        if (dao.getVisible(playlistId) != null) append(playlistId)
    }

    override suspend fun removeFromRotation(itemId: String) = editRotation {
        database.moveNext({ items, next -> nextAfterRemoving(items, next, itemId) }) {
            rotationDao.remove(itemId)
        }
    }

    override suspend fun reorderRotation(itemIds: List<String>) = editRotation {
        rotationDao.items().saveOrder(
            itemIds,
            id = { it.id },
            position = { it.position }
        ) { item, position -> rotationDao.setPosition(item.id, position) }
    }

    override suspend fun makeNext(itemId: String) = editRotation {
        if (rotationDao.items().any { it.id == itemId }) settings.moveMarker(itemId)
    }

    private suspend fun editRotation(edit: suspend () -> Unit) {
        rotating.withLock { database.withWriteTransaction { markingRotation { edit() } } }
    }

    /**
     * Marks the settings if [edit] changed the rotation or what is next. Only inside
     * a write transaction.
     */
    private suspend fun <T> markingRotation(edit: suspend () -> T): T = sync.markingChange(
        SyncKind.SETTINGS,
        SETTINGS_SYNC_ID,
        now,
        read = { rotationDao.items() to settings.get()?.nextRotationItemId },
        edit = edit
    )

    /**
     * Marks the playlist if [edit] changed the exercises it holds. Only inside a
     * write transaction.
     */
    private suspend fun <T> markingExercises(playlistId: String, edit: suspend () -> T): T =
        sync.markingChange(
            SyncKind.PLAYLIST,
            playlistId,
            now,
            read = { dao.exercises(playlistId) },
            edit = edit
        )

    override suspend fun create(name: String): CreateResult = database.withWriteTransaction {
        when (val check = checkName(name, dao.visible().map { it.name })) {
            is NameCheck.Ok -> CreateResult.Created(add(check.name))
            else -> CreateResult.Refused(check)
        }
    }

    override suspend fun rename(id: String, name: String): NameCheck =
        database.withWriteTransaction {
            val others = dao.visible().filter { it.id != id }.map { it.name }
            val check = checkName(name, others)
            if (check is NameCheck.Ok) {
                sync.markingChange(SyncKind.PLAYLIST, id, now, read = { dao.get(id) }) {
                    dao.rename(id, check.name)
                }
            }
            check
        }

    override suspend fun createStarters(filled: Boolean): Boolean {
        // The playlists can only hold exercises that are already saved.
        if (filled) seeder.seed()
        return database.withWriteTransaction {
            val empty = dao.visible().isEmpty()
            if (empty) {
                StarterPlaylists.playlists.forEach { starter ->
                    val id = add(starter.name)
                    if (filled) dao.addExercises(id, starter.exerciseIds, 0)
                }
            }
            empty
        }
    }

    override suspend fun delete(id: String): Boolean = database.withWriteTransaction {
        val playlist = dao.getVisible(id)
        val open = workouts.open()?.takeIf { it.playlistId == id }
        if (playlist == null) {
            true
        } else if (open != null && workouts.hasSets(open.id)) {
            false
        } else {
            open?.let { workouts.delete(it) }

            dao.hide(id, now().toEpochMilli())
            sync.markNow(SyncKind.PLAYLIST, id, now)
            markingRotation {
                database.moveNext({ items, next -> nextAfterRemovingPlaylist(items, next, id) }) {
                    rotationDao.removePlaylist(id)
                }
            }
            true
        }
    }

    override suspend fun addExercises(
        playlistId: String,
        exerciseIds: List<String>,
        shares: Map<String, Int>
    ): Boolean = database.withWriteTransaction {
        markingExercises(playlistId) {
            val entries = dao.exercises(playlistId).map { ListEntry(it.exerciseId, it.position) }
            database.exerciseDao().appendNew(
                entries,
                exerciseIds,
                shares,
                { sync.markNow(SyncKind.EXERCISE, it, now) }
            ) { added, start ->
                dao.addExercises(playlistId, added, start)
            }
        }
    }

    override suspend fun reorder(playlistId: String, exerciseIds: List<String>) {
        ordering.withLock {
            database.withWriteTransaction {
                markingExercises(playlistId) {
                    dao.exercises(playlistId).saveOrder(
                        exerciseIds,
                        id = { it.exerciseId },
                        position = { it.position }
                    ) { entry, position -> dao.setPosition(entry.id, position) }
                }
            }
        }
    }

    override suspend fun savePlan(playlistId: String, exerciseId: String, plan: Plan) {
        database.withWriteTransaction {
            markingExercises(playlistId) {
                dao.savePlan(
                    playlistId,
                    exerciseId,
                    plan.sets,
                    plan.reps,
                    plan.weightGrams,
                    plan.restSeconds
                )
            }
        }
    }

    override suspend fun removeExercise(playlistId: String, exerciseId: String) {
        database.withWriteTransaction {
            markingExercises(playlistId) { dao.removeExercise(playlistId, exerciseId) }
        }
    }

    /** A new playlist at the end of the rotation. Only inside a write transaction. */
    private suspend fun add(name: String): String {
        val id = newId()
        dao.insert(PlaylistEntity(id, name))
        sync.markNow(SyncKind.PLAYLIST, id, now)
        markingRotation { append(id) }
        return id
    }

    /** A new place at the end, next if it is the only one. Only in a write transaction. */
    private suspend fun append(playlistId: String) {
        val items = rotationDao.items()
        val itemId = newId()
        val position = (items.lastOrNull()?.position ?: -1) + 1
        rotationDao.insert(RotationItemEntity(itemId, playlistId, position))
        if (items.isEmpty()) settings.moveMarker(itemId)
    }
}

private fun PlaylistDetailRow.toEntry(): PlaylistEntry? {
    if (exerciseId == null) return null
    return PlaylistEntry(
        exerciseId = exerciseId,
        name = checkNotNull(exerciseName),
        sharePercent = sharePercent,
        plan = Plan(checkNotNull(plannedSets), plannedReps, plannedWeightGrams, restSeconds),
        note = note,
        unit = weightUnit
    )
}
