package com.luna.workoutjournal.data

import com.luna.workoutjournal.domain.MissedWorkout
import com.luna.workoutjournal.domain.PastWorkout
import com.luna.workoutjournal.domain.Weight
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flow

/** The flow emits nothing until given a value, like a database still loading. */
class FakePastWorkoutRepository : PastWorkoutRepository {
    /** What [workout] gives, whatever the id. */
    val past = MutableSharedFlow<PastWorkout?>(replay = 1)

    /** The changes asked for, in order. */
    val changes = mutableListOf<String>()

    /** Set to have every change fail. */
    var failing = false

    /** Set to hold every change until it completes. */
    var gate: CompletableDeferred<Unit>? = null

    /** What [addSet] and [removeSet] answer. */
    var accepted = true

    /** Set to have [workout] fail instead. */
    var readFailing = false

    /**
     * What reads started from now on give, while those already watching keep to
     * [past], as when the database hasn't told them of a change yet.
     */
    var laterReads: Flow<PastWorkout?>? = null

    override fun workout(id: String): Flow<PastWorkout?> = if (readFailing) {
        flow { throw IllegalStateException("The disk is full") }
    } else {
        laterReads ?: past
    }

    /** The share each [addSet] was given. */
    val addShares = mutableListOf<Int>()

    /** The workouts [add] was given. */
    val added = mutableListOf<MissedWorkout>()

    override suspend fun add(workout: MissedWorkout) {
        change("add past ${workout.id}")
        added += workout
    }

    override suspend fun correctSet(
        setId: String,
        weight: Weight,
        reps: Int,
        warmUp: Boolean
    ): Boolean {
        change("correct $setId ${weight.written()} $reps" + if (warmUp) " warm-up" else "")
        return accepted
    }

    override suspend fun addSet(
        workoutId: String,
        exerciseId: String,
        setNumber: Int,
        weight: Weight,
        reps: Int,
        sharePercent: Int
    ): Boolean {
        addShares += sharePercent
        change("add $workoutId $exerciseId $setNumber ${weight.written()} $reps")
        return accepted
    }

    override suspend fun removeSet(setId: String): Boolean {
        change("remove $setId")
        return accepted
    }

    override suspend fun setNote(workoutId: String, note: String) = change("note $workoutId $note")

    override suspend fun delete(workoutId: String) = change("delete $workoutId")

    private suspend fun change(what: String) {
        gate?.await()
        if (failing) throw IllegalStateException("The disk is full")
        changes += what
    }
}
