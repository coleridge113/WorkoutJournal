package com.luna.workoutjournal.data.db

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Transaction
import com.luna.workoutjournal.domain.WeightUnit
import kotlinx.coroutines.flow.Flow

@Dao
interface SettingsDao {
    @Query("SELECT * FROM settings WHERE id = '$SETTINGS_ID'")
    suspend fun get(): SettingsEntity?

    /** Null until a setting is saved. */
    @Query("SELECT * FROM settings WHERE id = '$SETTINGS_ID'")
    fun row(): Flow<SettingsEntity?>

    /** Null until a setting is saved. */
    @Query("SELECT defaultRestSeconds FROM settings WHERE id = '$SETTINGS_ID'")
    fun defaultRest(): Flow<Int?>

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

    /** Changes the default rest only. */
    @Transaction
    suspend fun updateDefaultRest(seconds: Int) {
        addIfMissing(SettingsEntity())
        setDefaultRest(seconds)
    }

    /** Changes the weight unit only. */
    @Transaction
    suspend fun updateUnit(unit: WeightUnit) {
        addIfMissing(SettingsEntity())
        setUnit(unit)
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

    /** Part of [updateDefaultRest]: on its own it does nothing when there is no row. */
    @Query("UPDATE settings SET defaultRestSeconds = :seconds WHERE id = '$SETTINGS_ID'")
    suspend fun setDefaultRest(seconds: Int)

    /** Part of [updateUnit]: on its own it does nothing when there is no row. */
    @Query("UPDATE settings SET unit = :unit WHERE id = '$SETTINGS_ID'")
    suspend fun setUnit(unit: WeightUnit)

    /** Part of [updateExerciseListVersion]: on its own it does nothing when there is no row. */
    @Query("UPDATE settings SET exerciseListVersion = :version WHERE id = '$SETTINGS_ID'")
    suspend fun setExerciseListVersion(version: Int)

    /** The whole row, for the merge and tests: the screens change one column at a time. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(settings: SettingsEntity)
}
