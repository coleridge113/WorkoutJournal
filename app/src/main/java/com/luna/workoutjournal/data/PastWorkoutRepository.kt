package com.luna.workoutjournal.data

import androidx.room3.withReadTransaction
import androidx.room3.withWriteTransaction
import com.luna.workoutjournal.data.db.AppDatabase
import com.luna.workoutjournal.data.db.LoggedSetEntity
import com.luna.workoutjournal.data.db.SyncKind
import com.luna.workoutjournal.data.db.WorkoutEntity
import com.luna.workoutjournal.domain.DayWorkout
import com.luna.workoutjournal.domain.PastExercise
import com.luna.workoutjournal.domain.PastWorkout
import com.luna.workoutjournal.domain.nextSetNumber
import com.luna.workoutjournal.domain.rateWorkout
import com.luna.workoutjournal.domain.setBasis
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Finished workouts, one at a time, for looking back at them. */
interface PastWorkoutRepository {
    /** Null if the workout is missing or unfinished. */
    fun workout(id: String): Flow<PastWorkout?>

    // Each change below happens whole or not at all, to a finished workout only,
    // and works out that workout's volume, usual and level again. Later workouts
    // keep theirs.

    /**
     * Changes the weight and reps of a set. With the numbers it has, nothing is
     * written, so the workout keeps its level.
     */
    suspend fun correctSet(setId: String, weightGrams: Long, reps: Int)

    /**
     * Adds a missed set. False, saving nothing, unless [setNumber] is the
     * exercise's next one. The exercise must be in the workout's list, and the
     * set must be one that can be counted.
     */
    suspend fun addSet(
        workoutId: String,
        exerciseId: String,
        setNumber: Int,
        weightGrams: Long,
        reps: Int
    ): Boolean

    /**
     * Removes a set and moves the exercise's later ones down a number. False,
     * changing nothing, for the workout's only set.
     */
    suspend fun removeSet(setId: String): Boolean

    /** Deletes a finished workout with its sets and list; a missing one is fine. */
    suspend fun delete(workoutId: String)
}

