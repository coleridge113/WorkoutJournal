package com.luna.workoutjournal.data

import com.luna.workoutjournal.domain.FinishResult
import com.luna.workoutjournal.domain.FinishedSummary
import com.luna.workoutjournal.domain.HeatLevel
import com.luna.workoutjournal.domain.OpenWorkout
import com.luna.workoutjournal.domain.PreFill
import com.luna.workoutjournal.domain.Rating
import com.luna.workoutjournal.domain.StartResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableSharedFlow

/**
 * Answers as it is told to and records what was asked. The two flows emit
 * nothing until given a value, like a database still loading.
 */
class FakeWorkoutRepository : WorkoutRepository {
    override val openWorkout = MutableSharedFlow<OpenWorkout?>(replay = 1)
    override val lastFinished = MutableSharedFlow<FinishedSummary?>(replay = 1)

    var startResult: StartResult = StartResult.Started("workout")
    var preFill = PreFill()
    var finishResult: FinishResult =
        FinishResult.Finished(0, Rating(null, HeatLevel.THREE))

    var failing = false

    /** Set to hold saves until it is completed. */
    var gate: CompletableDeferred<Unit>? = null

    /** Every write that went through, as its name and arguments. */
    val writes = mutableListOf<String>()

    override suspend fun start(playlistId: String): StartResult {
        write("start $playlistId")
        return startResult
    }

    override suspend fun finishAndStart(openWorkoutId: String, playlistId: String): StartResult {
        write("finishAndStart $openWorkoutId $playlistId")
        return startResult
    }

    override suspend fun logSet(
        workoutId: String,
        exerciseId: String,
        weightGrams: Long,
        reps: Int
    ) = write("logSet $workoutId $exerciseId $weightGrams $reps")

    override suspend fun undoLastSet(workoutId: String) = write("undoLastSet $workoutId")

    override suspend fun preFill(workoutId: String, exerciseId: String) = preFill

    override suspend fun finish(workoutId: String): FinishResult {
        write("finish $workoutId")
        return finishResult
    }

    override suspend fun discard(workoutId: String) = write("discard $workoutId")

    override suspend fun discardIfEmpty(workoutId: String) = write("discardIfEmpty $workoutId")

    private suspend fun write(call: String) {
        gate?.await()
        if (failing) throw IllegalStateException("The disk is full")
        writes += call
    }
}
