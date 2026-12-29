package com.luna.workoutjournal.data

import androidx.room3.withReadTransaction
import androidx.room3.withWriteTransaction
import com.luna.workoutjournal.data.db.AppDatabase
import com.luna.workoutjournal.data.db.LoggedSetEntity
import com.luna.workoutjournal.data.db.SyncKind
import com.luna.workoutjournal.data.db.WorkoutEntity
import com.luna.workoutjournal.data.db.WorkoutExerciseEntity
import com.luna.workoutjournal.data.db.weight
import com.luna.workoutjournal.domain.BODY_WEIGHT_GRAMS
import com.luna.workoutjournal.domain.DayWorkout
import com.luna.workoutjournal.domain.MissedWorkout
import com.luna.workoutjournal.domain.PastExercise
import com.luna.workoutjournal.domain.PastWorkout
import com.luna.workoutjournal.domain.WORKOUT_NOTE_LENGTH
import com.luna.workoutjournal.domain.Weight
import com.luna.workoutjournal.domain.cleanNote
import com.luna.workoutjournal.domain.nextSetNumber
import com.luna.workoutjournal.domain.pastStart
import com.luna.workoutjournal.domain.rateWorkout
import com.luna.workoutjournal.domain.setBasis
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Finished workouts, one at a time, for looking back at them. */
interface PastWorkoutRepository {
    /** Null if the workout is missing or unfinished. */
    fun workout(id: String): Flow<PastWorkout?>

    /**
     * Saves a workout on a past day, all of it or none: with its shares, its
     * results against the ones before it, and the rotation moved on if its
     * playlist is next and no finished workout is later. One whose id exists is
     * left as it is. Refused: a day that isn't before today, no exercises, an
     * exercise without sets, and a body weight or share that is needed and
     * missing.
     */
    suspend fun add(workout: MissedWorkout)

    // Each change below happens whole or not at all, to a finished workout only,
    // and works out that workout's volume, usual and level again. Later workouts
    // keep theirs. [setNote] and [delete] work nothing out.

    /**
     * Changes the weight, reps and kind of a set. A change of kind numbers the
     * exercise's sets again. With what it has, nothing is written, so the workout
     * keeps its level. False, changing nothing, if it would leave the workout
     * without a working set.
     */
    suspend fun correctSet(setId: String, weight: Weight, reps: Int, warmUp: Boolean): Boolean

    /**
     * Adds a missed working set, with [sharePercent] if the exercise has no set in
     * the workout to take it from. False, saving nothing, unless [setNumber] is the
     * exercise's next one. The exercise must be in the workout's list, and the
     * set must be one that can be counted.
     */
    suspend fun addSet(
        workoutId: String,
        exerciseId: String,
        setNumber: Int,
        weight: Weight,
        reps: Int,
        sharePercent: Int
    ): Boolean

    /**
     * Removes a set and moves the exercise's later ones of its kind down a number.
     * False, changing nothing, for the workout's only working set.
     */
    suspend fun removeSet(setId: String): Boolean

    /**
     * Saves [note] as [cleanNote] leaves it; a blank one removes the note. The
     * volume, usual and level stay. Refused: one that is then too long, and a
     * workout that isn't there or isn't finished.
     */
    suspend fun setNote(workoutId: String, note: String)

    /** Deletes a finished workout with its sets and list; a missing one is fine. */
    suspend fun delete(workoutId: String)
}