class RoomPastWorkoutRepository(private val database: AppDatabase, private val now: () -> Instant) :
    PastWorkoutRepository {
    private val workouts = database.workoutDao()
    private val sync = database.syncDao()

    override fun workout(id: String): Flow<PastWorkout?> = database.invalidationTracker
        .createFlow(*WORKOUT_TABLES)
        .map { database.withReadTransaction { read(id) } }
        .distinctUntilChanged()

    override suspend fun correctSet(setId: String, weightGrams: Long, reps: Int) {
        requireSetValues(weightGrams, reps)
        database.withWriteTransaction {
            val set = requireNotNull(workouts.set(setId)) { "No set" }
            val workout = finished(set.workoutId)
            if (set.weightGrams != weightGrams || set.reps != reps) {
                workouts.correctFinishedSet(setId, weightGrams, reps)
                rate(workout)
            }
        }
    }

    override suspend fun addSet(
        workoutId: String,
        exerciseId: String,
        setNumber: Int,
        weightGrams: Long,
        reps: Int
    ): Boolean {
        requireSetValues(weightGrams, reps)
        return database.withWriteTransaction {
            val workout = finished(workoutId)
            require(workouts.exercises(workoutId).any { it.exerciseId == exerciseId }) {
                "Not in the workout's list"
            }
            val exercise = requireNotNull(database.exerciseDao().get(exerciseId)) { "No exercise" }
            val logged = workouts.sets(workoutId)
            val own = logged.filter { it.exerciseId == exerciseId }
            val expected = setNumber == nextSetNumber(own.map { it.setNumber })
            if (expected) {
                val basis =
                    requireNotNull(
                        setBasis(
                            own.map { it.toWorkoutSet() },
                            logged.map { it.toWorkoutSet() },
                            exercise.bodyWeightSharePercent,
                            database.settingsDao().get()?.bodyWeightGrams
                        )
                    ) { "The set can't be counted" }
                workouts.insert(
                    LoggedSetEntity(
                        id = newId(),
                        workoutId = workoutId,
                        exerciseId = exerciseId,
                        setNumber = setNumber,
                        weightGrams = weightGrams,
                        reps = reps,
                        bodyWeightGrams = basis.bodyWeightGrams,
                        sharePercent = basis.sharePercent,
                        // Not now, which could be weeks after the workout.
                        loggedAt = checkNotNull(workout.finishedAt),
                        sequence = (logged.lastOrNull()?.sequence ?: 0) + 1
                    )
                )
                rate(workout)
            }
            expected
        }
    }

    override suspend fun removeSet(setId: String): Boolean = database.withWriteTransaction {
        val set = requireNotNull(workouts.set(setId)) { "No set" }
        val workout = finished(set.workoutId)
        val removable = workouts.sets(workout.id).size > 1
        if (removable) {
            workouts.delete(set)
            // One at a time, lowest first: no two sets may ever share a number.
            workouts.sets(workout.id, set.exerciseId)
                .filter { it.setNumber > set.setNumber }
                .sortedBy { it.setNumber }
                .forEach { workouts.renumber(it.id, it.setNumber - 1) }
            rate(workout)
        }
        removable
    }

    override suspend fun delete(workoutId: String) {
        database.withWriteTransaction {
            if (workouts.get(workoutId) != null) {
                workouts.delete(finished(workoutId))
                sync.markNow(SyncKind.WORKOUT, workoutId, now, deleted = true)
            }
        }
    }

    /** Only inside a transaction. */
    private suspend fun finished(workoutId: String): WorkoutEntity =
        requireNotNull(workouts.get(workoutId)?.takeIf { it.finishedAt != null }) {
            "No finished workout"
        }

    /**
     * Ends each change to a workout's sets: works out its results again and marks
     * it for upload. Only inside a write transaction.
     */
    private suspend fun rate(workout: WorkoutEntity) {
        val volume = workouts.sets(workout.id).volumeGrams()
        val rating =
            rateWorkout(
                volume,
                workouts.volumesBefore(workout.playlistId, workout.startedAt, workout.id)
            )
        workouts.updateResults(workout.id, volume, rating.usualGrams, rating.level)
        sync.markNow(SyncKind.WORKOUT, workout.id, now)
    }

    /** Only inside a transaction. */
    private suspend fun read(workoutId: String): PastWorkout? {
        val workout = workouts.get(workoutId)?.takeIf { it.finishedAt != null } ?: return null
        val savedBodyWeight = database.settingsDao().get()?.bodyWeightGrams
        val logged = workouts.sets(workoutId)
        val all = logged.map { it.toWorkoutSet() }
        val byExercise = logged.groupBy { it.exerciseId }
        return PastWorkout(
            workout =
                DayWorkout(
                    id = workout.id,
                    date = workout.date,
                    playlistName =
                        checkNotNull(database.playlistDao().get(workout.playlistId)).name,
                    volumeGrams = checkNotNull(workout.volumeGrams),
                    level = checkNotNull(workout.level),
                    usualGrams = workout.usualGrams
                ),
            exercises =
                workouts.exercises(workoutId).map { entry ->
                    val exercise = checkNotNull(database.exerciseDao().get(entry.exerciseId))
                    val own = byExercise[entry.exerciseId].orEmpty().sortedBy { it.setNumber }
                    val (warmUps, working) = own.partition { it.isWarmUp }
                    PastExercise(
                        exerciseId = entry.exerciseId,
                        name = exercise.name,
                        sharePercent = exercise.bodyWeightSharePercent,
                        plan = entry.toPlan(),
                        sets = working.map { it.toWorkoutSet() },
                        basis =
                            setBasis(
                                own.map { it.toWorkoutSet() },
                                all,
                                exercise.bodyWeightSharePercent,
                                savedBodyWeight
                            ),
                        warmUps = warmUps.map { it.toWorkoutSet() }
                    )
                }
        )
    }
}
