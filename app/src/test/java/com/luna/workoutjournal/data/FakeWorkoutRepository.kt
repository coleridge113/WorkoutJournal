package com.luna.workoutjournal.data

import com.luna.workoutjournal.domain.FinishResult
import com.luna.workoutjournal.domain.HeatLevel
import com.luna.workoutjournal.domain.OpenWorkout
import com.luna.workoutjournal.domain.Rating
import com.luna.workoutjournal.domain.StartResult
import com.luna.workoutjournal.domain.Weight
import com.luna.workoutjournal.domain.WorkoutDetail
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.map

/**
 * Answers as it is told to and records what was asked. The flows emit nothing
 * until given a value, like a database still loading.
 */
class FakeWorkoutRepository : WorkoutRepository {
    override val openWorkout = MutableSharedFlow<OpenWorkout?>(replay = 1)

    /** What [workout] gives, whatever the id. */
    val detail = MutableSharedFlow<WorkoutDetail?>(replay = 1)

    var startResult: StartResult = StartResult.Started("workout")
    var finishResult: FinishResult =
        FinishResult.Finished(0, Rating(null, HeatLevel.THREE))

    var failing = false

    /** Set to have the writes that can be refused answer false. */
    var refusing = false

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

    override suspend fun discardAndStart(openWorkoutId: String, playlistId: String): StartResult {
        write("discardAndStart $openWorkoutId $playlistId")
        return startResult
    }

    override fun workout(id: String) = detail

    override fun exerciseIds(workoutId: String) =
        detail.map { workout -> workout?.exercises.orEmpty().map { it.exerciseId }.toSet() }

    override suspend fun logSet(
        workoutId: String,
        exerciseId: String,
        setNumber: Int,
        weight: Weight,
        reps: Int,
        warmUp: Boolean,
        sharePercent: Int?
    ) = answer(
        "logSet $workoutId $exerciseId $setNumber ${weight.written()} $reps" +
            (if ((sharePercent ?: 0) > 0) " share $sharePercent" else "") +
            if (warmUp) " warm-up" else ""
    )

    override suspend fun correctSet(setId: String, weight: Weight, reps: Int) =
        write("correctSet $setId ${weight.written()} $reps")

    override suspend fun addExercises(
        workoutId: String,
        exerciseIds: List<String>,
        shares: Map<String, Int>
    ) = answer("addExercises $workoutId $exerciseIds $shares")

    override suspend fun swapExercise(
        workoutId: String,
        oldId: String,
        newId: String,
        shares: Map<String, Int>
    ) = answer("swapExercise $workoutId $oldId $newId $shares")

    override suspend fun removeExercise(workoutId: String, exerciseId: String) =
        answer("removeExercise $workoutId $exerciseId")

    override suspend fun setBodyWeight(grams: Long) = write("setBodyWeight $grams")

    override suspend fun undoLastSet(workoutId: String) = write("undoLastSet $workoutId")

    override suspend fun finish(workoutId: String): FinishResult {
        write("finish $workoutId")
        return finishResult
    }

    override suspend fun discard(workoutId: String) = write("discard $workoutId")

    override suspend fun discardIfEmpty(workoutId: String) = write("discardIfEmpty $workoutId")

    private suspend fun answer(call: String): Boolean {
        write(call, record = !refusing)
        return !refusing
    }

    private suspend fun write(call: String, record: Boolean = true) {
        gate?.await()
        if (failing) throw IllegalStateException("The disk is full")
        if (record) writes += call
    }
}

/** As a write is noted down: the grams, and the lb part where there is one. */
internal fun Weight.written() = "$grams" + lbPartGrams?.let { " lb $it" }.orEmpty()
