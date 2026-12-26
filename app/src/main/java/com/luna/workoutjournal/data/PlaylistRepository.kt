package com.luna.workoutjournal.data

import androidx.room3.withWriteTransaction
import com.luna.workoutjournal.data.db.AppDatabase
import com.luna.workoutjournal.data.db.PlaylistDetailRow
import com.luna.workoutjournal.data.db.PlaylistEntity
import com.luna.workoutjournal.data.db.PlaylistExerciseEntity
import com.luna.workoutjournal.data.db.RotationItemEntity
import com.luna.workoutjournal.domain.NameCheck
import com.luna.workoutjournal.domain.Plan
import com.luna.workoutjournal.domain.RotationItem
import com.luna.workoutjournal.domain.StarterPlaylists
import com.luna.workoutjournal.domain.checkName
import com.luna.workoutjournal.domain.nextAfterRemovingPlaylist
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class PlaylistSummary(
    val id: String,
    val name: String,
    val exerciseCount: Int,
    val inRotation: Boolean
)

/** One place in the rotation. */
data class RotationEntry(val itemId: String, val playlistName: String, val isNext: Boolean)

data class PlaylistDetail(val id: String, val name: String, val exercises: List<PlaylistEntry>)

/** An exercise as a playlist holds it. A null share is unknown. */
data class PlaylistEntry(
    val exerciseId: String,
    val name: String,
    val sharePercent: Int?,
    val plan: Plan
)

sealed interface CreateResult {
    data class Created(val id: String) : CreateResult

    /** [problem] is never [NameCheck.Ok]. */
    data class Refused(val problem: NameCheck) : CreateResult
}

interface PlaylistRepository {
    /** The playlists not deleted: in rotation order, then the others A to Z. */
    val playlists: Flow<List<PlaylistSummary>>

    val rotation: Flow<List<RotationEntry>>

    /** Null once the playlist is deleted. */
    fun playlist(id: String): Flow<PlaylistDetail?>

    suspend fun create(name: String): CreateResult

    /** [NameCheck.Ok] means it is saved; anything else means nothing changed. */
    suspend fun rename(id: String, name: String): NameCheck

    /** False, changing nothing, if there is a playlist already. */
    suspend fun createStarters(filled: Boolean): Boolean

    suspend fun delete(id: String)

    suspend fun move(playlistId: String, exerciseId: String, up: Boolean)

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

    override val playlists: Flow<List<PlaylistSummary>> get() = dao.summaries()

    override val rotation: Flow<List<RotationEntry>> get() = rotationDao.entries()

    override fun playlist(id: String): Flow<PlaylistDetail?> = dao.detail(id).map { rows ->
        rows.firstOrNull()?.let { first ->
            PlaylistDetail(id, first.playlistName, rows.mapNotNull { it.toEntry() })
        }
    }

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
            if (check is NameCheck.Ok) dao.rename(id, check.name)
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
                    if (filled) fill(id, starter.exerciseIds)
                }
            }
            empty
        }
    }

    override suspend fun delete(id: String) {
        database.withWriteTransaction {
            val playlist = dao.get(id)
            if (playlist == null || playlist.hiddenAt != null) return@withWriteTransaction

            val items = rotationDao.items().map { RotationItem(it.id, it.playlistId) }
            val nextId = settings.get()?.nextRotationItemId
            val movedTo = nextAfterRemovingPlaylist(items, nextId, id)

            dao.hide(id, now().toEpochMilli())
            rotationDao.removePlaylist(id)
            if (movedTo != nextId) settings.moveMarker(movedTo)
        }
    }

    override suspend fun move(playlistId: String, exerciseId: String, up: Boolean) {
        database.withWriteTransaction {
            val entries = dao.exercises(playlistId)
            val from = entries.indexOfFirst { it.exerciseId == exerciseId }
            val moved = entries.getOrNull(from) ?: return@withWriteTransaction
            val other =
                entries.getOrNull(if (up) from - 1 else from + 1) ?: return@withWriteTransaction

            dao.setPosition(moved.id, other.position)
            dao.setPosition(other.id, moved.position)
        }
    }

    override suspend fun savePlan(playlistId: String, exerciseId: String, plan: Plan) {
        dao.savePlan(playlistId, exerciseId, plan.sets, plan.reps, plan.weightGrams)
    }

    override suspend fun removeExercise(playlistId: String, exerciseId: String) {
        dao.removeExercise(playlistId, exerciseId)
    }

    /** A new playlist at the end of the rotation. Only inside a write transaction. */
    private suspend fun add(name: String): String {
        val id = newId()
        dao.insert(PlaylistEntity(id, name))

        val items = rotationDao.items()
        val itemId = newId()
        val position = (items.lastOrNull()?.position ?: -1) + 1
        rotationDao.insert(RotationItemEntity(itemId, id, position))
        if (items.isEmpty()) settings.moveMarker(itemId)
        return id
    }

    private suspend fun fill(playlistId: String, exerciseIds: List<String>) {
        val plan = Plan()
        exerciseIds.forEachIndexed { position, exerciseId ->
            dao.insert(
                PlaylistExerciseEntity(
                    id = newId(),
                    playlistId = playlistId,
                    exerciseId = exerciseId,
                    position = position,
                    plannedSets = plan.sets,
                    plannedReps = plan.reps,
                    plannedWeightGrams = plan.weightGrams
                )
            )
        }
    }
}

private fun newId() = UUID.randomUUID().toString()

private fun PlaylistDetailRow.toEntry(): PlaylistEntry? {
    if (exerciseId == null) return null
    return PlaylistEntry(
        exerciseId = exerciseId,
        name = checkNotNull(exerciseName),
        sharePercent = sharePercent,
        plan = Plan(checkNotNull(plannedSets), plannedReps, plannedWeightGrams)
    )
}
