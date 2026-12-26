package com.luna.workoutjournal.data.db

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query

@Dao
interface RotationDao {
    @Insert
    suspend fun insert(item: RotationItemEntity)

    @Query("SELECT * FROM rotation_item ORDER BY position")
    suspend fun items(): List<RotationItemEntity>
}
