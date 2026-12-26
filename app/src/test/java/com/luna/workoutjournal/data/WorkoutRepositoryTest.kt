package com.luna.workoutjournal.data

import androidx.room3.useReaderConnection
import androidx.room3.useWriterConnection
import androidx.sqlite.SQLiteException
import com.luna.workoutjournal.data.db.ExerciseEntity
import com.luna.workoutjournal.data.db.LoggedSetEntity
import com.luna.workoutjournal.data.db.PlaylistEntity
import com.luna.workoutjournal.data.db.PlaylistExerciseEntity
import com.luna.workoutjournal.data.db.RotationItemEntity
import com.luna.workoutjournal.data.db.SettingsEntity
import com.luna.workoutjournal.data.db.WorkoutEntity
import com.luna.workoutjournal.data.db.testDatabase
import com.luna.workoutjournal.domain.FinishResult
import com.luna.workoutjournal.domain.FinishedSummary
import com.luna.workoutjournal.domain.HeatLevel
import com.luna.workoutjournal.domain.OpenWorkout
import com.luna.workoutjournal.domain.PreFill
import com.luna.workoutjournal.domain.Rating
import com.luna.workoutjournal.domain.StartResult
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

private const val HOUR = 3_600L

class WorkoutRepositoryTest {
    private val database = testDatabase()
    private var now = Instant.parse("2026-12-26T10:00:00Z")
    private var zone: ZoneId = ZoneOffset.UTC
    private val repository = RoomWorkoutRepository(database, { now }, { zone })
    private val workouts = database.workoutDao()

    @After
    fun close() = database.close()

