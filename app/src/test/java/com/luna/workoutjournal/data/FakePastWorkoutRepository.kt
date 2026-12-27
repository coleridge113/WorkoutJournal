package com.luna.workoutjournal.data

import com.luna.workoutjournal.domain.PastWorkout
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow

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

    override fun workout(id: String): Flow<PastWorkout?> = past

    override suspend fun correctSet(setId: String, weightGrams: Long, reps: Int) =
        change("correct $setId $weightGrams $reps")

    override suspend fun addSet(
        workoutId: String,
        exerciseId: String,
        setNumber: Int,
        weightGrams: Long,
        reps: Int
    ): Boolean {
        change("add $workoutId $exerciseId $setNumber $weightGrams $reps")
        return accepted
    }

    override suspend fun removeSet(setId: String): Boolean {
        change("remove $setId")
        return accepted
    }

    override suspend fun delete(workoutId: String) = change("delete $workoutId")

    private suspend fun change(what: String) {
        gate?.await()
        if (failing) throw IllegalStateException("The disk is full")
        changes += what
    }
}
