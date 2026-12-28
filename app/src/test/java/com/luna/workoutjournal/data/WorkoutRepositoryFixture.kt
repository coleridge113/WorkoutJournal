package com.luna.workoutjournal.data

import androidx.room3.useReaderConnection
import com.luna.workoutjournal.data.db.ExerciseEntity
import com.luna.workoutjournal.data.db.LoggedSetEntity
import com.luna.workoutjournal.data.db.PlaylistEntity
import com.luna.workoutjournal.data.db.PlaylistExerciseEntity
import com.luna.workoutjournal.data.db.RotationItemEntity
import com.luna.workoutjournal.data.db.SettingsEntity
import com.luna.workoutjournal.data.db.WorkoutExerciseEntity
import com.luna.workoutjournal.data.db.failWhen
import com.luna.workoutjournal.data.db.testDatabase
import com.luna.workoutjournal.domain.FinishResult
import com.luna.workoutjournal.domain.PreFill
import com.luna.workoutjournal.domain.SetValues
import com.luna.workoutjournal.domain.StartResult
import com.luna.workoutjournal.domain.Weight
import com.luna.workoutjournal.domain.preFill
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

internal const val HOUR = 3_600L

/** A database with two playlists, and what tests of workouts do with it. */
abstract class WorkoutRepositoryFixture {
    protected val database = testDatabase()
    protected var now = Instant.parse("2026-12-26T10:00:00Z")
    protected var zone: ZoneId = ZoneOffset.UTC
    protected val repository = RoomWorkoutRepository(database, { now }, { zone })
    protected val workouts = database.workoutDao()

    @After
    fun close() = database.close()

    /**
     * Pull and push day in the rotation with pull next, a bench press, a
     * pull-up, and a lift whose share is unknown.
     */
    protected fun test(body: suspend TestScope.() -> Unit) = runTest {
        database.exerciseDao().insert(ExerciseEntity("bench", "Bench", "chest", "barbell", 0))
        database.exerciseDao().insert(
            ExerciseEntity("pullup", "Pull-up", "lats", "body only", 100)
        )
        database.exerciseDao().insert(
            ExerciseEntity("row", "Inverted Row", "lats", "other", null)
        )
        database.playlistDao().insert(PlaylistEntity("pull", "Pull day"))
        database.playlistDao().insert(PlaylistEntity("push", "Push day"))
        database.playlistDao().insert(
            PlaylistExerciseEntity("entry", "pull", "bench", 0, 3, 8, 40_000)
        )
        database.playlistDao().insert(
            PlaylistExerciseEntity("push-entry", "push", "bench", 0, 3, 10, null)
        )
        database.rotationDao().insert(RotationItemEntity("first", "pull", 0))
        database.rotationDao().insert(RotationItemEntity("second", "push", 1))
        database.settingsDao().save(
            SettingsEntity(bodyWeightGrams = 70_000, nextRotationItemId = "first")
        )
        body()
    }

    /** Logs the exercise's next set. */
    protected suspend fun log(workout: String, exercise: String, weightGrams: Long, reps: Int) {
        val last =
            workouts.sets(workout).filter { it.exerciseId == exercise && !it.isWarmUp }
        val number = (last.maxOfOrNull { it.setNumber } ?: 0) + 1
        assertTrue(repository.logSet(workout, exercise, number, Weight(weightGrams), reps))
    }

    /** Writes the next set of its kind straight to the database. */
    protected suspend fun add(
        workout: String,
        exercise: String,
        weightGrams: Long,
        reps: Int,
        warmUp: Boolean = false
    ) {
        val logged = workouts.sets(workout)
        val number =
            logged.count { it.exerciseId == exercise && it.isWarmUp == warmUp } + 1
        val sequence = (logged.lastOrNull()?.sequence ?: 0) + 1
        workouts.insert(
            LoggedSetEntity(
                id = "$workout $sequence",
                workoutId = workout,
                exerciseId = exercise,
                setNumber = number,
                weightGrams = weightGrams,
                reps = reps,
                bodyWeightGrams = 70_000,
                sharePercent = share(exercise)!!,
                loggedAt = now.toEpochMilli(),
                sequence = sequence,
                isWarmUp = warmUp
            )
        )
    }

    /** Puts an exercise at the end of a workout's list, as the playlist would have. */
    protected suspend fun include(workout: String, exercise: String, sets: Int = 3) {
        val position = (workouts.exercises(workout).lastOrNull()?.position ?: -1) + 1
        workouts.insert(
            WorkoutExerciseEntity("$workout $exercise", workout, exercise, position, sets, 10)
        )
    }

    /** The next set's pre-fill, from what the repository reports. */
    protected suspend fun preFill(workout: String, exercise: String): PreFill {
        val entry = repository.workout(workout).first()!!.exercises
            .firstOrNull { it.exerciseId == exercise } ?: return PreFill()
        return preFill(
            setNumber = (entry.sets.maxOfOrNull { it.setNumber } ?: 0) + 1,
            lastTimeSets = entry.lastTimeSets,
            todaySets = entry.sets.map {
                SetValues(it.setNumber, it.weight, it.reps, it.sharePercent)
            },
            planned = PreFill(entry.plan.weightGrams?.let(::Weight), entry.plan.reps),
            sharePercent = entry.sharePercent
        )
    }

    protected fun later(seconds: Long = 24 * HOUR) {
        now = now.plusSeconds(seconds)
    }

    /** The id of the workout this start gives. */
    protected suspend fun started(playlistId: String = "pull") =
        (repository.start(playlistId) as StartResult.Started).workoutId

    /** A finished workout with one bench set, a day after the one before. */
    protected suspend fun bench(weightGrams: Long, playlistId: String = "pull"): FinishResult =
        repository.finish(benched(weightGrams, playlistId))

    /** The id of an unfinished one with that set, a day after the one before. */
    protected suspend fun benched(weightGrams: Long, playlistId: String = "pull"): String {
        later()
        val workout = started(playlistId)
        log(workout, "bench", weightGrams, 10)
        return workout
    }

    protected suspend fun savedUsuals(): List<Long?> = database.useReaderConnection { connection ->
        connection.usePrepared("SELECT usualGrams FROM workout ORDER BY startedAt") {
            buildList { while (it.step()) add(if (it.isNull(0)) null else it.getLong(0)) }
        }
    }

    protected suspend fun next() = database.settingsDao().get()?.nextRotationItemId

    protected suspend fun assertRefused(block: suspend () -> Unit) {
        val failure = runCatching { block() }.exceptionOrNull()
        assertEquals(IllegalArgumentException::class.java, failure?.javaClass)
    }

    protected suspend fun open() = repository.openWorkout.first()

    protected suspend fun count(table: String) = database.useReaderConnection { connection ->
        connection.usePrepared("SELECT COUNT(*) FROM $table") {
            it.step()
            it.getLong(0).toInt()
        }
    }

    protected suspend fun fail(event: String) = database.failWhen(event)

    protected suspend fun detail(workout: String) = repository.workout(workout).first()

    protected suspend fun list(workout: String) = workouts.exercises(workout).map { it.exerciseId }

    protected suspend fun share(exercise: String) =
        database.exerciseDao().get(exercise)!!.bodyWeightSharePercent

    protected suspend fun exercise(id: String, share: Int? = 0) =
        database.exerciseDao().insert(ExerciseEntity(id, id, "lats", "cable", share))
}
