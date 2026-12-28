package com.luna.workoutjournal.data

import androidx.room3.withReadTransaction
import com.luna.workoutjournal.data.db.AppDatabase
import com.luna.workoutjournal.data.db.LoggedSetEntity
import com.luna.workoutjournal.domain.DayWorkout
import com.luna.workoutjournal.domain.FinishedWorkout
import com.luna.workoutjournal.domain.LiftTrend
import com.luna.workoutjournal.domain.PlaylistRecord
import com.luna.workoutjournal.domain.PlaylistWorkout
import com.luna.workoutjournal.domain.Rating
import com.luna.workoutjournal.domain.ResultExercise
import com.luna.workoutjournal.domain.SetValues
import com.luna.workoutjournal.domain.liftTrends
import com.luna.workoutjournal.domain.playlistRecord
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** What finished workouts add up to. It only reads. */
interface ResultRepository {
    /** By playlist id; a playlist with no finished workout is absent. */
    val records: Flow<Map<String, PlaylistRecord>>

    /** Null with no finished workout of the playlist. */
    fun record(playlistId: String): Flow<PlaylistRecord?>

    /** Null if the workout is missing or unfinished. */
    suspend fun result(workoutId: String): FinishedWorkout?

    /** The finished workouts of a month, deleted playlists included. */
    fun month(month: YearMonth): Flow<List<DayWorkout>>

    /** The earliest date of a finished workout; null with none. */
    val firstDate: Flow<LocalDate?>

    /** Every finished workout, the latest start first, deleted playlists included. */
    val history: Flow<List<PlaylistWorkout>>

    /** Each exercise's last five finished sessions, the latest trained first. */
    val lifts: Flow<List<LiftTrend>>
}

class RoomResultRepository(private val database: AppDatabase) : ResultRepository {
    private val workouts = database.workoutDao()

    override val records: Flow<Map<String, PlaylistRecord>>
        get() =
            workouts.finishedNewestFirst()
                .map { rows ->
                    rows.groupBy({ it.playlistId }, { it.workout })
                        .mapValues { playlistRecord(it.value) }
                }
                .distinctUntilChanged()

    override fun record(playlistId: String): Flow<PlaylistRecord?> = workouts.finishedOf(playlistId)
        .map { if (it.isEmpty()) null else playlistRecord(it) }
        .distinctUntilChanged()

    override suspend fun result(workoutId: String): FinishedWorkout? =
        database.withReadTransaction {
            val workout = workouts.get(workoutId)?.takeIf { it.finishedAt != null }
                ?: return@withReadTransaction null
            val others = workouts.otherFinished(workout.playlistId, workoutId)
            val sets = workouts.sets(workoutId).byExercise()
            val previousSets =
                others.firstOrNull()?.let { workouts.sets(it.id).byExercise() }.orEmpty()
            FinishedWorkout(
                playlistName = checkNotNull(database.playlistDao().get(workout.playlistId)).name,
                date = workout.date,
                volumeGrams = checkNotNull(workout.volumeGrams),
                rating = Rating(workout.usualGrams, checkNotNull(workout.level)),
                earlierVolumes = others.map { checkNotNull(it.volumeGrams) },
                exercises =
                    workouts.exercises(workoutId).map { entry ->
                        ResultExercise(
                            exerciseId = entry.exerciseId,
                            name = checkNotNull(database.exerciseDao().get(entry.exerciseId)).name,
                            sets = sets[entry.exerciseId].orEmpty(),
                            lastTimeSets = previousSets[entry.exerciseId].orEmpty()
                        )
                    }
            )
        }

    override fun month(month: YearMonth): Flow<List<DayWorkout>> =
        workouts.finishedBetween(month.atDay(1), month.atEndOfMonth())

    override val firstDate: Flow<LocalDate?>
        get() = workouts.firstDate().distinctUntilChanged()

    override val history: Flow<List<PlaylistWorkout>>
        get() =
            workouts.finishedNewestFirst()
                .map { rows -> rows.map { PlaylistWorkout(it.playlistId, it.workout) } }
                .distinctUntilChanged()

    override val lifts: Flow<List<LiftTrend>>
        get() = workouts.recentLiftSets().map(::liftTrends).distinctUntilChanged()

    /** The working sets: warm-ups aren't compared. */
    private fun List<LoggedSetEntity>.byExercise() = filterNot { it.isWarmUp }
        .groupBy({ it.exerciseId }, { SetValues(it.setNumber, it.weightGrams, it.reps) })
}
