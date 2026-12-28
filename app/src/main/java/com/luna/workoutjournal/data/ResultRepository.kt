package com.luna.workoutjournal.data

import androidx.room3.withReadTransaction
import com.luna.workoutjournal.data.db.AppDatabase
import com.luna.workoutjournal.data.db.LiftSetRow
import com.luna.workoutjournal.data.db.LoggedSetEntity
import com.luna.workoutjournal.data.db.weight
import com.luna.workoutjournal.domain.DayWorkout
import com.luna.workoutjournal.domain.DraftExercise
import com.luna.workoutjournal.domain.DraftSet
import com.luna.workoutjournal.domain.FillIn
import com.luna.workoutjournal.domain.FinishedWorkout
import com.luna.workoutjournal.domain.LiftHistory
import com.luna.workoutjournal.domain.LiftHistorySet
import com.luna.workoutjournal.domain.LiftSession
import com.luna.workoutjournal.domain.LiftTrend
import com.luna.workoutjournal.domain.MuscleSets
import com.luna.workoutjournal.domain.Plan
import com.luna.workoutjournal.domain.PlaylistRecord
import com.luna.workoutjournal.domain.PlaylistWorkout
import com.luna.workoutjournal.domain.Rating
import com.luna.workoutjournal.domain.ResultExercise
import com.luna.workoutjournal.domain.SetValues
import com.luna.workoutjournal.domain.liftTrends
import com.luna.workoutjournal.domain.pastStart
import com.luna.workoutjournal.domain.playlistRecord
import com.luna.workoutjournal.domain.sameWeightMeaning
import com.luna.workoutjournal.domain.weightOf
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** What finished workouts add up to. It only reads. */
interface ResultRepository {
    /** By playlist id; a playlist with no finished workout is absent. */
    val records: Flow<Map<String, PlaylistRecord>>

    /** Null with no finished workout of the playlist. */
    fun record(playlistId: String): Flow<PlaylistRecord?>

    /**
     * What a workout of the playlist added to [date], with the id [workoutId],
     * starts from: the playlist's exercises, each with its working sets from the
     * last time the playlist was done before the day, else as planned with blank
     * weights. A deleted playlist reads too; null if there is none.
     */
    suspend fun fillIn(playlistId: String, date: LocalDate, workoutId: String): FillIn?

    /**
     * The exercises to add to such a workout, in the order asked: each with its
     * working sets from the last time it was done before [before] in any
     * playlist, else three blank sets of 10. The exercises must exist.
     */
    suspend fun lastSets(exerciseIds: List<String>, before: LocalDate): List<DraftExercise>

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

    /** Every finished session of one exercise; null with none. */
    fun lift(exerciseId: String): Flow<LiftHistory?>

    /**
     * The working sets of finished workouts dated [first] or later, by muscle and
     * day, with the muscles of the exercise list.
     */
    fun muscleSets(first: LocalDate): Flow<MuscleSets>
}

/** For a planned exercise with no rep count. */
private val PLAIN_REPS = checkNotNull(Plan().reps)

class RoomResultRepository(private val database: AppDatabase, private val zone: () -> ZoneId) :
    ResultRepository {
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

    override suspend fun fillIn(playlistId: String, date: LocalDate, workoutId: String): FillIn? =
        database.withReadTransaction {
            val playlist = database.playlistDao().get(playlistId)
                ?: return@withReadTransaction null
            val last = workouts.lastOfBefore(playlistId, date)
            val logged =
                last?.let { workouts.sets(it.id) }.orEmpty()
                    .filterNot { it.isWarmUp }
                    .groupBy { it.exerciseId }
            // As saving it will work out what comes before it.
            val start = pastStart(date, zone(), workouts.latestStartOn(date))
            FillIn(
                playlistName = playlist.name,
                lastDate = last?.date,
                bodyWeightGrams = database.settingsDao().get()?.bodyWeightGrams,
                earlierVolumes = workouts.volumesBefore(playlistId, start, workoutId),
                exercises =
                    database.playlistDao().exercises(playlistId).map {
                        draftExercise(it.exerciseId, it.toPlan(), logged[it.exerciseId].orEmpty())
                    }
            )
        }

    override suspend fun lastSets(
        exerciseIds: List<String>,
        before: LocalDate
    ): List<DraftExercise> = database.withReadTransaction {
        exerciseIds.map {
            draftExercise(it, Plan(), workouts.lastTimeSets(it, before))
        }
    }

    /** With the sets [logged] last time, else its planned ones. Only inside a transaction. */
    private suspend fun draftExercise(
        exerciseId: String,
        plan: Plan,
        logged: List<LoggedSetEntity>
    ): DraftExercise {
        val exercise = checkNotNull(database.exerciseDao().get(exerciseId))
        val draft =
            DraftExercise(
                exerciseId,
                exercise.name,
                exercise.bodyWeightSharePercent,
                plan,
                emptyList(),
                unit = exercise.weightUnit,
                loading = exercise.loading()
            )
        val sets =
            if (logged.isEmpty()) {
                // A planned weight isn't what was lifted, so it stays blank.
                List(plan.sets) { draft.set(null, plan.reps ?: PLAIN_REPS) }
            } else {
                logged.sortedBy { it.setNumber }.map {
                    val share = exercise.bodyWeightSharePercent
                    when {
                        // Compared once the share question is answered.
                        share == null -> DraftSet(it.weight, it.reps, it.sharePercent)

                        sameWeightMeaning(it.sharePercent, share) ->
                            DraftSet(it.weight, it.reps)

                        // Blank, or nothing added where body weight counts now.
                        else -> draft.set(null, it.reps)
                    }
                }
            }
        return draft.copy(sets = sets)
    }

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
                        val exercise =
                            checkNotNull(database.exerciseDao().get(entry.exerciseId))
                        ResultExercise(
                            exerciseId = entry.exerciseId,
                            name = exercise.name,
                            sets = sets[entry.exerciseId].orEmpty(),
                            lastTimeSets = previousSets[entry.exerciseId].orEmpty(),
                            unit = exercise.weightUnit
                        )
                    },
                note = workout.note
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

    override fun lift(exerciseId: String): Flow<LiftHistory?> =
        workouts.liftSets(exerciseId).map { liftHistory(it) }.distinctUntilChanged()

    override fun muscleSets(first: LocalDate): Flow<MuscleSets> = combine(
        workouts.muscleDays(first),
        database.exerciseDao().muscles(),
        ::MuscleSets
    )
        .distinctUntilChanged()

    private fun liftHistory(rows: List<LiftSetRow>): LiftHistory? {
        if (rows.isEmpty()) return null
        val sessions =
            rows.groupBy { it.workoutId }.map { (workoutId, sets) ->
                LiftSession(
                    workoutId,
                    sets.first().date,
                    sets.first().playlistName,
                    sets.map {
                        LiftHistorySet(
                            weightOf(it.weightGrams, it.lbPartGrams),
                            it.reps,
                            it.bodyWeightGrams,
                            it.sharePercent
                        )
                    }
                )
            }
        return LiftHistory(rows.first().exerciseName, sessions, rows.first().weightUnit)
    }

    /** The working sets: warm-ups aren't compared. */
    private fun List<LoggedSetEntity>.byExercise() = filterNot { it.isWarmUp }
        .groupBy({ it.exerciseId }, {
            SetValues(it.setNumber, it.weight, it.reps, it.sharePercent)
        })
}
