package com.luna.workoutjournal.data.db

import androidx.room3.Dao
import androidx.room3.Delete
import androidx.room3.Embedded
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Update
import com.luna.workoutjournal.domain.DayWorkout
import com.luna.workoutjournal.domain.HeatLevel
import com.luna.workoutjournal.domain.LiftSet
import com.luna.workoutjournal.domain.MuscleDay
import com.luna.workoutjournal.domain.OpenWorkout
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

data class PlaylistWorkoutRow(val playlistId: String, @Embedded val workout: DayWorkout)

/** One working set of a finished workout, for the page of one exercise. */
data class LiftSetRow(
    val workoutId: String,
    val date: LocalDate,
    val playlistName: String,
    val exerciseName: String,
    val weightGrams: Long,
    val reps: Int,
    val bodyWeightGrams: Long,
    val sharePercent: Int
)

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

    /** None once the workout is finished. */
    @Query(
        "SELECT workout_exercise.exerciseId FROM workout_exercise " +
            "JOIN workout ON workout.id = workout_exercise.workoutId " +
            "WHERE workout.id = :workoutId AND workout.finishedAt IS NULL"
    )
    fun openExerciseIds(workoutId: String): Flow<List<String>>

    @Update
    suspend fun update(exercise: WorkoutExerciseEntity)

    @Query("DELETE FROM workout_exercise WHERE workoutId = :workoutId")
    suspend fun removeExercises(workoutId: String)

    @Query("DELETE FROM logged_set WHERE workoutId = :workoutId")
    suspend fun removeSets(workoutId: String)

    @Delete
    suspend fun delete(exercise: WorkoutExerciseEntity)

    /** Frees the position after [position]. */
    @Query(
        "UPDATE workout_exercise SET position = position + 1 " +
            "WHERE workoutId = :workoutId AND position > :position"
    )
    suspend fun makeRoomAfter(workoutId: String, position: Int)

    /** The number of sets changed: none if it is gone or its workout is finished. */
    @Query(
        "UPDATE logged_set SET weightGrams = :weightGrams, reps = :reps " +
            "WHERE id = :setId AND " +
            "workoutId IN (SELECT id FROM workout WHERE finishedAt IS NULL)"
    )
    suspend fun correctOpenSet(setId: String, weightGrams: Long, reps: Int): Int

    /** As [correctOpenSet], for a finished workout, and its kind too. */
    @Query(
        "UPDATE logged_set SET weightGrams = :weightGrams, reps = :reps, " +
            "isWarmUp = :isWarmUp " +
            "WHERE id = :setId AND " +
            "workoutId IN (SELECT id FROM workout WHERE finishedAt IS NOT NULL)"
    )
    suspend fun correctFinishedSet(setId: String, weightGrams: Long, reps: Int, isWarmUp: Boolean)

    @Query("SELECT * FROM logged_set WHERE id = :id")
    suspend fun set(id: String): LoggedSetEntity?

    /** Changes the number only. */
    @Query("UPDATE logged_set SET setNumber = :setNumber WHERE id = :id")
    suspend fun renumber(id: String, setNumber: Int)

    /** Changes a finished workout's results only. */
    @Query(
        "UPDATE workout SET volumeGrams = :volumeGrams, usualGrams = :usualGrams, " +
            "level = :level WHERE id = :id AND finishedAt IS NOT NULL"
    )
    suspend fun updateResults(id: String, volumeGrams: Long, usualGrams: Long?, level: HeatLevel)

    /** Changes a finished workout's note only. */
    @Query("UPDATE workout SET note = :note WHERE id = :id AND finishedAt IS NOT NULL")
    suspend fun setNote(id: String, note: String?)

    /**
     * Volumes of the finished workouts of a playlist that come before the one
     * with this start and id, newest first.
     */
    @Query(
        "SELECT volumeGrams FROM workout " +
            "WHERE playlistId = :playlistId AND finishedAt IS NOT NULL " +
            "AND (startedAt < :startedAt OR (startedAt = :startedAt AND id < :id)) " +
            "ORDER BY startedAt DESC, id DESC"
    )
    suspend fun volumesBefore(playlistId: String, startedAt: Long, id: String): List<Long>

    /** The latest start of the finished workouts on [date]; null with none. */
    @Query("SELECT MAX(startedAt) FROM workout WHERE date = :date AND finishedAt IS NOT NULL")
    suspend fun latestStartOn(date: LocalDate): Long?

    /** Whether a finished workout comes after this start and id, as in [volumesBefore]. */
    @Query(
        "SELECT EXISTS (SELECT 1 FROM workout WHERE finishedAt IS NOT NULL " +
            "AND (startedAt > :startedAt OR (startedAt = :startedAt AND id > :id)))"
    )
    suspend fun anyFinishedAfter(startedAt: Long, id: String): Boolean

    /** Warm-ups too. Finished workouts keep the body weight they were lifted at. */
    @Query(
        "UPDATE logged_set SET bodyWeightGrams = :grams " +
            "WHERE workoutId IN (SELECT id FROM workout WHERE finishedAt IS NULL)"
    )
    suspend fun setOpenBodyWeight(grams: Long)

    @Update
    suspend fun update(workout: WorkoutEntity)

    @Delete
    suspend fun delete(set: LoggedSetEntity)

    @Query("SELECT * FROM workout WHERE finishedAt IS NULL LIMIT 1")
    suspend fun open(): WorkoutEntity?

    @Query("SELECT * FROM workout WHERE finishedAt IS NOT NULL")
    suspend fun finished(): List<WorkoutEntity>

    /** The lists of every finished workout, each in its own order. */
    @Query(
        "SELECT workout_exercise.* FROM workout_exercise " +
            "JOIN workout ON workout.id = workout_exercise.workoutId " +
            "WHERE workout.finishedAt IS NOT NULL ORDER BY workout_exercise.position"
    )
    suspend fun finishedExercises(): List<WorkoutExerciseEntity>

    /**
     * The sets of every finished workout, warm-ups too, for the cloud copy. Each
     * workout's are in the order logged.
     */
    @Query(
        "SELECT logged_set.* FROM logged_set " +
            "JOIN workout ON workout.id = logged_set.workoutId " +
            "WHERE workout.finishedAt IS NOT NULL ORDER BY logged_set.sequence"
    )
    suspend fun finishedSets(): List<LoggedSetEntity>

    /**
     * The last activity is the last set's time, by the order logged, or the start.
     * It and the count take warm-ups too.
     */
    @Query(
        "SELECT workout.id, playlist.name AS playlistName, workout.date, " +
            "COALESCE((SELECT loggedAt FROM logged_set WHERE workoutId = workout.id " +
            "ORDER BY sequence DESC LIMIT 1), workout.startedAt) AS lastActivity, " +
            "(SELECT COUNT(*) FROM logged_set WHERE workoutId = workout.id) AS setCount " +
            "FROM workout JOIN playlist ON playlist.id = workout.playlistId " +
            "WHERE workout.finishedAt IS NULL LIMIT 1"
    )
    fun openSummary(): Flow<OpenWorkout?>

    /** The earliest date of a finished workout. */
    @Query("SELECT MIN(date) FROM workout WHERE finishedAt IS NOT NULL")
    fun firstDate(): Flow<LocalDate?>

    /** Volumes of the finished workouts of a playlist, newest first. */
    @Query(
        "SELECT volumeGrams FROM workout " +
            "WHERE playlistId = :playlistId AND finishedAt IS NOT NULL " +
            "ORDER BY startedAt DESC, id DESC"
    )
    suspend fun finishedVolumes(playlistId: String): List<Long>

    /** The other finished workouts of a playlist, the latest start first. */
    @Query(
        "SELECT * FROM workout " +
            "WHERE playlistId = :playlistId AND id != :id AND finishedAt IS NOT NULL " +
            "ORDER BY startedAt DESC, id DESC"
    )
    suspend fun otherFinished(playlistId: String, id: String): List<WorkoutEntity>

    /** The finished workouts that started on [first] to [last]. */
    @Query(
        "SELECT workout.id, workout.date, playlist.name AS playlistName, " +
            "workout.volumeGrams, workout.level, workout.usualGrams, " +
            "workout.note IS NOT NULL AS hasNote " +
            "FROM workout JOIN playlist ON playlist.id = workout.playlistId " +
            "WHERE workout.finishedAt IS NOT NULL AND workout.date BETWEEN :first AND :last " +
            "ORDER BY workout.startedAt, workout.id"
    )
    fun finishedBetween(first: LocalDate, last: LocalDate): Flow<List<DayWorkout>>

    /** Every finished workout, the latest start first. */
    @Query(
        "SELECT workout.playlistId, workout.id, workout.date, playlist.name AS playlistName, " +
            "workout.volumeGrams, workout.level, workout.usualGrams, " +
            "workout.note IS NOT NULL AS hasNote " +
            "FROM workout JOIN playlist ON playlist.id = workout.playlistId " +
            "WHERE workout.finishedAt IS NOT NULL " +
            "ORDER BY workout.startedAt DESC, workout.id DESC"
    )
    fun finishedNewestFirst(): Flow<List<PlaylistWorkoutRow>>

    /**
     * The working sets of each exercise's last five finished workouts that have
     * one, in no set order.
     */
    @Query(
        "SELECT exerciseId, exerciseName, workoutId, startedAt, weightGrams, reps, " +
            "sharePercent FROM (" +
            "SELECT logged_set.exerciseId, exercise.name AS exerciseName, " +
            "logged_set.workoutId, workout.startedAt, logged_set.weightGrams, " +
            "logged_set.reps, logged_set.sharePercent, " +
            "DENSE_RANK() OVER (PARTITION BY logged_set.exerciseId " +
            "ORDER BY workout.startedAt DESC, workout.id DESC) AS recency " +
            "FROM logged_set " +
            "JOIN workout ON workout.id = logged_set.workoutId " +
            "JOIN exercise ON exercise.id = logged_set.exerciseId " +
            "WHERE workout.finishedAt IS NOT NULL AND logged_set.isWarmUp = 0) " +
            "WHERE recency <= 5"
    )
    fun recentLiftSets(): Flow<List<LiftSet>>

    /**
     * The working sets of one exercise in every finished workout, the oldest
     * workout first and each one's sets by number.
     */
    @Query(
        "SELECT logged_set.workoutId, workout.date, playlist.name AS playlistName, " +
            "exercise.name AS exerciseName, logged_set.weightGrams, logged_set.reps, " +
            "logged_set.bodyWeightGrams, logged_set.sharePercent " +
            "FROM logged_set " +
            "JOIN workout ON workout.id = logged_set.workoutId " +
            "JOIN playlist ON playlist.id = workout.playlistId " +
            "JOIN exercise ON exercise.id = logged_set.exerciseId " +
            "WHERE logged_set.exerciseId = :exerciseId AND logged_set.isWarmUp = 0 " +
            "AND workout.finishedAt IS NOT NULL " +
            "ORDER BY workout.date, workout.startedAt, workout.id, logged_set.setNumber"
    )
    fun liftSets(exerciseId: String): Flow<List<LiftSetRow>>

    /**
     * The working sets of finished workouts dated [first] or later, counted by
     * the exercise's muscle and the workout's day.
     */
    @Query(
        "SELECT exercise.muscle, workout.date, COUNT(*) AS sets " +
            "FROM logged_set " +
            "JOIN workout ON workout.id = logged_set.workoutId " +
            "JOIN exercise ON exercise.id = logged_set.exerciseId " +
            "WHERE logged_set.isWarmUp = 0 AND workout.finishedAt IS NOT NULL " +
            "AND workout.date >= :first " +
            "GROUP BY exercise.muscle, workout.date " +
            "ORDER BY exercise.muscle, workout.date"
    )
    fun muscleDays(first: LocalDate): Flow<List<MuscleDay>>

    /** The finished workouts of one playlist, the latest start first. */
    @Query(
        "SELECT workout.id, workout.date, playlist.name AS playlistName, " +
            "workout.volumeGrams, workout.level, workout.usualGrams, " +
            "workout.note IS NOT NULL AS hasNote " +
            "FROM workout JOIN playlist ON playlist.id = workout.playlistId " +
            "WHERE workout.playlistId = :playlistId AND workout.finishedAt IS NOT NULL " +
            "ORDER BY workout.startedAt DESC, workout.id DESC"
    )
    fun finishedOf(playlistId: String): Flow<List<DayWorkout>>

    /** The last set logged, of either kind. Not by time: the phone's clock can move back. */
    @Query("SELECT * FROM logged_set WHERE workoutId = :workoutId ORDER BY sequence DESC LIMIT 1")
    suspend fun lastSet(workoutId: String): LoggedSetEntity?

    /**
     * The working sets of an exercise in the finished workout with the latest start
     * that has one.
     */
    @Query(
        "SELECT * FROM logged_set WHERE exerciseId = :exerciseId AND isWarmUp = 0 " +
            "AND workoutId = (" +
            "SELECT workout.id FROM workout " +
            "JOIN logged_set ON logged_set.workoutId = workout.id " +
            "WHERE logged_set.exerciseId = :exerciseId AND logged_set.isWarmUp = 0 " +
            "AND workout.finishedAt IS NOT NULL " +
            "ORDER BY workout.startedAt DESC, workout.id DESC LIMIT 1) " +
            "ORDER BY setNumber"
    )
    suspend fun lastTimeSets(exerciseId: String): List<LoggedSetEntity>

    /**
     * An exercise's row in the finished workout with the latest start that lists
     * it, as in [lastTimeSets]. A row with no planned sets was swapped out.
     */
    @Query(
        "SELECT workout_exercise.* FROM workout_exercise " +
            "JOIN workout ON workout.id = workout_exercise.workoutId " +
            "WHERE workout_exercise.exerciseId = :exerciseId " +
            "AND workout_exercise.plannedSets > 0 AND workout.finishedAt IS NOT NULL " +
            "ORDER BY workout.startedAt DESC, workout.id DESC LIMIT 1"
    )
    suspend fun lastListed(exerciseId: String): WorkoutExerciseEntity?

    /** The finished workout of a playlist with the latest start, on a date before [before]. */
    @Query(
        "SELECT * FROM workout WHERE playlistId = :playlistId AND finishedAt IS NOT NULL " +
            "AND date < :before ORDER BY startedAt DESC, id DESC LIMIT 1"
    )
    suspend fun lastOfBefore(playlistId: String, before: LocalDate): WorkoutEntity?

    /** As [lastTimeSets], from the workouts on a date before [before]. */
    @Query(
        "SELECT * FROM logged_set WHERE exerciseId = :exerciseId AND isWarmUp = 0 " +
            "AND workoutId = (" +
            "SELECT workout.id FROM workout " +
            "JOIN logged_set ON logged_set.workoutId = workout.id " +
            "WHERE logged_set.exerciseId = :exerciseId AND logged_set.isWarmUp = 0 " +
            "AND workout.finishedAt IS NOT NULL AND workout.date < :before " +
            "ORDER BY workout.startedAt DESC, workout.id DESC LIMIT 1) " +
            "ORDER BY setNumber"
    )
    suspend fun lastTimeSetsBefore(exerciseId: String, before: LocalDate): List<LoggedSetEntity>

    /** Both kinds, in the order logged, as in the other [sets]. */
    @Query(
        "SELECT * FROM logged_set WHERE workoutId = :workoutId AND exerciseId = :exerciseId " +
            "ORDER BY sequence"
    )
    suspend fun sets(workoutId: String, exerciseId: String): List<LoggedSetEntity>

    /** Of either kind. */
    @Query("SELECT EXISTS (SELECT 1 FROM logged_set WHERE workoutId = :workoutId)")
    suspend fun hasSets(workoutId: String): Boolean

    @Query("SELECT * FROM workout WHERE id = :id")
    suspend fun get(id: String): WorkoutEntity?

    @Query("SELECT * FROM logged_set WHERE workoutId = :workoutId ORDER BY sequence")
    suspend fun sets(workoutId: String): List<LoggedSetEntity>

    @Delete
    suspend fun delete(workout: WorkoutEntity)
}
