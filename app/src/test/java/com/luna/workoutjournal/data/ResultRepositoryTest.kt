package com.luna.workoutjournal.data

import com.luna.workoutjournal.data.db.ExerciseEntity
import com.luna.workoutjournal.data.db.LoggedSetEntity
import com.luna.workoutjournal.data.db.PlaylistEntity
import com.luna.workoutjournal.data.db.PlaylistExerciseEntity
import com.luna.workoutjournal.data.db.SettingsEntity
import com.luna.workoutjournal.data.db.WorkoutEntity
import com.luna.workoutjournal.data.db.WorkoutExerciseEntity
import com.luna.workoutjournal.data.db.rows
import com.luna.workoutjournal.data.db.testDatabase
import com.luna.workoutjournal.domain.DraftSet
import com.luna.workoutjournal.domain.HeatLevel
import com.luna.workoutjournal.domain.LiftHistorySet
import com.luna.workoutjournal.domain.LiftTrend
import com.luna.workoutjournal.domain.MuscleDay
import com.luna.workoutjournal.domain.PlaylistWorkout
import com.luna.workoutjournal.domain.Rating
import com.luna.workoutjournal.domain.ResultExercise
import com.luna.workoutjournal.domain.SetValues
import com.luna.workoutjournal.domain.StartResult
import com.luna.workoutjournal.domain.Weight
import com.luna.workoutjournal.domain.both
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ResultRepositoryTest {
    private val database = testDatabase()
    private var now = Instant.parse("2026-12-10T10:00:00Z")
    private val logging = RoomWorkoutRepository(database, { now }, { ZoneOffset.UTC })
    private val repository = RoomResultRepository(database) { java.time.ZoneOffset.UTC }

    @After
    fun close() = database.close()

    /** Pull and push day, both with a bench press; pull has a row too. */
    private fun test(body: suspend () -> Unit) = runTest {
        database.exerciseDao().insert(ExerciseEntity("bench", "Bench", "chest", "barbell", 0))
        database.exerciseDao().insert(ExerciseEntity("row", "Row", "lats", "barbell", 0))
        database.exerciseDao().insert(ExerciseEntity("fly", "Fly", "chest", "cable", 0))
        database.playlistDao().insert(PlaylistEntity("pull", "Pull day"))
        database.playlistDao().insert(PlaylistEntity("push", "Push day"))
        database.playlistDao().insert(PlaylistExerciseEntity("a", "pull", "bench", 0, 3, 8, null))
        database.playlistDao().insert(PlaylistExerciseEntity("b", "pull", "row", 1, 3, 8, null))
        database.playlistDao().insert(PlaylistExerciseEntity("c", "push", "bench", 0, 3, 8, null))
        database.settingsDao().save(SettingsEntity())
        body()
    }

    private fun on(date: String) {
        now = Instant.parse("${date}T10:00:00Z")
    }

    private suspend fun start(playlistId: String = "pull") =
        (logging.start(playlistId) as StartResult.Started).workoutId

    /** A finished workout with one bench set of 10 reps. */
    private suspend fun bench(
        date: String,
        weightGrams: Long,
        playlistId: String = "pull"
    ): String {
        on(date)
        val id = start(playlistId)
        assertTrue(logging.logSet(id, "bench", 1, Weight(weightGrams), 10))
        logging.finish(id)
        return id
    }

    @Test
    fun `a result is compared with the other finished workouts of its playlist`() = test {
        bench("2026-12-01", 40_000)
        bench("2026-12-02", 90_000, "push")
        bench("2026-12-03", 50_000)
        val last = bench("2026-12-04", 45_000)

        val result = repository.result(last)!!

        assertEquals("Pull day", result.playlistName)
        assertEquals(LocalDate.parse("2026-12-04"), result.date)
        assertEquals(450_000L, result.volumeGrams)
        assertEquals(Rating(null, HeatLevel.THREE), result.rating)
        assertEquals(listOf(500_000L, 400_000L), result.earlierVolumes)
        assertEquals(500_000L, result.previousVolumeGrams)
        assertEquals(
            listOf(
                ResultExercise(
                    "bench",
                    "Bench",
                    listOf(SetValues(1, Weight(45_000), 10, 0)),
                    listOf(SetValues(1, Weight(50_000), 10, 0))
                ),
                ResultExercise("row", "Row", emptyList(), emptyList())
            ),
            result.exercises
        )
    }

    @Test
    fun `the first workout has nothing before it`() = test {
        bench("2026-12-01", 90_000, "push")
        val first = bench("2026-12-02", 40_000)

        val result = repository.result(first)!!

        assertEquals(emptyList<Long>(), result.earlierVolumes)
        assertNull(result.previousVolumeGrams)
        assertEquals(emptyList<SetValues>(), result.exercises.first().lastTimeSets)
    }

    @Test
    fun `a swapped-in exercise has no last time, and the previous one only its own`() = test {
        bench("2026-12-01", 40_000)
        on("2026-12-02")
        val id = start()
        assertTrue(logging.swapExercise(id, "bench", "fly", emptyMap()))
        assertTrue(logging.logSet(id, "fly", 1, Weight(10_000), 12))
        logging.finish(id)

        val result = repository.result(id)!!

        assertEquals(listOf("fly", "row"), result.exercises.map { it.exerciseId })
        assertEquals(emptyList<SetValues>(), result.exercises.first().lastTimeSets)
    }

    @Test
    fun `no result for an open or missing workout`() = test {
        val open = start()

        assertNull(repository.result(open))
        assertNull(repository.result("gone"))
    }

    @Test
    fun `an open workout is never counted`() = test {
        val first = bench("2026-12-01", 40_000)
        on("2026-12-02")
        val open = start()
        assertTrue(logging.logSet(open, "bench", 1, Weight(99_000), 10))

        assertEquals(emptyList<Long>(), repository.result(first)!!.earlierVolumes)
        assertEquals(1, repository.month(YearMonth.of(2026, 12)).first().size)
        assertEquals(1, repository.records.first().getValue("pull").recent.size)
    }

    @Test
    fun `a month holds its own days only`() = test {
        bench("2026-11-30", 40_000)
        val first = bench("2026-12-01", 40_000)
        val last = bench("2026-12-31", 40_000, "push")
        bench("2027-01-01", 40_000)
        database.playlistDao().hide("push", 1)

        val month = repository.month(YearMonth.of(2026, 12)).first()

        assertEquals(setOf(first, last), month.map { it.id }.toSet())
        // A deleted playlist's workouts stay.
        assertEquals("Push day", month.single { it.id == last }.playlistName)
    }

    @Test
    fun `a month gives each workout its saved usual`() = test {
        bench("2026-12-01", 40_000)
        bench("2026-12-02", 50_000)
        bench("2026-12-03", 60_000)
        bench("2026-12-04", 45_000)

        val month = repository.month(YearMonth.of(2026, 12)).first()

        assertEquals(listOf(null, null, null, 500_000L), month.map { it.usualGrams })
    }

    @Test
    fun `history is newest first and keeps a deleted playlist's workouts`() = test {
        val first = bench("2026-12-01", 40_000)
        val second = bench("2026-12-02", 50_000, "push")
        database.playlistDao().hide("push", 1)

        val history = repository.history.first()

        assertEquals(listOf(second, first), history.map { it.workout.id })
        assertEquals(listOf("push", "pull"), history.map { it.playlistId })
        assertEquals("Push day", history.first().workout.playlistName)
    }

    @Test
    fun `an open workout is in neither history nor lifts`() = test {
        val open = start()
        assertTrue(logging.logSet(open, "bench", 1, Weight(99_000), 10))

        assertEquals(emptyList<PlaylistWorkout>(), repository.history.first())
        assertEquals(emptyList<LiftTrend>(), repository.lifts.first())
    }

    @Test
    fun `a lift shows its latest five sessions`() = test {
        (1..6).forEach { bench("2026-12-0$it", it * 10_000L) }

        val lift = repository.lifts.first().single()

        assertEquals(listOf(20_000L, 30_000L, 40_000L, 50_000L, 60_000L), lift.values)
    }

    @Test
    fun `an exercise in two playlists is one lift, and one with no set is absent`() = test {
        bench("2026-12-01", 40_000)
        bench("2026-12-02", 50_000, "push")

        val lift = repository.lifts.first().single()

        assertEquals("Bench", lift.name)
        assertEquals(listOf(40_000L, 50_000L), lift.values)
    }

    @Test
    fun `finishing a workout updates history and lifts`() = test {
        bench("2026-12-01", 40_000)
        val history = repository.history
        val lifts = repository.lifts
        assertEquals(1, history.first().size)

        bench("2026-12-02", 50_000)

        assertEquals(2, history.first().size)
        assertEquals(10_000L, lifts.first().single().change)
    }

    @Test
    fun `records are by playlist and follow a finish`() = test {
        assertEquals(emptySet<String>(), repository.records.first().keys)

        bench("2026-12-01", 40_000)
        assertEquals(setOf("pull"), repository.records.first().keys)

        val second = bench("2026-12-02", 50_000)
        val record = repository.records.first().getValue("pull")
        assertEquals(2, record.recent.size)
        assertEquals(500_000L, record.bestGrams)
        assertEquals(second, record.recent.last().id)
        assertEquals(record, repository.record("pull").first())
        assertNull(repository.record("push").first())
    }

    @Test
    fun `the first date is the earliest finished workout's`() = test {
        val first = repository.firstDate
        assertNull(first.first())

        bench("2026-12-03", 40_000)
        bench("2026-11-20", 40_000, "push")
        assertEquals(LocalDate.parse("2026-11-20"), first.first())

        // A deleted playlist's workouts still count.
        database.playlistDao().hide("push", 1)
        assertEquals(LocalDate.parse("2026-11-20"), first.first())
    }

    @Test
    fun `an unfinished workout never counts in the first date`() = test {
        on("2026-12-01")
        val open = start()
        assertTrue(logging.logSet(open, "bench", 1, Weight(40_000), 10))

        assertNull(repository.firstDate.first())
    }

    /** A finished workout written straight to the database, so its id is known. */
    private suspend fun finished(id: String, date: String, weightGrams: Long) {
        val start = Instant.parse("${date}T10:00:00Z").toEpochMilli()
        val workouts = database.workoutDao()
        workouts.insert(
            WorkoutEntity(
                id = id,
                playlistId = "pull",
                date = LocalDate.parse(date),
                startedAt = start,
                finishedAt = start,
                volumeGrams = weightGrams * 10,
                level = HeatLevel.THREE
            )
        )
        workouts.insert(WorkoutExerciseEntity("$id entry", id, "bench", 0, 3))
        workouts.insert(
            LoggedSetEntity("$id set", id, "bench", 1, weightGrams, 10, 0, 0, start, 1)
        )
    }

    @Test
    fun `of two equal starts the higher id is the later, in every list`() = test {
        // Out of order, so that no list can come out right by how they were written.
        finished("b", "2026-12-01", 50_000)
        finished("a", "2026-12-01", 40_000)
        finished("c", "2026-12-01", 60_000)

        assertEquals(listOf("c", "b", "a"), repository.history.first().map { it.workout.id })
        val month = repository.month(YearMonth.of(2026, 12)).first()
        assertEquals(listOf("a", "b", "c"), month.map { it.id })
        val record = repository.records.first().getValue("pull")
        assertEquals(listOf("a", "b", "c"), record.recent.map { it.id })
        assertEquals(record, repository.record("pull").first())
        assertEquals(listOf(600_000L, 400_000L), repository.result("b")!!.earlierVolumes)
        assertEquals(
            listOf(600_000L, 500_000L, 400_000L),
            database.workoutDao().finishedVolumes("pull")
        )
        val last = database.workoutDao().lastTimeSets("bench")
        assertEquals(listOf(60_000L), last.map { it.weightGrams })
    }

    @Test
    fun `the lifts' five sessions keep the higher id of two equal starts`() = test {
        finished("a", "2026-12-01", 10_000)
        finished("b", "2026-12-01", 20_000)
        (2..5).forEach { finished("c$it", "2026-12-0$it", it * 10_000L + 10_000) }

        val lift = repository.lifts.first().single()

        assertEquals(listOf(20_000L, 30_000L, 40_000L, 50_000L, 60_000L), lift.values)
    }

    @Test
    fun `the lifts take the kind of the latest session's last set by number`() = test {
        finished("a", "2026-12-01", 10_000)
        finished("b", "2026-12-02", 20_000)
        // Written after set 1, but numbered before it: the set on body weight is not the last.
        database.workoutDao().insert(
            LoggedSetEntity("b set 0", "b", "bench", 0, 5_000, 10, 70_000, 100, 0, 2)
        )

        val lift = repository.lifts.first().single()

        assertEquals(listOf(10_000L, 20_000L), lift.values)
    }

    private suspend fun lift() = repository.lift("bench").first()

    private suspend fun liftWeights() =
        lift()!!.sessions.flatMap { session -> session.sets.map { it.weight.grams } }

    @Test
    fun `a lift has every finished session, oldest first, each with its sets by number`() = test {
        // Written out of order, so that only the query can put them right.
        bench("2026-12-03", 30_000)
        bench("2026-12-01", 10_000)
        on("2026-12-02")
        val id = start()
        assertTrue(logging.logSet(id, "bench", 1, Weight(20_000), 8))
        assertTrue(logging.logSet(id, "bench", 2, Weight(22_500), 6))
        assertTrue(logging.logSet(id, "row", 1, Weight(40_000), 10))
        logging.finish(id)

        val lift = lift()!!

        assertEquals("Bench", lift.name)
        assertEquals(
            listOf("2026-12-01", "2026-12-02", "2026-12-03").map(LocalDate::parse),
            lift.sessions.map { it.date }
        )
        assertEquals(id, lift.sessions[1].workoutId)
        assertEquals(
            listOf(
                LiftHistorySet(Weight(20_000), 8, 0, 0),
                LiftHistorySet(Weight(22_500), 6, 0, 0)
            ),
            lift.sessions[1].sets
        )
    }

    @Test
    fun `sessions of one day are ordered by start, then id`() = test {
        finished("b", "2026-12-01", 20_000)
        finished("a", "2026-12-01", 10_000)
        now = Instant.parse("2026-12-01T08:00:00Z")
        val early = start()
        assertTrue(logging.logSet(early, "bench", 1, Weight(30_000), 10))
        logging.finish(early)

        assertEquals(listOf(early, "a", "b"), lift()!!.sessions.map { it.workoutId })
    }

    @Test
    fun `a lift takes every playlist, deleted ones too`() = test {
        bench("2026-12-01", 40_000)
        bench("2026-12-02", 50_000, "push")
        database.playlistDao().hide("push", 1)

        assertEquals(listOf("Pull day", "Push day"), lift()!!.sessions.map { it.playlistName })
    }

    @Test
    fun `an open workout is no session of a lift`() = test {
        val open = start()
        assertTrue(logging.logSet(open, "bench", 1, Weight(99_000), 10))

        assertNull(lift())
        assertNull(repository.lift("gone").first())
    }

    @Test
    fun `a set keeps the body weight and share it was saved with`() = test {
        database.exerciseDao().setShare("bench", 65)
        database.settingsDao().save(SettingsEntity(bodyWeightGrams = 70_000))
        bench("2026-12-01", 10_000)

        database.exerciseDao().setShare("bench", 100)
        database.settingsDao().save(SettingsEntity(bodyWeightGrams = 80_000))

        assertEquals(
            listOf(LiftHistorySet(Weight(10_000), 10, 70_000, 65)),
            lift()!!.sessions.single().sets
        )
    }

    private val december = LocalDate.parse("2026-12-01")

    private suspend fun muscleDays(first: LocalDate = december) =
        repository.muscleSets(first).first().days.toSet()

    private fun day(muscle: String, date: String, sets: Int) =
        MuscleDay(muscle, LocalDate.parse(date), sets)

    @Test
    fun `muscle sets count the working sets of finished workouts`() = test {
        on("2026-12-01")
        val id = start()
        assertTrue(logging.logSet(id, "bench", 1, Weight(40_000), 10))
        assertTrue(logging.logSet(id, "bench", 1, Weight(40_000), 10, warmUp = true))
        logging.finish(id)
        on("2026-12-02")
        val open = start()
        assertTrue(logging.logSet(open, "bench", 1, Weight(40_000), 10))

        assertEquals(setOf(day("chest", "2026-12-01", 1)), muscleDays())
    }

    @Test
    fun `a muscle's exercises add up and two muscles stay apart`() = test {
        on("2026-12-01")
        val id = start()
        assertTrue(logging.logSet(id, "bench", 1, Weight(40_000), 10))
        assertTrue(logging.swapExercise(id, "row", "fly", emptyMap()))
        assertTrue(logging.logSet(id, "fly", 1, Weight(10_000), 10))
        logging.finish(id)
        on("2026-12-02")
        val other = start()
        assertTrue(logging.logSet(other, "row", 1, Weight(40_000), 10))
        logging.finish(other)

        assertEquals(
            setOf(day("chest", "2026-12-01", 2), day("lats", "2026-12-02", 1)),
            muscleDays()
        )
    }

    @Test
    fun `muscle sets add up a day's workouts, deleted playlists and hidden exercises too`() = test {
        bench("2026-12-01", 40_000)
        bench("2026-12-01", 40_000, "push")
        database.playlistDao().hide("push", 1)
        database.exerciseDao().update(
            ExerciseEntity("bench", "Bench", "chest", "barbell", 0, hiddenAt = 1)
        )

        assertEquals(setOf(day("chest", "2026-12-01", 2)), muscleDays())
    }

    @Test
    fun `muscle sets take the first day and not the one before`() = test {
        bench("2026-11-30", 40_000)
        bench("2026-12-01", 40_000)

        assertEquals(setOf(day("chest", "2026-12-01", 1)), muscleDays())
    }

    @Test
    fun `a set marked as a warm-up and a deleted workout give new counts`() = test {
        val past = RoomPastWorkoutRepository(database, { now }, { ZoneOffset.UTC })
        on("2026-12-01")
        val id = start()
        assertTrue(logging.logSet(id, "bench", 1, Weight(40_000), 10))
        assertTrue(logging.logSet(id, "bench", 2, Weight(50_000), 10))
        logging.finish(id)
        val sets = repository.muscleSets(december)
        assertEquals(listOf(day("chest", "2026-12-01", 2)), sets.first().days)

        val set = database.workoutDao().sets(id).first()
        assertTrue(past.correctSet(set.id, Weight(40_000), 10, true))
        assertEquals(listOf(day("chest", "2026-12-01", 1)), sets.first().days)

        past.delete(id)
        assertEquals(emptyList<MuscleDay>(), sets.first().days)
    }

    @Test
    fun `the muscles are those of the exercises that aren't hidden, once each`() = test {
        database.exerciseDao().insert(
            ExerciseEntity("shrug", "Shrug", "traps", "barbell", 0, hiddenAt = 1)
        )

        val muscles = repository.muscleSets(december).first().muscles
        assertEquals(listOf("chest", "lats"), muscles.sorted())
    }

    @Test
    fun `a correction, a warm-up mark and a deleted workout each give a new value`() = test {
        val past = RoomPastWorkoutRepository(database, { now }, { ZoneOffset.UTC })
        on("2026-12-01")
        val id = start()
        assertTrue(logging.logSet(id, "bench", 1, Weight(40_000), 10))
        assertTrue(logging.logSet(id, "bench", 2, Weight(50_000), 10))
        logging.finish(id)
        val sets = database.workoutDao().sets(id)

        assertTrue(past.correctSet(sets[0].id, Weight(45_000), 10, false))
        assertEquals(listOf(45_000L, 50_000L), liftWeights())

        assertTrue(past.correctSet(sets[1].id, Weight(50_000), 10, true))
        assertEquals(listOf(45_000L), liftWeights())

        past.delete(id)
        assertNull(lift())
    }

    private val exercises =
        RoomExerciseRepository(database, ExerciseSeeder(database) { "[]" }) { now }

    /** An exercise of your own in place of the built-in bench. */
    private suspend fun ownBench() = database.exerciseDao().update(
        ExerciseEntity("bench", "Bench", "chest", "other", 0, isCustom = true)
    )

    @Test
    fun `a new name shows in finished workouts`() = test {
        ownBench()
        val id = bench("2026-12-01", 40_000)

        exercises.editOwn("bench", "Press", "chest", 0)

        assertEquals("Press", repository.result(id)!!.exercises.first().name)
        assertEquals("Press", repository.lift("bench").first()!!.name)
        assertEquals("Press", repository.lifts.first().single().name)
    }

    @Test
    fun `a new muscle moves past sets in the weekly counts`() = test {
        ownBench()
        bench("2026-12-01", 40_000)

        exercises.editOwn("bench", "Bench", "triceps", 0)

        assertEquals(setOf(day("triceps", "2026-12-01", 1)), muscleDays())
    }

    @Test
    fun `an edit leaves what was logged, and the new share counts from the next set`() = test {
        ownBench()
        exercises.setNote("bench", "Seat 4")
        database.settingsDao().save(SettingsEntity(bodyWeightGrams = 70_000))
        val done = bench("2026-12-01", 10_000)
        on("2026-12-02")
        val open = start()
        assertTrue(logging.logSet(open, "bench", 1, Weight(10_000), 10))
        val logged = database.rows().filterNot {
            it.startsWith("exercise ") || it.startsWith("sync_item ")
        }

        exercises.editOwn("bench", "Press", "triceps", 50)

        assertEquals(
            logged,
            database.rows().filterNot {
                it.startsWith("exercise ") || it.startsWith("sync_item ")
            }
        )
        assertEquals("Seat 4", database.exerciseDao().get("bench")!!.note)
        assertTrue(logging.logSet(open, "bench", 2, Weight(10_000), 10))
        assertEquals(listOf(0, 50), database.workoutDao().sets(open).map { it.sharePercent })
        assertEquals(listOf(0), database.workoutDao().sets(done).map { it.sharePercent })
    }

    @Test
    fun `a past day's draft carries no weight from sets that used body weight otherwise`() = test {
        database.exerciseDao().setShare("bench", 100)
        database.settingsDao().save(SettingsEntity(bodyWeightGrams = 70_000))
        bench("2026-12-01", 10_000)
        val day = LocalDate.parse("2026-12-05")

        suspend fun drafted() = repository.lastSets(listOf("bench"), day).single().sets

        database.exerciseDao().setShare("bench", 50)
        assertEquals(listOf(DraftSet(Weight(10_000), 10)), drafted())
        database.exerciseDao().setShare("bench", 0)
        assertEquals(listOf(DraftSet(null, 10)), drafted())
        assertEquals(
            listOf(DraftSet(null, 10)),
            repository.fillIn("pull", day, "new")!!.exercises.first().sets
        )
    }

    @Test
    fun `nor from added weight to one now on body weight`() = test {
        bench("2026-12-01", 40_000)
        database.exerciseDao().setShare("bench", 100)

        val drafted = repository.lastSets(listOf("bench"), LocalDate.parse("2026-12-05"))

        assertEquals(listOf(DraftSet(Weight(0), 10)), drafted.single().sets)
    }

    @Test
    fun `last time's sets keep the share they were logged with`() = test {
        database.exerciseDao().setShare("bench", 65)
        database.settingsDao().save(SettingsEntity(bodyWeightGrams = 70_000))
        bench("2026-12-01", 10_000)
        database.exerciseDao().setShare("bench", 0)
        val last = bench("2026-12-02", 40_000)

        val bench = repository.result(last)!!.exercises.first()

        assertEquals(listOf(SetValues(1, Weight(10_000), 10, 65)), bench.lastTimeSets)
        assertEquals(listOf(SetValues(1, Weight(40_000), 10, 0)), bench.sets)
        val open = logging.workout(start()).first()!!.exercises.first()
        assertEquals(listOf(SetValues(1, Weight(40_000), 10, 0)), open.lastTimeSets)
    }

    @Test
    fun `an open workout's last time keeps the share it was logged with`() = test {
        database.exerciseDao().setShare("bench", 65)
        database.settingsDao().save(SettingsEntity(bodyWeightGrams = 70_000))
        bench("2026-12-01", 10_000)
        database.exerciseDao().setShare("bench", 0)

        val open = logging.workout(start()).first()!!.exercises.first()

        assertEquals(listOf(SetValues(1, Weight(10_000), 10, 65)), open.lastTimeSets)
    }

    @Test
    fun `with the share unknown, a draft's set remembers the one it was logged with`() = test {
        database.exerciseDao().setShare("bench", 65)
        database.settingsDao().save(SettingsEntity(bodyWeightGrams = 70_000))
        bench("2026-12-01", 10_000)
        val exercises = database.exerciseDao()
        exercises.update(exercises.get("bench")!!.copy(bodyWeightSharePercent = null))

        val drafted = repository.lastSets(listOf("bench"), LocalDate.parse("2026-12-05"))

        assertEquals(listOf(DraftSet(Weight(10_000), 10, loggedShare = 65)), drafted.single().sets)
    }

    private suspend fun benchBoth(date: String): String {
        on(date)
        val id = start()
        assertTrue(logging.logSet(id, "bench", 1, both, 10))
        logging.finish(id)
        return id
    }

    @Test
    fun `a result, last time and the lift page read both parts`() = test {
        benchBoth("2026-12-01")
        val last = benchBoth("2026-12-02")

        val bench = repository.result(last)!!.exercises.first()
        val lift = repository.lift("bench").first()!!

        assertEquals(both, bench.sets.single().weight)
        assertEquals(both, bench.lastTimeSets.single().weight)
        assertEquals(
            listOf(both, both),
            lift.sessions.flatMap { session -> session.sets.map { it.weight } }
        )
    }

    @Test
    fun `a past day is filled in with both parts, or none across kinds of body weight`() = test {
        database.settingsDao().save(SettingsEntity(bodyWeightGrams = 70_000))
        database.exerciseDao().setShare("bench", 65)
        benchBoth("2026-12-01")
        val day = LocalDate.parse("2026-12-05")

        suspend fun picked() = repository.lastSets(listOf("bench"), day).single().sets

        suspend fun filled() = repository.fillIn("pull", day, "new")!!.exercises.first().sets

        database.exerciseDao().setShare("bench", 50)
        assertEquals(listOf(DraftSet(both, 10)), picked())
        assertEquals(listOf(DraftSet(both, 10)), filled())
        database.exerciseDao().setShare("bench", 0)
        assertEquals(listOf(DraftSet(null, 10)), picked())
        assertEquals(listOf(DraftSet(null, 10)), filled())
        val exercises = database.exerciseDao()
        exercises.update(exercises.get("bench")!!.copy(bodyWeightSharePercent = null))
        assertEquals(listOf(DraftSet(both, 10, loggedShare = 65)), picked())
        assertEquals(listOf(DraftSet(both, 10, loggedShare = 65)), filled())
    }
}
