package com.luna.workoutjournal.data.db

import androidx.room3.Dao
import androidx.room3.Delete
import androidx.room3.Insert
import androidx.room3.Query

@Dao
interface WorkoutDao {
    @Insert
    suspend fun insert(workout: WorkoutEntity)

    @Insert
    suspend fun insert(set: LoggedSetEntity)

    @Query("SELECT * FROM workout WHERE id = :id")
    suspend fun get(id: String): WorkoutEntity?

    @Query("SELECT * FROM logged_set WHERE workoutId = :workoutId ORDER BY loggedAt")
    suspend fun sets(workoutId: String): List<LoggedSetEntity>

    @Delete
    suspend fun delete(workout: WorkoutEntity)
}