class RoomPastWorkoutRepository(
    private val database: AppDatabase,
    private val now: () -> Instant,
    private val zone: () -> ZoneId
) : PastWorkoutRepository {
    private val workouts = database.workoutDao()
    private val sync = database.syncDao()

    override fun workout(id: String): Flow<PastWorkout?> = database.invalidationTracker
        .createFlow(*WORKOUT_TABLES)
        .map { database.withReadTransaction { read(id) } }
        .distinctUntilChanged()

    override suspend fun add(workout: MissedWorkout) {
        database.withWriteTransaction {
            if (workouts.get(workout.id) != null) return@withWriteTransaction
            requireWhole(workout)
            saveShares(workout)
            val onBody = workout.exercises.any { it.sharePercent > 0 }
            require(!onBody || workout.bodyWeightGrams != null) {
                "Body weight missing"
            }

            val start = pastStart(workout.date, zone(), workouts.latestStartOn(workout.date))
            val saved =
                WorkoutEntity(
                    id = workout.id,
                    playlistId = workout.playlistId,
                    date = workout.date,
                    startedAt = start,
                    finishedAt = start
                )
            workouts.insert(saved)
            insertExercises(saved, workout)
            rate(saved)
            if (!workouts.anyFinishedAfter(start, saved.id)) {
                database.moveRotationOn(saved.playlistId, now)
            }
        }
    }

    private fun requireWhole(workout: MissedWorkout) {
        require(workout.date < now().atZone(zone()).toLocalDate()) { "Not a past day" }
        require(workout.exercises.isNotEmpty()) { "No exercises" }
        require(workout.exercises.all { it.sets.isNotEmpty() }) { "An exercise without sets" }
        workout.exercises.flatMap { it.sets }.forEach { requireSetValues(it.weight, it.reps) }
        require(workout.exercises.all { it.sharePercent in 0..100 }) { "A share is 0 to 100" }
        workout.bodyWeightGrams?.let {
            require(it in BODY_WEIGHT_GRAMS) { "A body weight is 20 to 300 kg" }
        }
    }

    /** Saves the answered ones; every exercise must then have one. Only inside a transaction. */
    private suspend fun saveShares(workout: MissedWorkout) {
        val exercises = database.exerciseDao()
        val ids = workout.exercises.map { it.exerciseId }
        val known =
            exercises.saveAnsweredShares(ids, workout.shares) {
                sync.markNow(SyncKind.EXERCISE, it, now)
            }
        require(known) { "Body-weight share unknown" }
    }

    /** The list and the sets, numbered in the order given. Only inside a transaction. */
    private suspend fun insertExercises(saved: WorkoutEntity, workout: MissedWorkout) {
        var sequence = 0
        workout.exercises.forEachIndexed { position, exercise ->
            workouts.insert(
                WorkoutExerciseEntity(
                    id = newId(),
                    workoutId = saved.id,
                    exerciseId = exercise.exerciseId,
                    position = position,
                    plannedSets = exercise.plan.sets,
                    plannedReps = exercise.plan.reps,
                    plannedWeightGrams = exercise.plan.weightGrams,
                    restSeconds = exercise.plan.restSeconds
                )
            )
            exercise.sets.forEachIndexed { place, set ->
                workouts.insert(
                    LoggedSetEntity(
                        id = newId(),
                        workoutId = saved.id,
                        exerciseId = exercise.exerciseId,
                        setNumber = place + 1,
                        weightGrams = set.weight.grams,
                        lbPartGrams = set.weight.lbPartGrams,
                        reps = set.reps,
                        bodyWeightGrams = workout.bodyWeightGrams ?: 0,
                        sharePercent = exercise.sharePercent,
                        loggedAt = saved.startedAt,
                        sequence = ++sequence
                    )
                )
            }
        }
    }

    override suspend fun correctSet(
        setId: String,
        weight: Weight,
        reps: Int,
        warmUp: Boolean
    ): Boolean {
        requireSetValues(weight, reps)
        return database.withWriteTransaction {
            val set = requireNotNull(workouts.set(setId)) { "No set" }
            val workout = finished(set.workoutId)
            val moves = set.isWarmUp != warmUp
            if (!moves && set.weight == weight && set.reps == reps) {
                return@withWriteTransaction true
            }
            if (moves && warmUp && !othersHaveWorkingSet(set)) {
                return@withWriteTransaction false
            }
            if (moves) freeNumbers(workout.id, set.exerciseId)
            workouts.correctFinishedSet(
                setId,
                weight.grams,
                weight.lbPartGrams,
                reps,
                warmUp
            )
            if (moves) number(workout.id, set.exerciseId)
            rate(workout)
            true
        }
    }

    private suspend fun othersHaveWorkingSet(set: LoggedSetEntity) =
        workouts.sets(set.workoutId).filter { it.id != set.id }.hasWorkingSet()

    /**
     * Gives an exercise's sets numbers that no set can have, of either kind. SQLite
     * checks that numbers are unique row by row.
     */
    private suspend fun freeNumbers(workoutId: String, exerciseId: String) {
        workouts.sets(workoutId, exerciseId)
            .forEachIndexed { place, set -> workouts.renumber(set.id, -(place + 1)) }
    }

    /** Numbers both kinds from 1 in the order logged, after [freeNumbers]. */
    private suspend fun number(workoutId: String, exerciseId: String) {
        workouts.sets(workoutId, exerciseId)
            .groupBy { it.isWarmUp }
            .values
            .forEach { kind ->
                kind.forEachIndexed { place, set -> workouts.renumber(set.id, place + 1) }
            }
    }

    override suspend fun addSet(
        workoutId: String,
        exerciseId: String,
        setNumber: Int,
        weight: Weight,
        reps: Int,
        sharePercent: Int
    ): Boolean {
        requireSetValues(weight, reps)
        return database.withWriteTransaction {
            val workout = finished(workoutId)
            require(workouts.exercises(workoutId).any { it.exerciseId == exerciseId }) {
                "Not in the workout's list"
            }
            val exercise = requireNotNull(database.exerciseDao().get(exerciseId)) { "No exercise" }
            val logged = workouts.sets(workoutId)
            val own = logged.filter { it.exerciseId == exerciseId }
            val working = own.filterNot { it.isWarmUp }
            val expected = setNumber == nextSetNumber(working.map { it.setNumber })
            if (expected) {
                val basis =
                    requireNotNull(
                        setBasis(
                            own.map { it.toWorkoutSet() },
                            logged.map { it.toWorkoutSet() },
                            // The page's, as it may have changed; still none if unknown.
                            exercise.bodyWeightSharePercent?.let { sharePercent },
                            database.settingsDao().get()?.bodyWeightGrams
                        )
                    ) { "The set can't be counted" }
                workouts.insert(
                    LoggedSetEntity(
                        id = newId(),
                        workoutId = workoutId,
                        exerciseId = exerciseId,
                        setNumber = setNumber,
                        weightGrams = weight.grams,
                        lbPartGrams = weight.lbPartGrams,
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
        val removable = set.isWarmUp || othersHaveWorkingSet(set)
        if (removable) {
            workouts.delete(set)
            // One at a time, lowest first: no two sets may ever share a number.
            workouts.sets(workout.id, set.exerciseId)
                .filter { it.isWarmUp == set.isWarmUp && it.setNumber > set.setNumber }
                .sortedBy { it.setNumber }
                .forEach { workouts.renumber(it.id, it.setNumber - 1) }
            rate(workout)
        }
        removable
    }

    override suspend fun setNote(workoutId: String, note: String) {
        val saved = requireNote(note, WORKOUT_NOTE_LENGTH)
        database.withWriteTransaction {
            finished(workoutId)
            sync.markingChange(
                SyncKind.WORKOUT,
                workoutId,
                now,
                read = { workouts.get(workoutId)?.note }
            ) {
                workouts.setNote(workoutId, saved)
            }
        }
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
                    usualGrams = workout.usualGrams,
                    hasNote = workout.note != null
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
                        warmUps = warmUps.map { it.toWorkoutSet() },
                        unit = exercise.weightUnit,
                        loading = exercise.loading()
                    )
                },
            note = workout.note
        )
    }
}
