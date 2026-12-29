package com.luna.workoutjournal.data.db

import androidx.room3.Dao
import androidx.room3.Delete
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Update
import com.luna.workoutjournal.domain.WeightUnit
import kotlinx.coroutines.flow.Flow

@Dao
interface ExerciseDao {
    @Insert
    suspend fun insert(exercise: ExerciseEntity)

    /** Leaves any exercise that is already there as it is. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMissing(exercises: List<ExerciseEntity>)

    @Update
    suspend fun update(exercise: ExerciseEntity)

    @Query("SELECT COUNT(*) FROM exercise")
    suspend fun count(): Int

    @Query("SELECT * FROM exercise WHERE id = :id")
    suspend fun get(id: String): ExerciseEntity?

    /** Hidden ones too. */
    @Query("SELECT * FROM exercise")
    suspend fun all(): List<ExerciseEntity>

    @Query("SELECT * FROM exercise WHERE hiddenAt IS NULL")
    fun visible(): Flow<List<ExerciseEntity>>

    /** The muscles of the exercises that aren't hidden, once each. */
    @Query("SELECT DISTINCT muscle FROM exercise WHERE hiddenAt IS NULL")
    fun muscles(): Flow<List<String>>

    @Query("SELECT name FROM exercise WHERE hiddenAt IS NULL")
    suspend fun visibleNames(): List<String>

    /** The names [visibleNames] gives, without that of the exercise [id]. */
    @Query("SELECT name FROM exercise WHERE hiddenAt IS NULL AND id != :id")
    suspend fun visibleNamesBut(id: String): List<String>

    /** Changes the name, muscle and share of one of your own that isn't deleted. */
    @Query(
        "UPDATE exercise SET name = :name, muscle = :muscle, " +
            "bodyWeightSharePercent = :percent " +
            "WHERE id = :id AND isCustom = 1 AND hiddenAt IS NULL"
    )
    suspend fun edit(id: String, name: String, muscle: String, percent: Int)

    /** Deletes one of your own, keeping the row. A deleted one keeps its time. */
    @Query(
        "UPDATE exercise SET hiddenAt = :hiddenAt " +
            "WHERE id = :id AND isCustom = 1 AND hiddenAt IS NULL"
    )
    suspend fun hide(id: String, hiddenAt: Long)

    /** Changes the share only. */
    @Query("UPDATE exercise SET bodyWeightSharePercent = :percent WHERE id = :id")
    suspend fun setShare(id: String, percent: Int)

    /** Changes the note only. */
    @Query("UPDATE exercise SET note = :note WHERE id = :id")
    suspend fun setNote(id: String, note: String?)

    /** Changes the unit only. */
    @Query("UPDATE exercise SET weightUnit = :unit WHERE id = :id")
    suspend fun setUnit(id: String, unit: WeightUnit?)

    /** Changes how it is loaded only. */
    @Query("UPDATE exercise SET perSide = :perSide, barGrams = :barGrams WHERE id = :id")
    suspend fun setLoading(id: String, perSide: Boolean, barGrams: Long?)

    /** Changes a built-in exercise's share, but only while it is still [from]. */
    @Query(
        "UPDATE exercise SET bodyWeightSharePercent = :to " +
            "WHERE id = :id AND bodyWeightSharePercent IS :from AND isCustom = 0"
    )
    suspend fun correctShare(id: String, from: Int?, to: Int?)

    @Delete
    suspend fun delete(exercise: ExerciseEntity)
}
