package com.luna.workoutjournal.data.db

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Transaction

@Dao
interface SettingsDao {
    @Query("SELECT * FROM settings WHERE id = '$SETTINGS_ID'")
    suspend fun get(): SettingsEntity?

    /** Changes the marker only, so it can't undo another settings change. */
    @Transaction
    suspend fun moveMarker(itemId: String?) {
        // Nothing may have been saved yet, and an update alone would do nothing.
        addIfMissing(SettingsEntity())
        setMarker(itemId)
    }

    /** Changes the body weight only, so it can't undo another settings change. */
    @Transaction
    suspend fun updateBodyWeight(grams: Long) {
        addIfMissing(SettingsEntity())
        setBodyWeight(grams)
    }

    /** Changes the exercise list's version only. */
    @Transaction
    suspend fun updateExerciseListVersion(version: Int) {
        addIfMissing(SettingsEntity())
        setExerciseListVersion(version)
    }

    /** Part of the updates above. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addIfMissing(settings: SettingsEntity)

    /** Part of [moveMarker]: on its own it does nothing when there is no row. */
    @Query("UPDATE settings SET nextRotationItemId = :itemId WHERE id = '$SETTINGS_ID'")
    suspend fun setMarker(itemId: String?)

    /** Part of [updateBodyWeight]: on its own it does nothing when there is no row. */
    @Query("UPDATE settings SET bodyWeightGrams = :grams WHERE id = '$SETTINGS_ID'")
    suspend fun setBodyWeight(grams: Long)

    /** Part of [updateExerciseListVersion]: on its own it does nothing when there is no row. */
    @Query("UPDATE settings SET exerciseListVersion = :version WHERE id = '$SETTINGS_ID'")
    suspend fun setExerciseListVersion(version: Int)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(settings: SettingsEntity)
}
