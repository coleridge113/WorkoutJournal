package com.luna.workoutjournal.data.db

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import com.luna.workoutjournal.domain.RotationEntry
import kotlinx.coroutines.flow.Flow

@Dao
interface RotationDao {
    @Insert
    suspend fun insert(item: RotationItemEntity)

    @Query("SELECT * FROM rotation_item ORDER BY position")
    suspend fun items(): List<RotationItemEntity>

    /** Reads the marker in the same query, so it always belongs to these items. */
    @Query(
        "SELECT rotation_item.id AS itemId, playlist.name AS playlistName, " +
            "rotation_item.id IS " +
            "(SELECT nextRotationItemId FROM settings WHERE id = '$SETTINGS_ID') AS isNext, " +
            "rotation_item.playlistId, " +
            "(SELECT COUNT(*) FROM playlist_exercise " +
            "WHERE playlistId = rotation_item.playlistId) AS exerciseCount " +
            "FROM rotation_item " +
            "JOIN playlist ON playlist.id = rotation_item.playlistId " +
            "ORDER BY rotation_item.position"
    )
    fun entries(): Flow<List<RotationEntry>>

    @Query("DELETE FROM rotation_item WHERE id = :id")
    suspend fun remove(id: String)

    @Query("DELETE FROM rotation_item")
    suspend fun clear()

    @Query("UPDATE rotation_item SET position = :position WHERE id = :id")
    suspend fun setPosition(id: String, position: Int)

    @Query("DELETE FROM rotation_item WHERE playlistId = :playlistId")
    suspend fun removePlaylist(playlistId: String)
}
