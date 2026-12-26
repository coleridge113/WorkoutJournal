package com.luna.workoutjournal.data.db

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query

@Dao
interface SettingsDao {
    @Query("SELECT * FROM settings WHERE id = '$SETTINGS_ID'")
    suspend fun get(): SettingsEntity?

    /** Changes the marker only, so it can't undo another settings change. */
    @Query("UPDATE settings SET nextRotationItemId = :itemId WHERE id = '$SETTINGS_ID'")
    suspend fun moveMarker(itemId: String?)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(settings: SettingsEntity)
}
