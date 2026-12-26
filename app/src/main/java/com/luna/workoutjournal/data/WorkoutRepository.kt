package com.luna.workoutjournal.data

import androidx.room3.withReadTransaction
import androidx.room3.withWriteTransaction
import com.luna.workoutjournal.data.db.AppDatabase
import com.luna.workoutjournal.data.db.LoggedSetEntity
import com.luna.workoutjournal.data.db.WorkoutEntity
import com.luna.workoutjournal.domain.FinishResult
import com.luna.workoutjournal.domain.PreFill
import com.luna.workoutjournal.domain.Rating
import com.luna.workoutjournal.domain.RotationItem
import com.luna.workoutjournal.domain.SetValues
import com.luna.workoutjournal.domain.Workout
import com.luna.workoutjournal.domain.nextAfterFinish
import com.luna.workoutjournal.domain.preFill as preFillRule
import com.luna.workoutjournal.domain.rateWorkout
import com.luna.workoutjournal.domain.setVolumeGrams
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

interface WorkoutRepository {
    /** The unfinished workout, if there is one. */
    val openWorkout: Flow<Workout?>

    suspend fun start(playlistId: String): Workout

    suspend fun logSet(workoutId: String, exerciseId: String, weightGrams: Long, reps: Int)

    suspend fun undoLastSet(workoutId: String)

    /** What the next set of this exercise starts out showing. */
    suspend fun preFill(workoutId: String, exerciseId: String): PreFill

    suspend fun finish(workoutId: String): FinishResult
}

class RoomWorkoutRepository(
    private val database: AppDatabase,
    private val now: () -> Instant,
    private val zone: () -> ZoneId
) : WorkoutRepository {
    private val workouts = database.workoutDao()
    private val settings = database.settingsDao()

    override val openWorkout: Flow<Workout?> = workouts.openFlow().map { it?.toWorkout() }

    override suspend fun start(playlistId: String): Workout = database.withWriteTransaction {
        workouts.open()?.toWorkout() ?: run {
            val startedAt = now()
            val workout =
                WorkoutEntity(
                    id = newId(),
                    playlistId = playlistId,
                    date = startedAt.atZone(zone()).toLocalDate(),
                    startedAt = startedAt.toEpochMilli()
                )
            workouts.insert(workout)
            workout.toWorkout()
        }
    }

    override suspend fun logSet(
        workoutId: String,
        exerciseId: String,
        weightGrams: Long,
        reps: Int
    ) {
        require(reps >= 1) { "A set needs at least one rep" }
        require(weightGrams >= 0) { "Weight can't be below 0" }
        database.withWriteTransaction {
            unfinished(workoutId)
            val exercise = requireNotNull(database.exerciseDao().get(exerciseId)) { "No exercise" }
            val share =
                requireNotNull(exercise.bodyWeightSharePercent) { "Body-weight share unknown" }
            val bodyWeight = settings.get()?.bodyWeightGrams
            require(share == 0 || bodyWeight != null) { "Body weight missing" }

            val sets = workouts.sets(workoutId)
            workouts.insert(
                LoggedSetEntity(
                    id = newId(),
                    workoutId = workoutId,
                    exerciseId = exerciseId,
                    setNumber = nextSetNumber(sets.filter { it.exerciseId == exerciseId }),
                    weightGrams = weightGrams,
                    reps = reps,
                    bodyWeightGrams = bodyWeight ?: 0,
                    sharePercent = share,
                    loggedAt = now().toEpochMilli(),
                    sequence = (sets.lastOrNull()?.sequence ?: 0) + 1
                )
            )
        }
    }

    override suspend fun undoLastSet(workoutId: String) {
        database.withWriteTransaction {
            unfinished(workoutId)
            workouts.lastSet(workoutId)?.let { workouts.delete(it) }
        }
    }

    override suspend fun preFill(workoutId: String, exerciseId: String): PreFill =
        database.withReadTransaction {
            val workout = requireNotNull(workouts.get(workoutId)) { "No workout" }
            val today = todaySets(workoutId, exerciseId)
            val planned =
                database
                    .playlistDao()
                    .exercises(workout.playlistId)
                    .firstOrNull { it.exerciseId == exerciseId }
            preFillRule(
                setNumber = nextSetNumber(today),
                lastTimeSets = workouts.lastTimeSets(exerciseId).map { it.toValues() },
                todaySets = today.map { it.toValues() },
                planned = PreFill(planned?.plannedWeightGrams, planned?.plannedReps)
            )
        }

    override suspend fun finish(workoutId: String): FinishResult = database.withWriteTransaction {
        val workout = workouts.get(workoutId)
        when {
            workout == null -> FinishResult.Discarded
            workout.finishedAt != null -> workout.savedResult()
            else -> finishOpen(workout)
        }
    }

    /** Only inside a write transaction. */
    private suspend fun finishOpen(workout: WorkoutEntity): FinishResult {
        val sets = workouts.sets(workout.id)
        if (sets.isEmpty()) {
            workouts.delete(workout)
            return FinishResult.Discarded
        }
        val volume =
            sets.sumOf {
                setVolumeGrams(it.weightGrams, it.reps, it.bodyWeightGrams, it.sharePercent)
            }
        val rating = rateWorkout(volume, workouts.finishedVolumes(workout.playlistId))
        workouts.update(
            workout.copy(
                finishedAt = now().toEpochMilli(),
                volumeGrams = volume,
                usualGrams = rating.usualGrams,
                level = rating.level
            )
        )
        moveRotationOn(workout.playlistId)
        return FinishResult.Finished(volume, rating)
    }

    private suspend fun moveRotationOn(finishedPlaylistId: String) {
        val items = database.rotationDao().items().map { RotationItem(it.id, it.playlistId) }
        val nextId = settings.get()?.nextRotationItemId
        val movedTo = nextAfterFinish(items, nextId, finishedPlaylistId)
        if (movedTo != nextId) settings.moveMarker(movedTo)
    }

    private suspend fun unfinished(workoutId: String) {
        val workout = requireNotNull(workouts.get(workoutId)) { "No workout" }
        require(workout.finishedAt == null) { "The workout is finished" }
    }

    private suspend fun todaySets(workoutId: String, exerciseId: String) =
        workouts.sets(workoutId).filter { it.exerciseId == exerciseId }

    private fun nextSetNumber(sets: List<LoggedSetEntity>) =
        (sets.maxOfOrNull { it.setNumber } ?: 0) + 1
}

private fun WorkoutEntity.toWorkout() = Workout(id, playlistId, date, startedAt, finishedAt)

private fun WorkoutEntity.savedResult() = FinishResult.Finished(
    volumeGrams = checkNotNull(volumeGrams),
    rating = Rating(usualGrams, checkNotNull(level))
)

private fun LoggedSetEntity.toValues() = SetValues(setNumber, weightGrams, reps)
