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
import com.luna.workoutjournal.domain.HeatLevel
import com.luna.workoutjournal.domain.PreFill
import com.luna.workoutjournal.domain.Rating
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

    /** A finished workout with one bench set, a day after the one before. */
    private suspend fun bench(weightGrams: Long, playlistId: String = "pull"): FinishResult {
        later()
        val workout = repository.start(playlistId)
        repository.logSet(workout.id, "bench", weightGrams, 10)
        return repository.finish(workout.id)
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
        val workout = repository.start("pull")

        assertEquals(PreFill(55_000, 10), repository.preFill(workout.id, "bench"))
    }

    private suspend fun next() = database.settingsDao().get()?.nextRotationItemId

    private suspend fun assertRefused(block: suspend () -> Unit) {
        val failure = runCatching { block() }.exceptionOrNull()
        assertEquals(IllegalArgumentException::class.java, failure?.javaClass)
    }

    @Test
    fun `log, undo and finish`() = test {
        val workout = repository.start("pull")
        repository.logSet(workout.id, "bench", 60_000, 10)
        repository.logSet(workout.id, "pullup", 0, 8)
        repository.logSet(workout.id, "bench", 60_000, 9)
        repository.undoLastSet(workout.id)

        val result = repository.finish(workout.id)

        val volume = 600_000L + 560_000L
        assertEquals(FinishResult.Finished(volume, Rating(null, HeatLevel.THREE)), result)
        assertEquals(listOf("bench", "pullup"), workouts.sets(workout.id).map { it.exerciseId })
        val saved = workouts.get(workout.id)!!
        assertEquals(volume, saved.volumeGrams)
        assertEquals(HeatLevel.THREE, saved.level)
        assertEquals(now.toEpochMilli(), saved.finishedAt)
        assertEquals("second", next())
    }

    @Test
    fun `undo takes the last set logged even if the clock went back`() = test {
        val workout = repository.start("pull")
        repository.logSet(workout.id, "bench", 60_000, 10)
        later(-HOUR)
        repository.logSet(workout.id, "bench", 60_000, 9)

        repository.undoLastSet(workout.id)

        assertEquals(listOf(10), workouts.sets(workout.id).map { it.reps })
    }

    @Test
    fun `undo follows the sequence, not the row or the time`() = test {
        val workout = repository.start("pull")
        // The row added first and timed latest is not the last one logged.
        workouts.insert(
            LoggedSetEntity("second", workout.id, "bench", 2, 60_000, 9, 0, 0, 2_000, 2)
        )
        workouts.insert(
            LoggedSetEntity("first", workout.id, "bench", 1, 60_000, 10, 0, 0, 1_000, 1)
        )

        assertEquals(listOf("first", "second"), workouts.sets(workout.id).map { it.id })
        repository.undoLastSet(workout.id)

        assertEquals(listOf("first"), workouts.sets(workout.id).map { it.id })
    }

    @Test
    fun `a set is numbered after the highest in its workout`() = test {
        bench(50_000)
        val workout = repository.start("pull")
        repository.logSet(workout.id, "bench", 60_000, 10)
        repository.logSet(workout.id, "pullup", 0, 8)
        repository.logSet(workout.id, "bench", 60_000, 9)

        assertEquals(listOf(1, 2, 3), workouts.sets(workout.id).map { it.sequence })
        repository.undoLastSet(workout.id)
        repository.logSet(workout.id, "pullup", 0, 7)
        assertEquals(listOf(1, 2, 3), workouts.sets(workout.id).map { it.sequence })
    }

    @Test
    fun `set numbers count per exercise`() = test {
        val workout = repository.start("pull")
        repository.logSet(workout.id, "bench", 60_000, 10)
        repository.logSet(workout.id, "pullup", 0, 8)
        repository.logSet(workout.id, "bench", 60_000, 10)

        assertEquals(listOf(1, 1, 2), workouts.sets(workout.id).map { it.setNumber })
    }

    @Test
    fun `a later change of body weight leaves old volume alone`() = test {
        val workout = repository.start("pull")
        repository.logSet(workout.id, "pullup", 0, 10)
        database.settingsDao().save(SettingsEntity(bodyWeightGrams = 80_000))

        val result = repository.finish(workout.id) as FinishResult.Finished

        assertEquals(700_000L, result.volumeGrams)
    }

    @Test
    fun `two starts give one workout`() = test {
        val first = repository.start("pull")
        val second = repository.start("push")

        assertEquals(first, second)
        assertEquals(first, repository.openWorkout.first())
    }

    @Test
    fun `nothing is open after finishing`() = test {
        bench(60_000)

        assertNull(repository.openWorkout.first())
    }

    @Test
    fun `a finish that fails partway changes nothing`() = test {
        val workout = repository.start("pull")
        repository.logSet(workout.id, "bench", 60_000, 10)
        database.useWriterConnection {
            it.usePrepared(
                "CREATE TRIGGER fail BEFORE UPDATE ON settings " +
                    "BEGIN SELECT RAISE(ABORT, 'no'); END"
            ) { statement -> statement.step() }
        }

        val failure = runCatching { repository.finish(workout.id) }.exceptionOrNull()

        assertEquals(SQLiteException::class.java, failure?.javaClass)
        val saved = workouts.get(workout.id)!!
        assertNull(saved.finishedAt)
        assertNull(saved.volumeGrams)
        assertNull(saved.level)
        assertEquals("first", next())
    }

    @Test
    fun `finishing twice moves the rotation once`() = test {
        val workout = repository.start("pull")
        repository.logSet(workout.id, "bench", 60_000, 10)
        val first = repository.finish(workout.id)
        val finishedAt = workouts.get(workout.id)!!.finishedAt
        later()

        val second = repository.finish(workout.id)

        assertEquals(first, second)
        assertEquals(finishedAt, workouts.get(workout.id)!!.finishedAt)
        assertEquals("second", next())
    }

    @Test
    fun `finishing with no sets discards the workout`() = test {
        val workout = repository.start("pull")

        assertEquals(FinishResult.Discarded, repository.finish(workout.id))
        assertEquals(FinishResult.Discarded, repository.finish(workout.id))
        assertNull(workouts.get(workout.id))
        assertEquals("first", next())
    }

    @Test
    fun `the date is the local day the workout started`() = test {
        zone = ZoneId.of("Asia/Manila")
        now = Instant.parse("2026-12-26T15:30:00Z") // 23:30 in Manila
        val workout = repository.start("pull")
        repository.logSet(workout.id, "bench", 60_000, 10)
        later(HOUR)

        repository.finish(workout.id)

        assertEquals(LocalDate.of(2026, 12, 26), workouts.get(workout.id)!!.date)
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
        val workout = repository.start("pull")

        assertEquals(PreFill(55_000, 10), repository.preFill(workout.id, "bench"))
    }

    @Test
    fun `an exercise never logged uses the plan, then today's weight`() = test {
        val workout = repository.start("pull")

        assertEquals(PreFill(40_000, 8), repository.preFill(workout.id, "bench"))
        repository.logSet(workout.id, "bench", 45_000, 7)
        assertEquals(PreFill(45_000, 8), repository.preFill(workout.id, "bench"))
        assertEquals(PreFill(), repository.preFill(workout.id, "pullup"))
    }

    @Test
    fun `refuses a set it can't count`() = test {
        val workout = repository.start("pull")

        assertRefused { repository.logSet(workout.id, "row", 0, 8) }
        assertRefused { repository.logSet(workout.id, "bench", 60_000, 0) }
        assertRefused { repository.logSet(workout.id, "bench", -1, 8) }
        assertRefused { repository.logSet(workout.id, "nothing", 0, 8) }
        assertRefused { repository.logSet("nothing", "bench", 0, 8) }
        database.settingsDao().save(SettingsEntity())
        assertRefused { repository.logSet(workout.id, "pullup", 0, 8) }
        assertEquals(emptyList<LoggedSetEntity>(), workouts.sets(workout.id))
    }

    @Test
    fun `a loaded lift needs no body weight`() = test {
        database.settingsDao().save(SettingsEntity())
        val workout = repository.start("pull")

        repository.logSet(workout.id, "bench", 60_000, 10)

        assertEquals(listOf(0L), workouts.sets(workout.id).map { it.bodyWeightGrams })
    }

    @Test
    fun `a finished workout takes no more sets and loses none`() = test {
        val workout = repository.start("pull")
        repository.logSet(workout.id, "bench", 60_000, 10)
        repository.finish(workout.id)

        assertRefused { repository.logSet(workout.id, "bench", 60_000, 10) }
        assertRefused { repository.undoLastSet(workout.id) }
        assertEquals(1, workouts.sets(workout.id).size)
        assertNotEquals(workout.id, repository.start("pull").id)
    }
}
