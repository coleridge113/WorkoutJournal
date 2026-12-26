package com.luna.workoutjournal.data.db

import androidx.room3.Dao
import androidx.room3.Delete
import androidx.room3.Insert
import androidx.room3.Query

@Dao
interface PlaylistDao {
    @Insert
    suspend fun insert(playlist: PlaylistEntity)

    @Insert
    suspend fun insert(exercise: PlaylistExerciseEntity)

    @Query("SELECT * FROM playlist WHERE id = :id")
    suspend fun get(id: String): PlaylistEntity?

    @Query("SELECT * FROM playlist_exercise WHERE playlistId = :playlistId ORDER BY position")
    suspend fun exercises(playlistId: String): List<PlaylistExerciseEntity>

    @Delete
    suspend fun delete(playlist: PlaylistEntity)
}
