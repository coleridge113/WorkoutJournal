package com.luna.workoutjournal.data.db

import androidx.room3.Dao
import androidx.room3.Delete
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface WorkoutDao {
    @Insert
    suspend fun insert(workout: WorkoutEntity)

    @Insert
    suspend fun insert(set: LoggedSetEntity)

    @Insert
    suspend fun insert(exercise: WorkoutExerciseEntity)

    @Query("SELECT * FROM workout_exercise WHERE workoutId = :workoutId ORDER BY position")
    suspend fun exercises(workoutId: String): List<WorkoutExerciseEntity>

    @Update
    suspend fun update(workout: WorkoutEntity)

    @Delete
    suspend fun delete(set: LoggedSetEntity)

    @Query("SELECT * FROM workout WHERE finishedAt IS NULL LIMIT 1")
    suspend fun open(): WorkoutEntity?

    @Query("SELECT * FROM workout WHERE finishedAt IS NULL LIMIT 1")
    fun openFlow(): Flow<WorkoutEntity?>

    /** Volumes of the finished workouts of a playlist, newest first. */
    @Query(
        "SELECT volumeGrams FROM workout " +
            "WHERE playlistId = :playlistId AND finishedAt IS NOT NULL " +
            "ORDER BY startedAt DESC"
    )
    suspend fun finishedVolumes(playlistId: String): List<Long>

    /** The last set logged. Not by time: the phone's clock can move back. */
    @Query("SELECT * FROM logged_set WHERE workoutId = :workoutId ORDER BY sequence DESC LIMIT 1")
    suspend fun lastSet(workoutId: String): LoggedSetEntity?

    /** The sets of an exercise in the finished workout with the latest start that has it. */
    @Query(
        "SELECT * FROM logged_set WHERE exerciseId = :exerciseId AND workoutId = (" +
            "SELECT workout.id FROM workout " +
            "JOIN logged_set ON logged_set.workoutId = workout.id " +
            "WHERE logged_set.exerciseId = :exerciseId AND workout.finishedAt IS NOT NULL " +
            "ORDER BY workout.startedAt DESC LIMIT 1) " +
            "ORDER BY setNumber"
    )
    suspend fun lastTimeSets(exerciseId: String): List<LoggedSetEntity>

    @Query("SELECT * FROM workout WHERE id = :id")
    suspend fun get(id: String): WorkoutEntity?

    @Query("SELECT * FROM logged_set WHERE workoutId = :workoutId ORDER BY sequence")
    suspend fun sets(workoutId: String): List<LoggedSetEntity>

    @Delete
    suspend fun delete(workout: WorkoutEntity)
}
