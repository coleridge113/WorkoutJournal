package com.luna.workoutjournal.data

import androidx.sqlite.SQLiteException
import com.luna.workoutjournal.data.db.ExerciseEntity
import com.luna.workoutjournal.data.db.LoggedSetEntity
import com.luna.workoutjournal.data.db.PlaylistEntity
import com.luna.workoutjournal.data.db.PlaylistExerciseEntity
import com.luna.workoutjournal.data.db.SettingsEntity
import com.luna.workoutjournal.data.db.WorkoutEntity
import com.luna.workoutjournal.data.db.failWhen
import com.luna.workoutjournal.data.db.rows
import com.luna.workoutjournal.domain.FinishResult
import com.luna.workoutjournal.domain.HeatLevel
import com.luna.workoutjournal.domain.Loading
import com.luna.workoutjournal.domain.OpenWorkout
import com.luna.workoutjournal.domain.Plan
import com.luna.workoutjournal.domain.PreFill
import com.luna.workoutjournal.domain.Rating
import com.luna.workoutjournal.domain.SetValues
import com.luna.workoutjournal.domain.StartResult
import com.luna.workoutjournal.domain.Weight
import com.luna.workoutjournal.domain.WeightUnit
import com.luna.workoutjournal.domain.WorkoutDetail
import com.luna.workoutjournal.domain.WorkoutExercise
import com.luna.workoutjournal.domain.WorkoutSet
import com.luna.workoutjournal.domain.preFill
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutRepositoryTest : WorkoutRepositoryFixture() {
    @Test
    fun `last time is the latest start, not the last one saved`() = test {
        bench(55_000)
        later(-72 * HOUR)
        bench(50_000)
        later(96 * HOUR)
        val workout = started()

        assertEquals(PreFill(Weight(55_000), 10), preFill(workout, "bench"))
    }

    @Test
    fun `log, undo and finish`() = test {
        val workout = started()
        include(workout, "pullup")
        log(workout, "bench", 60_000, 10)
        log(workout, "pullup", 0, 8)
        log(workout, "bench", 60_000, 9)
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
        log(workout, "bench", 60_000, 10)
        later(-HOUR)
        log(workout, "bench", 60_000, 9)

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
        include(workout, "pullup")
        log(workout, "bench", 60_000, 10)
        log(workout, "pullup", 0, 8)
        log(workout, "bench", 60_000, 9)

        assertEquals(listOf(1, 2, 3), workouts.sets(workout).map { it.sequence })
        repository.undoLastSet(workout)
        log(workout, "pullup", 0, 7)
        assertEquals(listOf(1, 2, 3), workouts.sets(workout).map { it.sequence })
    }

    @Test
    fun `set numbers count per exercise`() = test {
        val workout = started()
        include(workout, "pullup")
        log(workout, "bench", 60_000, 10)
        log(workout, "pullup", 0, 8)
        log(workout, "bench", 60_000, 10)

        assertEquals(listOf(1, 1, 2), workouts.sets(workout).map { it.setNumber })
    }

    @Test
    fun `a later change of body weight leaves old volume alone`() = test {
        val workout = started()
        include(workout, "pullup")
        log(workout, "pullup", 0, 10)
        database.settingsDao().save(SettingsEntity(bodyWeightGrams = 80_000))

        val result = repository.finish(workout) as FinishResult.Finished

        assertEquals(700_000L, result.volumeGrams)
    }

    @Test
    fun `a finish that fails partway changes nothing`() = test {
        val workout = started()
        log(workout, "bench", 60_000, 10)
        fail("UPDATE ON settings")

        val failure = runCatching { repository.finish(workout) }.exceptionOrNull()

        assertEquals(SQLiteException::class.java, failure?.javaClass)
        val saved = workouts.get(workout)!!
        assertNull(saved.finishedAt)
        assertNull(saved.volumeGrams)
        assertNull(saved.level)
        assertEquals("first", next())
    }

    @Test
    fun `finishing what was made next moves to the place after it`() = test {
        val playlists = RoomPlaylistRepository(database, ExerciseSeeder(database) { "" }) { now }
        playlists.addToRotation("pull")
        playlists.makeNext("second")
        val workout = started("push")
        log(workout, "bench", 60_000, 10)

        repository.finish(workout)

        val places = playlists.rotation.first()
        assertEquals("pull", places.single { it.isNext }.playlistId)
        assertEquals(places.last().itemId, next())
    }

    @Test
    fun `finishing twice moves the rotation once`() = test {
        val workout = started()
        log(workout, "bench", 60_000, 10)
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
        log(workout, "bench", 60_000, 10)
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
        include("open", "bench")

        assertEquals(PreFill(Weight(50_000), 10), preFill("open", "bench"))
        log("open", "bench", 50_000, 10)
        val result = repository.finish("open") as FinishResult.Finished
        assertNull(result.rating.usualGrams)
    }

    @Test
    fun `last time comes from any playlist`() = test {
        bench(50_000)
        bench(55_000, playlistId = "push")
        later()
        val workout = started()

        assertEquals(PreFill(Weight(55_000), 10), preFill(workout, "bench"))
    }

    @Test
    fun `an exercise never logged uses the plan, then today's weight`() = test {
        val workout = started()

        assertEquals(PreFill(Weight(40_000), 8), preFill(workout, "bench"))
        log(workout, "bench", 45_000, 7)
        assertEquals(PreFill(Weight(45_000), 8), preFill(workout, "bench"))
        assertEquals(PreFill(), preFill(workout, "pullup"))
    }

    @Test
    fun `refuses a set it can't count`() = test {
        val workout = started()
        include(workout, "pullup")
        include(workout, "row")

        assertRefused { repository.logSet(workout, "row", 1, Weight(0), 8) }
        assertRefused { repository.logSet(workout, "bench", 1, Weight(60_000), 0) }
        assertRefused { repository.logSet(workout, "bench", 1, Weight(-1), 8) }
        assertRefused { repository.logSet(workout, "nothing", 1, Weight(0), 8) }
        assertRefused { repository.logSet("nothing", "bench", 1, Weight(0), 8) }
        database.settingsDao().save(SettingsEntity())
        assertRefused { repository.logSet(workout, "pullup", 1, Weight(0), 8) }
        assertEquals(emptyList<LoggedSetEntity>(), workouts.sets(workout))
    }

    @Test
    fun `refuses a set of an exercise not in today's list`() = test {
        val workout = started()

        assertRefused { repository.logSet(workout, "pullup", 1, Weight(0), 8) }

        assertEquals(emptyList<LoggedSetEntity>(), workouts.sets(workout))
    }

    @Test
    fun `a loaded lift needs no body weight`() = test {
        database.settingsDao().save(SettingsEntity())
        val workout = started()

        log(workout, "bench", 60_000, 10)

        assertEquals(listOf(0L), workouts.sets(workout).map { it.bodyWeightGrams })
    }

    @Test
    fun `a finished workout takes no more sets and loses none`() = test {
        val workout = started()
        log(workout, "bench", 60_000, 10)
        repository.finish(workout)

        assertRefused { log(workout, "bench", 60_000, 10) }
        assertRefused { repository.undoLastSet(workout) }
        assertEquals(1, workouts.sets(workout).size)
        assertNotEquals(workout, started())
    }

    @Test
    fun `starting opens one workout, and starting it again resumes it`() = test {
        val first = started()
        log(first, "bench", 60_000, 10)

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
        log(pull, "bench", 60_000, 10)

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

        database.playlistDao().savePlan("pull", "bench", 5, 5, 100_000, 45)
        database.playlistDao().removeExercise("pull", "bench")

        assertEquals(before, workouts.exercises(workout))
        assertEquals(PreFill(Weight(40_000), 8), preFill(workout, "bench"))
    }

    @Test
    fun `finish and start does both`() = test {
        val pull = started()
        log(pull, "bench", 60_000, 10)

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
        log(pull, "bench", 60_000, 10)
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
        log(pull, "bench", 60_000, 10)

        assertEquals(StartResult.CannotStart, repository.finishAndStart(pull, "legs"))

        assertNull(workouts.get(pull)!!.finishedAt)
        assertEquals("first", next())
    }

    @Test
    fun `a stale workout ends at its last set`() = test {
        val workout = started()
        log(workout, "bench", 60_000, 10)
        later(HOUR)
        log(workout, "bench", 60_000, 10)
        val lastSetAt = now.toEpochMilli()
        later(12 * HOUR + 1)

        repository.finish(workout)

        assertEquals(lastSetAt, workouts.get(workout)!!.finishedAt)
    }

    @Test
    fun `a workout exactly 12 hours old ends now`() = test {
        val workout = started()
        log(workout, "bench", 60_000, 10)
        later(12 * HOUR)

        repository.finish(workout)

        assertEquals(now.toEpochMilli(), workouts.get(workout)!!.finishedAt)
    }

    @Test
    fun `finish and start ends a stale workout at its last set`() = test {
        val pull = started()
        log(pull, "bench", 60_000, 10)
        val lastSetAt = now.toEpochMilli()
        later()

        repository.finishAndStart(pull, "push")

        assertEquals(lastSetAt, workouts.get(pull)!!.finishedAt)
    }

    @Test
    fun `discarding takes the sets and leaves the rotation`() = test {
        val workout = started()
        log(workout, "bench", 60_000, 10)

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
        log(workout, "bench", 60_000, 10)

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
        log(workout, "bench", 60_000, 10)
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
        log(workout, "bench", 60_000, 10)
        // The last set logged, even with an earlier time than the one before.
        later(-60)
        log(workout, "bench", 60_000, 9)

        assertEquals(OpenWorkout(workout, "Pull day", date, now.toEpochMilli(), 2), open())
    }

    @Test
    fun `the same set number twice saves one`() = test {
        val workout = started()

        assertTrue(repository.logSet(workout, "bench", 1, Weight(60_000), 10))
        assertFalse(repository.logSet(workout, "bench", 1, Weight(60_000), 10))
        assertFalse(repository.logSet(workout, "bench", 3, Weight(60_000), 10))

        assertEquals(listOf(1), workouts.sets(workout).map { it.setNumber })
    }

    @Test
    fun `a workout is described with its list, today and last time`() = test {
        bench(50_000)
        bench(55_000, playlistId = "push")
        later()
        database.playlistDao().insert(
            PlaylistExerciseEntity("second-entry", "pull", "pullup", 1, 4, null, null, 120)
        )
        val workout = started()
        log(workout, "bench", 60_000, 8)

        val set = workouts.sets(workout).single()
        assertEquals(
            WorkoutDetail(
                id = workout,
                playlistName = "Pull day",
                date = LocalDate.of(2026, 12, 29),
                lastActivity = set.loggedAt,
                bodyWeightGrams = 70_000,
                earlierVolumes = listOf(500_000),
                exercises =
                    listOf(
                        WorkoutExercise(
                            exerciseId = "bench",
                            name = "Bench",
                            sharePercent = 0,
                            plan = Plan(3, 8, 40_000),
                            restSeconds = 90,
                            sets =
                                listOf(
                                    WorkoutSet(
                                        set.id,
                                        1,
                                        Weight(60_000),
                                        8,
                                        70_000,
                                        0,
                                        now.toEpochMilli(),
                                        1
                                    )
                                ),
                            lastTimeSets = listOf(SetValues(1, Weight(55_000), 10, 0)),
                            lastTimePlan = Plan(3, 10),
                            loading = Loading(isBarbell = true)
                        ),
                        WorkoutExercise(
                            exerciseId = "pullup",
                            name = "Pull-up",
                            sharePercent = 100,
                            plan = Plan(4, null, null, 120),
                            restSeconds = 120,
                            sets = emptyList(),
                            lastTimeSets = emptyList()
                        )
                    )
            ),
            detail(workout)
        )
        assertEquals(480_000L, detail(workout)!!.volumeGrams)
    }

    @Test
    fun `the description follows changes and ends with the workout`() = test {
        val workout = started()
        val seen = Channel<WorkoutDetail?>(Channel.UNLIMITED)
        val collecting = launch { repository.workout(workout).collect { seen.send(it) } }

        val empty = seen.receive()!!
        assertNull(empty.volumeGrams)
        // With no sets, the workout was last touched when it started.
        assertEquals(now.toEpochMilli(), empty.lastActivity)
        log(workout, "bench", 60_000, 10)
        assertEquals(600_000L, seen.receive()!!.volumeGrams)
        repository.setBodyWeight(80_000)
        assertEquals(80_000L, seen.receive()!!.bodyWeightGrams)
        repository.finish(workout)
        assertNull(seen.receive())

        collecting.cancel()
        assertNull(detail("nothing"))
    }

    @Test
    fun `a correction changes the weight and reps only`() = test {
        val workout = started()
        include(workout, "pullup")
        log(workout, "pullup", 0, 10)
        log(workout, "bench", 60_000, 10)
        val before = workouts.sets(workout)
        later(HOUR)
        database.exerciseDao().setShare("pullup", 50)

        repository.correctSet(before.first().id, Weight(5_000), 8)

        assertEquals(
            listOf(before.first().copy(weightGrams = 5_000, reps = 8), before.last()),
            workouts.sets(workout)
        )
        assertEquals(600_000L + 600_000L, detail(workout)!!.volumeGrams)
    }

    @Test
    fun `refuses a correction it can't count or of a finished workout`() = test {
        val workout = started()
        log(workout, "bench", 60_000, 10)
        val before = workouts.sets(workout)
        val id = before.single().id

        assertRefused { repository.correctSet(id, Weight(60_000), 0) }
        assertRefused { repository.correctSet(id, Weight(-1), 8) }
        assertRefused { repository.correctSet("nothing", Weight(60_000), 8) }
        repository.finish(workout)
        assertRefused { repository.correctSet(id, Weight(50_000), 8) }

        assertEquals(before, workouts.sets(workout))
    }

    @Test
    fun `body weight counts for the open workout and no finished one`() = test {
        val finished = started()
        include(finished, "pullup")
        log(finished, "pullup", 0, 10)
        repository.finish(finished)
        later()
        database.settingsDao().save(
            SettingsEntity(
                bodyWeightGrams = 70_000,
                defaultRestSeconds = 60,
                unit = WeightUnit.LBS,
                nextRotationItemId = "second"
            )
        )
        val open = started()
        include(open, "pullup")
        log(open, "pullup", 0, 10)
        log(open, "bench", 60_000, 10)

        repository.setBodyWeight(80_000)

        assertEquals(listOf(80_000L, 80_000L), workouts.sets(open).map { it.bodyWeightGrams })
        assertEquals(800_000L + 600_000L, detail(open)!!.volumeGrams)
        assertEquals(listOf(70_000L), workouts.sets(finished).map { it.bodyWeightGrams })
        assertEquals(700_000L, workouts.get(finished)!!.volumeGrams)
        assertEquals(
            SettingsEntity(
                bodyWeightGrams = 80_000,
                defaultRestSeconds = 60,
                unit = WeightUnit.LBS,
                nextRotationItemId = "second"
            ),
            database.settingsDao().get()
        )
    }

    @Test
    fun `body weight is saved with no settings yet`() = runTest {
        repository.setBodyWeight(20_000)

        assertEquals(SettingsEntity(bodyWeightGrams = 20_000), database.settingsDao().get())
    }

    @Test
    fun `refuses a body weight outside 20 to 300 kg`() = test {
        assertRefused { repository.setBodyWeight(19_999) }
        assertRefused { repository.setBodyWeight(300_001) }
        repository.setBodyWeight(300_000)

        assertEquals(300_000L, database.settingsDao().get()!!.bodyWeightGrams)
    }

    @Test
    fun `a body weight that fails partway changes nothing`() = test {
        val workout = started()
        log(workout, "bench", 60_000, 10)
        fail("UPDATE ON logged_set")

        val failure = runCatching { repository.setBodyWeight(80_000) }.exceptionOrNull()

        assertEquals(SQLiteException::class.java, failure?.javaClass)
        assertEquals(70_000L, database.settingsDao().get()!!.bodyWeightGrams)
    }

    @Test
    fun `warm-ups are read apart from the working sets`() = test {
        val id = started()
        add(id, "bench", 20_000, 10, warmUp = true)

        val warmedUp = detail(id)!!
        assertEquals(1, warmedUp.loggedCount)
        assertNull(warmedUp.volumeGrams)

        add(id, "bench", 40_000, 10)
        later(60)
        add(id, "bench", 30_000, 5, warmUp = true)

        val detail = detail(id)!!
        val bench = detail.exercises.single()
        assertEquals(listOf(40_000L), bench.sets.map { it.weight.grams })
        assertEquals(
            listOf(1 to 20_000L, 2 to 30_000L),
            bench.warmUps.map { it.setNumber to it.weight.grams }
        )
        assertEquals(3, detail.loggedCount)
        assertEquals(400_000L, detail.volumeGrams)
        assertEquals(now.toEpochMilli(), detail.lastActivity)
    }

    private suspend fun warmUp(workout: String, number: Int, weightGrams: Long = 20_000) =
        repository.logSet(workout, "bench", number, Weight(weightGrams), 10, warmUp = true)

    /** An unfinished pull day with a warm-up and nothing else. */
    private suspend fun warmedUp(): String {
        val id = started()
        assertTrue(warmUp(id, 1))
        return id
    }

    private suspend fun logged(workout: String) =
        workouts.sets(workout).map { it.isWarmUp to it.setNumber }

    @Test
    fun `each kind is numbered apart, in one order of logging`() = test {
        val id = warmedUp()

        assertTrue(repository.logSet(id, "bench", 1, Weight(40_000), 8))
        assertTrue(warmUp(id, 2))
        assertTrue(repository.logSet(id, "bench", 2, Weight(40_000), 8))

        assertEquals(listOf(true to 1, false to 1, true to 2, false to 2), logged(id))
        assertEquals(listOf(1, 2, 3, 4), workouts.sets(id).map { it.sequence })
    }

    @Test
    fun `the same number of either kind twice saves one`() = test {
        val id = warmedUp()

        assertFalse(warmUp(id, 1))
        assertFalse(warmUp(id, 3))
        assertTrue(repository.logSet(id, "bench", 1, Weight(40_000), 8))
        assertFalse(repository.logSet(id, "bench", 1, Weight(40_000), 8))

        assertEquals(listOf(true to 1, false to 1), logged(id))
    }

    @Test
    fun `undo takes the last logged, of either kind`() = test {
        val id = warmedUp()
        log(id, "bench", 40_000, 8)
        assertTrue(warmUp(id, 2))

        repository.undoLastSet(id)
        assertEquals(listOf(true to 1, false to 1), logged(id))
        repository.undoLastSet(id)
        assertEquals(listOf(true to 1), logged(id))
    }

    @Test
    fun `a warm-up logged last is when the workout ends if left for hours`() = test {
        val id = started()
        log(id, "bench", 40_000, 8)
        later(HOUR)
        assertTrue(warmUp(id, 1))
        val last = now.toEpochMilli()
        later()

        repository.finish(id)

        assertEquals(last, workouts.get(id)!!.finishedAt)
    }

    @Test
    fun `finishing with only warm-ups changes nothing`() = test {
        val id = warmedUp()
        val before = database.rows()

        assertEquals(FinishResult.OnlyWarmUps, repository.finish(id))

        assertEquals(before, database.rows())
    }

    @Test
    fun `finish and start with only warm-ups open changes nothing and says so`() = test {
        val id = warmedUp()
        val before = database.rows()

        assertEquals(
            StartResult.OtherOpen(id, "Pull day", canFinish = false),
            repository.finishAndStart(id, "push")
        )

        assertEquals(before, database.rows())
    }

    @Test
    fun `only warm-ups count as a workout when starting or leaving`() = test {
        val id = warmedUp()
        later()
        val before = database.rows()

        assertEquals(StartResult.Started(id), repository.start("pull"))
        assertEquals(
            StartResult.OtherOpen(id, "Pull day", canFinish = false),
            repository.start("push")
        )
        repository.discardIfEmpty(id)

        assertEquals(before, database.rows())
    }

    @Test
    fun `discard and start drops the warm-ups and starts the other`() = test {
        val id = warmedUp()

        val result = repository.discardAndStart(id, "push") as StartResult.Started

        assertNull(workouts.get(id))
        assertEquals("push", workouts.get(result.workoutId)!!.playlistId)
        assertEquals(0, count("logged_set"))
        assertEquals("first", next())
    }

    @Test
    fun `discard and start deletes nothing if the playlist can't start`() = test {
        val id = warmedUp()
        database.playlistDao().hide("push", 1)
        val before = database.rows()

        assertEquals(StartResult.CannotStart, repository.discardAndStart(id, "push"))

        assertEquals(before, database.rows())
    }

    @Test
    fun `discard and start keeps a workout that has a working set by now`() = test {
        val id = warmedUp()
        log(id, "bench", 40_000, 8)
        val before = database.rows()

        assertEquals(
            StartResult.OtherOpen(id, "Pull day"),
            repository.discardAndStart(id, "push")
        )

        assertEquals(before, database.rows())
    }

    @Test
    fun `discard and start that fails partway keeps the warm-ups`() = test {
        val id = warmedUp()
        val before = database.rows()
        fail("INSERT ON workout")

        val failure = runCatching { repository.discardAndStart(id, "push") }.exceptionOrNull()

        assertEquals(SQLiteException::class.java, failure?.javaClass)
        assertEquals(before, database.rows())
    }

    private suspend fun benchIn(workout: String) =
        detail(workout)!!.exercises.first { it.exerciseId == "bench" }

    /** A finished pull day where bench is listed but only pull-ups are logged. */
    private suspend fun benchSkipped() {
        later()
        val id = started()
        include(id, "pullup")
        log(id, "pullup", 0, 8)
        repository.finish(id)
    }

    @Test
    fun `last time's plan is from the workout its sets are from`() = test {
        bench(40_000)
        bench(50_000, playlistId = "push")
        later()
        val workout = started()

        val bench = benchIn(workout)

        assertEquals(Plan(3, 10), bench.lastTimePlan)
        assertEquals(listOf(SetValues(1, Weight(50_000), 10, 0)), bench.lastTimeSets)
        database.playlistDao().savePlan("push", "bench", 5, 5, 100_000, 45)
        assertEquals(Plan(3, 10), benchIn(workout).lastTimePlan)
    }

    @Test
    fun `a missed session leaves no plan until the exercise is logged again`() = test {
        bench(40_000)
        benchSkipped()
        later()
        val workout = started()

        val bench = benchIn(workout)

        assertNull(bench.lastTimePlan)
        assertEquals(listOf(SetValues(1, Weight(40_000), 10, 0)), bench.lastTimeSets)
        log(workout, "bench", 40_000, 10)
        repository.finish(workout)
        later()
        assertEquals(Plan(3, 8, 40_000), benchIn(started()).lastTimePlan)
    }

    @Test
    fun `a workout without the exercise in its list is not a missed session`() = test {
        bench(40_000)
        later()
        val without = started()
        include(without, "pullup")
        repository.removeExercise(without, "bench")
        log(without, "pullup", 0, 8)
        repository.finish(without)
        later()

        assertEquals(Plan(3, 8, 40_000), benchIn(started()).lastTimePlan)
    }

    @Test
    fun `the open workout is never last time`() = test {
        val first = started()
        log(first, "bench", 40_000, 10)
        assertNull(benchIn(first).lastTimePlan)
        repository.finish(first)
        later()
        val workout = started()
        log(workout, "bench", 60_000, 5)

        assertEquals(Plan(3, 8, 40_000), benchIn(workout).lastTimePlan)
    }

    @Test
    fun `swapped out after one set, the cut plan is last time's`() = test {
        val first = started()
        log(first, "bench", 40_000, 10)
        assertTrue(repository.swapExercise(first, "bench", "pullup", emptyMap()))
        log(first, "pullup", 0, 8)
        repository.finish(first)
        later()

        assertEquals(Plan(1, 8, 40_000), benchIn(started()).lastTimePlan)
    }

    @Test
    fun `swapped out after only a warm-up is not a missed session`() = test {
        bench(40_000)
        later()
        val swapped = started()
        add(swapped, "bench", 20_000, 10, warmUp = true)
        assertTrue(repository.swapExercise(swapped, "bench", "pullup", emptyMap()))
        log(swapped, "pullup", 0, 8)
        repository.finish(swapped)
        later()

        assertEquals(Plan(3, 8, 40_000), benchIn(started()).lastTimePlan)
    }

    private val exercises =
        RoomExerciseRepository(database, ExerciseSeeder(database) { "[]" }) { now }

    private val past = RoomPastWorkoutRepository(database, { now }, { zone })

    /** An exercise of your own, in pull day after the bench press. */
    private suspend fun ownCurl() {
        database.exerciseDao().insert(
            ExerciseEntity("curl", "Curl", "biceps", "other", 0, isCustom = true)
        )
        database.playlistDao().insert(
            PlaylistExerciseEntity("curl-entry", "pull", "curl", 1, 3, 8, null)
        )
    }

    private suspend fun history() = database.rows().filter {
        it.startsWith("workout ") ||
            it.startsWith("workout_exercise ") ||
            it.startsWith("logged_set ")
    }

    @Test
    fun `deleting an exercise takes no history`() = test {
        ownCurl()
        val done = started()
        log(done, "curl", 20_000, 10)
        repository.finish(done)
        later()
        log(started(), "curl", 22_500, 8)
        val before = history()

        exercises.deleteOwn("curl")

        assertEquals(before, history())
    }

    @Test
    fun `an unfinished workout still works with a deleted exercise`() = test {
        ownCurl()
        val workout = started()
        exercises.deleteOwn("curl")

        assertEquals("Curl", detail(workout)!!.exercises.last().name)
        assertTrue(repository.logSet(workout, "curl", 1, Weight(10_000), 8, warmUp = true))
        log(workout, "curl", 20_000, 10)
        repository.correctSet(workouts.sets(workout).last().id, Weight(22_500), 9)
        assertEquals(22_500L, workouts.sets(workout).last().weightGrams)
        log(workout, "curl", 22_500, 8)
        repository.undoLastSet(workout)
        log(workout, "curl", 22_500, 7)
        exercises.setNote("curl", "Seat 4")
        assertEquals("Seat 4", detail(workout)!!.exercises.last().note)
        log(workout, "bench", 40_000, 10)
        repository.finish(workout)

        assertNull(open())
        assertEquals(listOf("bench", "curl"), list(workout))
        assertEquals(4, workouts.sets(workout).size)
    }

    @Test
    fun `a deleted exercise can be swapped out or removed`() = test {
        ownCurl()
        val workout = started()
        exercises.deleteOwn("curl")
        log(workout, "curl", 20_000, 10)

        assertTrue(repository.swapExercise(workout, "curl", "pullup", emptyMap()))
        assertEquals(listOf("bench", "curl", "pullup"), list(workout))
        repository.undoLastSet(workout)
        assertTrue(repository.removeExercise(workout, "curl"))
        assertEquals(listOf("bench", "pullup"), list(workout))
        repository.addExercises(workout, listOf("curl"), emptyMap())
        assertEquals(listOf("bench", "pullup"), list(workout))
    }

    @Test
    fun `a workout with a deleted exercise can be discarded`() = test {
        ownCurl()
        val workout = started()
        log(workout, "curl", 20_000, 10)
        exercises.deleteOwn("curl")

        repository.discard(workout)

        assertNull(open())
        assertEquals(0, count("logged_set"))
    }

    @Test
    fun `a finished workout with a deleted exercise still takes changes`() = test {
        ownCurl()
        val workout = started()
        log(workout, "curl", 20_000, 10)
        repository.finish(workout)
        exercises.deleteOwn("curl")

        assertTrue(past.addSet(workout, "curl", 2, Weight(20_000), 8, 40))
        val set = workouts.sets(workout).last()
        assertTrue(past.correctSet(set.id, Weight(22_500), 8, false))
        past.removeSet(set.id)

        assertEquals(listOf(20_000L), workouts.sets(workout).map { it.weightGrams })
        assertEquals("Curl", past.workout(workout).first()!!.exercises.last().name)
    }

    @Test
    fun `a deleted name can be used again, with no last time`() = test {
        ownCurl()
        val workout = started()
        log(workout, "curl", 20_000, 10)
        repository.finish(workout)
        exercises.deleteOwn("curl")

        val created = exercises.createOwn("Curl", "biceps", 0) as CreateResult.Created
        later()
        val next = started("push")
        assertTrue(repository.addExercises(next, listOf(created.id), emptyMap()))

        assertEquals(emptyList<SetValues>(), detail(next)!!.exercises.last().lastTimeSets)
    }

    @Test
    fun `a playlist left empty by deleting resumes its workout and starts no other`() = test {
        ownCurl()
        database.playlistDao().removeExercise("pull", "bench")
        val workout = started()

        exercises.deleteOwn("curl")

        assertEquals(StartResult.Started(workout), repository.start("pull"))
        log(workout, "curl", 20_000, 10)
        repository.finish(workout)
        assertNull(open())
        assertEquals(StartResult.CannotStart, repository.start("pull"))
    }

    /** 20 kg and 45 lb. */
    private val both = Weight(40_412, 20_412)

    private suspend fun parts(workout: String) =
        workouts.sets(workout).map { it.weightGrams to it.lbPartGrams }

    @Test
    fun `a set is logged with both parts, and is last time's and today's with them`() = test {
        val first = started()
        assertTrue(repository.logSet(first, "bench", 1, both, 10))

        assertEquals(listOf(40_412L to 20_412L), parts(first))
        assertEquals(both, detail(first)!!.exercises.single().sets.single().weight)
        repository.finish(first)
        later()
        val second = started()
        assertEquals(both, detail(second)!!.exercises.single().lastTimeSets.single().weight)
        assertEquals(both, preFill(second, "bench").weight)
    }

    @Test
    fun `a correction of an open set replaces both parts`() = test {
        val workout = started()
        assertTrue(repository.logSet(workout, "bench", 1, both, 10))
        val id = workouts.sets(workout).single().id

        repository.correctSet(id, Weight(50_000), 10)
        assertEquals(listOf(50_000L to null), parts(workout))
        repository.correctSet(id, both, 10)
        assertEquals(listOf(40_412L to 20_412L), parts(workout))
        repository.correctSet(id, Weight(45_000, 25_000), 10)
        assertEquals(listOf(45_000L to 25_000L), parts(workout))
    }

    @Test
    fun `an lb part outside its total is refused`() = test {
        val workout = started()
        assertRefused { repository.logSet(workout, "bench", 1, Weight(40_000, 40_001), 10) }
        assertRefused { repository.logSet(workout, "bench", 1, Weight(40_000, -1), 10) }
        assertTrue(repository.logSet(workout, "bench", 1, Weight(40_000, 40_000), 10))
        val id = workouts.sets(workout).single().id

        assertRefused { repository.correctSet(id, Weight(30_000, 40_000), 10) }

        assertEquals(listOf(40_000L to 40_000L), parts(workout))
    }

    @Test
    fun `a saved part that doesn't fit its total isn't read`() = test {
        val workout = started()
        assertTrue(repository.logSet(workout, "bench", 1, both, 10))
        workouts.correctOpenSet(workouts.sets(workout).single().id, 40_000, 50_000, 10)

        assertEquals(Weight(40_000), detail(workout)!!.exercises.single().sets.single().weight)
    }

    @Test
    fun `a log or correction that can't save the lb part leaves every row as it was`() = test {
        val workout = started()
        assertTrue(repository.logSet(workout, "bench", 1, both, 10))
        val id = workouts.sets(workout).single().id
        database.failWhen("INSERT ON logged_set", "NEW.lbPartGrams IS NOT NULL", "no_insert")
        database.failWhen(
            "UPDATE OF lbPartGrams ON logged_set",
            "NEW.lbPartGrams IS NOT NULL",
            "no_update"
        )
        val rows = database.rows()

        assertTrue(runCatching { repository.logSet(workout, "bench", 2, both, 10) }.isFailure)
        assertTrue(runCatching { repository.correctSet(id, Weight(50_000, 0), 8) }.isFailure)

        assertEquals(rows, database.rows())
    }
}
