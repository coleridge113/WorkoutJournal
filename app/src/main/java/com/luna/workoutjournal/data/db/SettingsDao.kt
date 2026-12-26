package com.luna.workoutjournal.data.db

import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Upsert

@Dao
interface SettingsDao {
    @Query("SELECT * FROM settings WHERE id = '$SETTINGS_ID'")
    suspend fun get(): SettingsEntity?

    @Upsert
    suspend fun save(settings: SettingsEntity)
}
