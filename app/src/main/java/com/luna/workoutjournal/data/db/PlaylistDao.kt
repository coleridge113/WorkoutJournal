package com.luna.workoutjournal.data.db

import androidx.room3.Dao
import androidx.room3.Delete
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Update
import com.luna.workoutjournal.domain.PlaylistSummary
import com.luna.workoutjournal.domain.WeightUnit
import kotlinx.coroutines.flow.Flow

@Dao
interface PlaylistDao {
    @Insert
    suspend fun insert(playlist: PlaylistEntity)

    @Insert
    suspend fun insert(exercise: PlaylistExerciseEntity)

    /** The whole row. It is updated in place: replacing it would break what refers to it. */
    @Update
    suspend fun update(playlist: PlaylistEntity)

    @Query("DELETE FROM playlist_exercise WHERE playlistId = :playlistId")
    suspend fun removeExercises(playlistId: String)

    @Query("SELECT * FROM playlist WHERE id = :id")
    suspend fun get(id: String): PlaylistEntity?

    @Query("SELECT * FROM playlist_exercise WHERE playlistId = :playlistId ORDER BY position")
    suspend fun exercises(playlistId: String): List<PlaylistExerciseEntity>

    /** Every playlist's, each in its own order. */
    @Query("SELECT * FROM playlist_exercise ORDER BY position")
    suspend fun allExercises(): List<PlaylistExerciseEntity>

    /** Deleted ones too. */
    @Query("SELECT * FROM playlist")
    suspend fun all(): List<PlaylistEntity>

    @Query("SELECT * FROM playlist WHERE hiddenAt IS NULL")
    suspend fun visible(): List<PlaylistEntity>

    /** The exercises in any playlist not deleted. */
    @Query(
        "SELECT DISTINCT entry.exerciseId FROM playlist_exercise AS entry " +
            "JOIN playlist ON playlist.id = entry.playlistId " +
            "WHERE playlist.hiddenAt IS NULL"
    )
    fun usedExerciseIds(): Flow<List<String>>

    /** The playlists not deleted that hold the exercise, A to Z. */
    @Query(
        "SELECT * FROM playlist WHERE hiddenAt IS NULL AND id IN " +
            "(SELECT playlistId FROM playlist_exercise WHERE exerciseId = :exerciseId) " +
            "ORDER BY name COLLATE NOCASE"
    )
    suspend fun holding(exerciseId: String): List<PlaylistEntity>

    /** The playlists not deleted: by first place in the rotation, then the others A to Z. */
    @Query(
        "SELECT playlist.id, playlist.name, " +
            "(SELECT COUNT(*) FROM playlist_exercise WHERE playlistId = playlist.id) " +
            "AS exerciseCount, " +
            "firstPlace IS NOT NULL AS inRotation " +
            "FROM playlist LEFT JOIN " +
            "(SELECT playlistId, MIN(position) AS firstPlace FROM rotation_item " +
            "GROUP BY playlistId) AS place ON place.playlistId = playlist.id " +
            "WHERE playlist.hiddenAt IS NULL " +
            "ORDER BY firstPlace IS NULL, firstPlace, playlist.name COLLATE NOCASE"
    )
    fun summaries(): Flow<List<PlaylistSummary>>

    /** One row per exercise, or one with no exercise. No rows once deleted. */
    @Query(
        "SELECT playlist.name AS playlistName, exercise.id AS exerciseId, " +
            "exercise.name AS exerciseName, " +
            "exercise.bodyWeightSharePercent AS sharePercent, " +
            "entry.plannedSets, entry.plannedReps, entry.plannedWeightGrams, " +
            "entry.restSeconds, exercise.note, exercise.weightUnit " +
            "FROM playlist " +
            "LEFT JOIN playlist_exercise AS entry ON entry.playlistId = playlist.id " +
            "LEFT JOIN exercise ON exercise.id = entry.exerciseId " +
            "WHERE playlist.id = :id AND playlist.hiddenAt IS NULL " +
            "ORDER BY entry.position"
    )
    fun detail(id: String): Flow<List<PlaylistDetailRow>>

    @Query("UPDATE playlist SET name = :name WHERE id = :id")
    suspend fun rename(id: String, name: String)

    @Query("UPDATE playlist SET hiddenAt = :hiddenAt WHERE id = :id")
    suspend fun hide(id: String, hiddenAt: Long)

    @Query("UPDATE playlist_exercise SET position = :position WHERE id = :id")
    suspend fun setPosition(id: String, position: Int)

    /** Changes the plan columns only. */
    @Query(
        "UPDATE playlist_exercise SET plannedSets = :sets, plannedReps = :reps, " +
            "plannedWeightGrams = :weightGrams, restSeconds = :restSeconds " +
            "WHERE playlistId = :playlistId AND exerciseId = :exerciseId"
    )
    suspend fun savePlan(
        playlistId: String,
        exerciseId: String,
        sets: Int,
        reps: Int?,
        weightGrams: Long?,
        restSeconds: Int?
    )

    @Query(
        "DELETE FROM playlist_exercise " +
            "WHERE playlistId = :playlistId AND exerciseId = :exerciseId"
    )
    suspend fun removeExercise(playlistId: String, exerciseId: String)

    /** Takes the deleted exercises out of the playlist, and says how many it held. */
    @Query(
        "DELETE FROM playlist_exercise WHERE playlistId = :playlistId AND exerciseId IN " +
            "(SELECT id FROM exercise WHERE hiddenAt IS NOT NULL)"
    )
    suspend fun removeDeletedExercises(playlistId: String): Int

    @Delete
    suspend fun delete(playlist: PlaylistEntity)
}

/**
 * Takes the deleted exercises out of each of [playlists]. [changed] hears of each
 * that held one. Only inside a write transaction.
 */
suspend fun PlaylistDao.takeOutDeleted(
    playlists: List<PlaylistEntity>,
    changed: suspend (playlistId: String) -> Unit
) = playlists.forEach { if (removeDeletedExercises(it.id) > 0) changed(it.id) }

/** Null if there is no such playlist, or it is deleted. */
suspend fun PlaylistDao.getVisible(id: String): PlaylistEntity? =
    get(id)?.takeIf { it.hiddenAt == null }

/** The exercise columns are null together, for a playlist with none. */
data class PlaylistDetailRow(
    val playlistName: String,
    val exerciseId: String?,
    val exerciseName: String?,
    val sharePercent: Int?,
    val plannedSets: Int?,
    val plannedReps: Int?,
    val plannedWeightGrams: Long?,
    val restSeconds: Int?,
    val note: String? = null,
    val weightUnit: WeightUnit? = null
)
