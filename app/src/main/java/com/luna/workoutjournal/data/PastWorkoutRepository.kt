package com.luna.workoutjournal.data

import androidx.room3.withReadTransaction
import com.luna.workoutjournal.data.db.AppDatabase
import com.luna.workoutjournal.domain.DayWorkout
import com.luna.workoutjournal.domain.PastExercise
import com.luna.workoutjournal.domain.PastWorkout
import com.luna.workoutjournal.domain.Plan
import com.luna.workoutjournal.domain.setBasis
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Finished workouts, one at a time, for looking back at them. */
interface PastWorkoutRepository {
    /** Null if the workout is missing or unfinished. */
    fun workout(id: String): Flow<PastWorkout?>
}

class RoomPastWorkoutRepository(private val database: AppDatabase) : PastWorkoutRepository {
    private val workouts = database.workoutDao()

    override fun workout(id: String): Flow<PastWorkout?> = database.invalidationTracker
        .createFlow(
            "workout",
            "workout_exercise",
            "logged_set",
            "exercise",
            "playlist",
            "settings"
        )
        .map { database.withReadTransaction { read(id) } }
        .distinctUntilChanged()

    /** Only inside a transaction. */
    private suspend fun read(workoutId: String): PastWorkout? {
        val workout = workouts.get(workoutId)?.takeIf { it.finishedAt != null } ?: return null
        val savedBodyWeight = database.settingsDao().get()?.bodyWeightGrams
        val logged = workouts.sets(workoutId)
        val all = logged.map { it.toWorkoutSet() }
        val sets = logged.groupBy({ it.exerciseId }, { it.toWorkoutSet() })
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
                    val own = sets[entry.exerciseId].orEmpty().sortedBy { it.setNumber }
                    PastExercise(
                        exerciseId = entry.exerciseId,
                        name = exercise.name,
                        sharePercent = exercise.bodyWeightSharePercent,
                        plan =
                            Plan(
                                entry.plannedSets,
                                entry.plannedReps,
                                entry.plannedWeightGrams,
                                entry.restSeconds
                            ),
                        sets = own,
                        basis =
                            setBasis(own, all, exercise.bodyWeightSharePercent, savedBodyWeight)
                    )
                }
        )
    }
}