    /**
     * Pull and push day in the rotation with pull next, a bench press, a
     * pull-up, and a lift whose share is unknown.
     */
    private fun test(body: suspend TestScope.() -> Unit) = runTest {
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

    private fun later(seconds: Long = 24 * HOUR) {
        now = now.plusSeconds(seconds)
    }

    /** The id of the workout this start gives. */
    private suspend fun started(playlistId: String = "pull") =
        (repository.start(playlistId) as StartResult.Started).workoutId

    /** A finished workout with one bench set, a day after the one before. */
    private suspend fun bench(weightGrams: Long, playlistId: String = "pull"): FinishResult {
        later()
        val workout = started(playlistId)
        repository.logSet(workout, "bench", weightGrams, 10)
        return repository.finish(workout)
    }

    private suspend fun savedUsuals(): List<Long?> = database.useReaderConnection { connection ->
        connection.usePrepared("SELECT usualGrams FROM workout ORDER BY startedAt") {
            buildList { while (it.step()) add(if (it.isNull(0)) null else it.getLong(0)) }
        }
    }

    @Test
    fun `last time is the latest start, not the last one saved`() = test {
        bench(55_000)
        later(-72 * HOUR)
        bench(50_000)
        later(96 * HOUR)
        val workout = started()

        assertEquals(PreFill(55_000, 10), repository.preFill(workout, "bench"))
    }

    private suspend fun next() = database.settingsDao().get()?.nextRotationItemId

    private suspend fun assertRefused(block: suspend () -> Unit) {
        val failure = runCatching { block() }.exceptionOrNull()
        assertEquals(IllegalArgumentException::class.java, failure?.javaClass)
    }

    @Test
    fun `log, undo and finish`() = test {
        val workout = started()
        repository.logSet(workout, "bench", 60_000, 10)
        repository.logSet(workout, "pullup", 0, 8)
        repository.logSet(workout, "bench", 60_000, 9)
        repository.undoLastSet(workout)

        val result = repository.finish(workout)

        val volume = 600_000L + 560_000L
        assertEquals(FinishResult.Finished(volume, Rating(null, HeatLevel.THREE)), result)
        assertEquals(listOf("bench", "pullup"), workouts.sets(workout).map { it.exerciseId })
        val saved = workouts.get(workout)!!
        assertEquals(volume, saved.volumeGrams)
        assertEquals(HeatLevel.THREE, saved.level)
        assertEquals(now.toEpochMilli(), saved.finishedAt)
        assertEquals("second", next())
    }

    @Test
    fun `undo takes the last set logged even if the clock went back`() = test {
        val workout = started()
        repository.logSet(workout, "bench", 60_000, 10)
        later(-HOUR)
        repository.logSet(workout, "bench", 60_000, 9)

        repository.undoLastSet(workout)

        assertEquals(listOf(10), workouts.sets(workout).map { it.reps })
    }

    @Test
    fun `undo follows the sequence, not the row or the time`() = test {
        val workout = started()
        // The row added first and timed latest is not the last one logged.
        workouts.insert(
            LoggedSetEntity("second", workout, "bench", 2, 60_000, 9, 0, 0, 2_000, 2)
        )
        workouts.insert(
            LoggedSetEntity("first", workout, "bench", 1, 60_000, 10, 0, 0, 1_000, 1)
        )

        assertEquals(listOf("first", "second"), workouts.sets(workout).map { it.id })
        repository.undoLastSet(workout)

        assertEquals(listOf("first"), workouts.sets(workout).map { it.id })
    }

    @Test
    fun `a set is numbered after the highest in its workout`() = test {
        bench(50_000)
        val workout = started()
        repository.logSet(workout, "bench", 60_000, 10)
        repository.logSet(workout, "pullup", 0, 8)
        repository.logSet(workout, "bench", 60_000, 9)

        assertEquals(listOf(1, 2, 3), workouts.sets(workout).map { it.sequence })
        repository.undoLastSet(workout)
        repository.logSet(workout, "pullup", 0, 7)
        assertEquals(listOf(1, 2, 3), workouts.sets(workout).map { it.sequence })
    }

    @Test
    fun `set numbers count per exercise`() = test {
        val workout = started()
        repository.logSet(workout, "bench", 60_000, 10)
        repository.logSet(workout, "pullup", 0, 8)
        repository.logSet(workout, "bench", 60_000, 10)

        assertEquals(listOf(1, 1, 2), workouts.sets(workout).map { it.setNumber })
    }

    @Test
    fun `a later change of body weight leaves old volume alone`() = test {
        val workout = started()
        repository.logSet(workout, "pullup", 0, 10)
        database.settingsDao().save(SettingsEntity(bodyWeightGrams = 80_000))

        val result = repository.finish(workout) as FinishResult.Finished

        assertEquals(700_000L, result.volumeGrams)
    }

    @Test
    fun `a finish that fails partway changes nothing`() = test {
        val workout = started()
        repository.logSet(workout, "bench", 60_000, 10)
        database.useWriterConnection {
            it.usePrepared(
                "CREATE TRIGGER fail BEFORE UPDATE ON settings " +
                    "BEGIN SELECT RAISE(ABORT, 'no'); END"
            ) { statement -> statement.step() }
        }

        val failure = runCatching { repository.finish(workout) }.exceptionOrNull()

        assertEquals(SQLiteException::class.java, failure?.javaClass)
        val saved = workouts.get(workout)!!
        assertNull(saved.finishedAt)
        assertNull(saved.volumeGrams)
        assertNull(saved.level)
        assertEquals("first", next())
    }

    @Test
    fun `finishing twice moves the rotation once`() = test {
        val workout = started()
        repository.logSet(workout, "bench", 60_000, 10)
        val first = repository.finish(workout)
        val finishedAt = workouts.get(workout)!!.finishedAt
        later()

        val second = repository.finish(workout)

        assertEquals(first, second)
        assertEquals(finishedAt, workouts.get(workout)!!.finishedAt)
        assertEquals("second", next())
    }

    @Test
    fun `finishing with no sets discards the workout`() = test {
        val workout = started()

        assertEquals(FinishResult.Discarded, repository.finish(workout))
        assertEquals(FinishResult.Discarded, repository.finish(workout))
        assertNull(workouts.get(workout))
        assertEquals("first", next())
    }

    @Test
    fun `the date is the local day the workout started`() = test {
        zone = ZoneId.of("Asia/Manila")
        now = Instant.parse("2026-12-26T15:30:00Z") // 23:30 in Manila
        val workout = started()
        repository.logSet(workout, "bench", 60_000, 10)
        later(HOUR)

        repository.finish(workout)

        assertEquals(LocalDate.of(2026, 12, 26), workouts.get(workout)!!.date)
    }

    @Test
    fun `a workout is rated against earlier ones of its playlist`() = test {
        bench(50_000)
        bench(50_000)
        bench(50_000)
        bench(90_000, playlistId = "push")

        val result = bench(52_000)

        assertEquals(
            FinishResult.Finished(520_000, Rating(500_000, HeatLevel.NEW_BEST)),
            result
        )
        // Read back from the database, not from the calculation.
        assertEquals(listOf(500_000L), savedUsuals().filterNotNull())
    }

    @Test
    fun `an unfinished workout is ignored for the usual and last time`() = test {
        bench(50_000)
        bench(50_000)
        later()
        workouts.insert(
            WorkoutEntity("stray", "pull", LocalDate.of(2026, 12, 1), now.toEpochMilli())
        )
        workouts.insert(LoggedSetEntity("s", "stray", "bench", 1, 99_000, 3, 0, 0, 0))
        val workout =
            WorkoutEntity("open", "pull", LocalDate.of(2026, 12, 2), now.toEpochMilli())
        workouts.insert(workout)

        assertEquals(PreFill(50_000, 10), repository.preFill("open", "bench"))
        repository.logSet("open", "bench", 50_000, 10)
        val result = repository.finish("open") as FinishResult.Finished
        assertNull(result.rating.usualGrams)
    }

    @Test
    fun `last time comes from any playlist`() = test {
        bench(50_000)
        bench(55_000, playlistId = "push")
        later()
        val workout = started()

        assertEquals(PreFill(55_000, 10), repository.preFill(workout, "bench"))
    }

    @Test
    fun `an exercise never logged uses the plan, then today's weight`() = test {
        val workout = started()

        assertEquals(PreFill(40_000, 8), repository.preFill(workout, "bench"))
        repository.logSet(workout, "bench", 45_000, 7)
        assertEquals(PreFill(45_000, 8), repository.preFill(workout, "bench"))
        assertEquals(PreFill(), repository.preFill(workout, "pullup"))
    }

    @Test
    fun `refuses a set it can't count`() = test {
        val workout = started()

        assertRefused { repository.logSet(workout, "row", 0, 8) }
        assertRefused { repository.logSet(workout, "bench", 60_000, 0) }
        assertRefused { repository.logSet(workout, "bench", -1, 8) }
        assertRefused { repository.logSet(workout, "nothing", 0, 8) }
        assertRefused { repository.logSet("nothing", "bench", 0, 8) }
        database.settingsDao().save(SettingsEntity())
        assertRefused { repository.logSet(workout, "pullup", 0, 8) }
        assertEquals(emptyList<LoggedSetEntity>(), workouts.sets(workout))
    }

    @Test
    fun `a loaded lift needs no body weight`() = test {
        database.settingsDao().save(SettingsEntity())
        val workout = started()

        repository.logSet(workout, "bench", 60_000, 10)

        assertEquals(listOf(0L), workouts.sets(workout).map { it.bodyWeightGrams })
    }

    @Test
    fun `a finished workout takes no more sets and loses none`() = test {
        val workout = started()
        repository.logSet(workout, "bench", 60_000, 10)
        repository.finish(workout)

        assertRefused { repository.logSet(workout, "bench", 60_000, 10) }
        assertRefused { repository.undoLastSet(workout) }
        assertEquals(1, workouts.sets(workout).size)
        assertNotEquals(workout, started())
    }

    private suspend fun open() = repository.openWorkout.first()

    private suspend fun count(table: String) = database.useReaderConnection { connection ->
        connection.usePrepared("SELECT COUNT(*) FROM $table") {
            it.step()
            it.getLong(0).toInt()
        }
    }

    private suspend fun fail(event: String) = database.useWriterConnection {
        it.usePrepared(
            "CREATE TRIGGER fail BEFORE $event BEGIN SELECT RAISE(ABORT, 'no'); END"
        ) { statement ->
            statement.step()
        }
    }

    @Test
    fun `starting opens one workout, and starting it again resumes it`() = test {
        val first = started()
        repository.logSet(first, "bench", 60_000, 10)

        assertEquals(StartResult.Started(first), repository.start("pull"))
        assertEquals(1, count("workout"))
    }

    @Test
    fun `an empty workout just started is resumed`() = test {
        val first = started()
        later(HOUR)

        assertEquals(StartResult.Started(first), repository.start("pull"))
    }

    @Test
    fun `an empty workout from another day is replaced`() = test {
        val first = started()
        later()

        val second = started()

        assertNotEquals(first, second)
        assertEquals(LocalDate.of(2026, 12, 27), workouts.get(second)!!.date)
        assertEquals(1, count("workout"))
    }

    @Test
    fun `another playlist's workout with sets is asked about`() = test {
        val pull = started()
        repository.logSet(pull, "bench", 60_000, 10)

        assertEquals(StartResult.OtherOpen(pull, "Pull day"), repository.start("push"))
        assertEquals(pull, open()!!.id)
        assertEquals(1, count("workout"))
    }

    @Test
    fun `another playlist's empty workout is dropped`() = test {
        val pull = started()

        val push = started("push")

        assertNull(workouts.get(pull))
        assertEquals(push, open()!!.id)
        assertEquals(1, count("workout_exercise"))
    }

    @Test
    fun `an empty, deleted or missing playlist can't start and changes nothing`() = test {
        database.playlistDao().insert(PlaylistEntity("legs", "Leg day"))
        database.playlistDao().insert(PlaylistEntity("old", "Old day", hiddenAt = 1))
        database.playlistDao().insert(
            PlaylistExerciseEntity("old-entry", "old", "bench", 0, 3, 8, null)
        )
        val pull = started()

        listOf("legs", "old", "nothing").forEach {
            assertEquals(StartResult.CannotStart, repository.start(it))
        }

        assertEquals(pull, open()!!.id)
        assertEquals(1, count("workout"))
    }

    @Test
    fun `a workout copies the playlist's order, plan and rest`() = test {
        database.playlistDao().insert(
            PlaylistExerciseEntity("second-entry", "pull", "pullup", 5, 4, null, null, 120)
        )
        database.playlistDao().insert(
            PlaylistExerciseEntity("third-entry", "pull", "row", 2, 2, 12, 20_000, 0)
        )

        val workout = started()

        val copied = workouts.exercises(workout)
        assertEquals(listOf("bench", "row", "pullup"), copied.map { it.exerciseId })
        assertEquals(listOf(0, 1, 2), copied.map { it.position })
        assertEquals(listOf(3, 2, 4), copied.map { it.plannedSets })
        assertEquals(listOf(8, 12, null), copied.map { it.plannedReps })
        assertEquals(listOf(40_000L, 20_000L, null), copied.map { it.plannedWeightGrams })
        assertEquals(listOf(null, 0, 120), copied.map { it.restSeconds })
    }

    @Test
    fun `editing the playlist leaves the workout and its pre-fill alone`() = test {
        val workout = started()
        val before = workouts.exercises(workout)

        database.playlistDao().savePlan("pull", "bench", 5, 5, 100_000)
        database.playlistDao().removeExercise("pull", "bench")

        assertEquals(before, workouts.exercises(workout))
        assertEquals(PreFill(40_000, 8), repository.preFill(workout, "bench"))
    }

    @Test
    fun `finish and start does both`() = test {
        val pull = started()
        repository.logSet(pull, "bench", 60_000, 10)

        val result = repository.finishAndStart(pull, "push") as StartResult.Started

        assertEquals(now.toEpochMilli(), workouts.get(pull)!!.finishedAt)
        assertEquals(600_000L, workouts.get(pull)!!.volumeGrams)
        assertEquals("second", next())
        assertEquals(result.workoutId, open()!!.id)
        assertEquals(listOf("bench"), workouts.exercises(result.workoutId).map { it.exerciseId })
        // Asking twice gives the same workout.
        assertEquals(result, repository.finishAndStart(pull, "push"))
    }

    @Test
    fun `finish and start that fails partway leaves the old one open`() = test {
        val pull = started()
        repository.logSet(pull, "bench", 60_000, 10)
        fail("INSERT ON workout_exercise")

        val failure = runCatching { repository.finishAndStart(pull, "push") }.exceptionOrNull()

        assertEquals(SQLiteException::class.java, failure?.javaClass)
        assertNull(workouts.get(pull)!!.finishedAt)
        assertEquals("first", next())
        assertEquals(1, count("workout"))
    }

    @Test
    fun `finish and start with nothing to start finishes nothing`() = test {
        database.playlistDao().insert(PlaylistEntity("legs", "Leg day"))
        val pull = started()
        repository.logSet(pull, "bench", 60_000, 10)

        assertEquals(StartResult.CannotStart, repository.finishAndStart(pull, "legs"))

        assertNull(workouts.get(pull)!!.finishedAt)
        assertEquals("first", next())
    }

    @Test
    fun `a stale workout ends at its last set`() = test {
        val workout = started()
        repository.logSet(workout, "bench", 60_000, 10)
        later(HOUR)
        repository.logSet(workout, "bench", 60_000, 10)
        val lastSetAt = now.toEpochMilli()
        later(12 * HOUR + 1)

        repository.finish(workout)

        assertEquals(lastSetAt, workouts.get(workout)!!.finishedAt)
    }

    @Test
    fun `a workout exactly 12 hours old ends now`() = test {
        val workout = started()
        repository.logSet(workout, "bench", 60_000, 10)
        later(12 * HOUR)

        repository.finish(workout)

        assertEquals(now.toEpochMilli(), workouts.get(workout)!!.finishedAt)
    }

    @Test
    fun `finish and start ends a stale workout at its last set`() = test {
        val pull = started()
        repository.logSet(pull, "bench", 60_000, 10)
        val lastSetAt = now.toEpochMilli()
        later()

        repository.finishAndStart(pull, "push")

        assertEquals(lastSetAt, workouts.get(pull)!!.finishedAt)
    }

    @Test
    fun `discarding takes the sets and leaves the rotation`() = test {
        val workout = started()
        repository.logSet(workout, "bench", 60_000, 10)

        repository.discard(workout)

        assertNull(open())
        assertEquals(0, count("workout"))
        assertEquals(0, count("logged_set"))
        assertEquals(0, count("workout_exercise"))
        assertEquals("first", next())
    }

    @Test
    fun `discarding if empty keeps a workout with sets`() = test {
        val workout = started()
        repository.logSet(workout, "bench", 60_000, 10)

        repository.discardIfEmpty(workout)
        assertEquals(workout, open()!!.id)

        repository.undoLastSet(workout)
        repository.discardIfEmpty(workout)
        assertNull(open())
        assertEquals(0, count("workout_exercise"))
    }

    @Test
    fun `a finished workout can't be discarded`() = test {
        val workout = started()
        repository.logSet(workout, "bench", 60_000, 10)
        repository.finish(workout)

        repository.discard(workout)
        repository.discardIfEmpty(workout)
        repository.discard("nothing")
        repository.discardIfEmpty("nothing")

        assertEquals(1, count("workout"))
        assertEquals(1, count("logged_set"))
    }

    @Test
    fun `the open workout is described as it goes`() = test {
        assertNull(open())
        val startedAt = now.toEpochMilli()
        val workout = started()
        val date = LocalDate.of(2026, 12, 26)
        assertEquals(OpenWorkout(workout, "Pull day", date, startedAt, 0), open())

        later(HOUR)
        repository.logSet(workout, "bench", 60_000, 10)
        // The last set logged, even with an earlier time than the one before.
        later(-60)
        repository.logSet(workout, "bench", 60_000, 9)

        assertEquals(OpenWorkout(workout, "Pull day", date, now.toEpochMilli(), 2), open())
    }

    @Test
    fun `the last finished workout is the one that started last`() = test {
        assertNull(repository.lastFinished.first())
        bench(50_000)
        bench(60_000, playlistId = "push")
        later()
        repository.logSet(started(), "bench", 99_000, 1)

        assertEquals(FinishedSummary("Push day", 600_000), repository.lastFinished.first())
    }
}
