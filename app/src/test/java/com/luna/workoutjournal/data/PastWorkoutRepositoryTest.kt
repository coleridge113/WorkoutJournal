package com.luna.workoutjournal.data

import androidx.room3.useReaderConnection
import com.luna.workoutjournal.data.db.SettingsEntity
import com.luna.workoutjournal.data.db.SyncKind
import com.luna.workoutjournal.data.db.WorkoutEntity
import com.luna.workoutjournal.data.db.failWhen
import com.luna.workoutjournal.data.db.rows
import com.luna.workoutjournal.data.db.weight
import com.luna.workoutjournal.domain.DayWorkout
import com.luna.workoutjournal.domain.HeatLevel
import com.luna.workoutjournal.domain.MissedExercise
import com.luna.workoutjournal.domain.MissedSet
import com.luna.workoutjournal.domain.MissedWorkout
import com.luna.workoutjournal.domain.Plan
import com.luna.workoutjournal.domain.SetBasis
import com.luna.workoutjournal.domain.SetValues
import com.luna.workoutjournal.domain.WORKOUT_NOTE_LENGTH
import com.luna.workoutjournal.domain.Weight
import com.luna.workoutjournal.domain.WorkoutSet
import com.luna.workoutjournal.domain.setBasis
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PastWorkoutRepositoryTest : WorkoutRepositoryFixture() {
    private val past = RoomPastWorkoutRepository(database, { now }, { zone })

    /** A finished pull day with two bench sets. */
    private suspend fun finishedPull(): String {
        val id = started()
        log(id, "bench", 40_000, 10)
        log(id, "bench", 42_500, 8)
        repository.finish(id)
        return id
    }

    private fun set(number: Int, bodyWeightGrams: Long, sharePercent: Int, sequence: Int = number) =
        WorkoutSet(
            "set $sequence",
            number,
            Weight(0),
            10,
            bodyWeightGrams,
            sharePercent,
            0,
            sequence
        )

    private val results = RoomResultRepository(database) { zone }
    private val december = YearMonth.of(2026, 12)

    private suspend fun setsOf(workout: String, exercise: String = "bench") =
        workouts.sets(workout, exercise).sortedBy { it.setNumber }

    private suspend fun rating(workout: String) =
        workouts.get(workout)!!.let { Triple(it.volumeGrams, it.usualGrams, it.level) }

    /** Three finished pull days of 400, 500 and 600 kg, so a usual of 500. */
    private suspend fun threeBefore(): List<String> = listOf(40_000L, 50_000L, 60_000L).map {
        finished(it)
    }

    /** As [bench], giving the workout's id. */
    private suspend fun finished(weightGrams: Long, playlistId: String = "pull") =
        benched(weightGrams, playlistId).also { repository.finish(it) }

    private suspend fun correct(workout: String, weightGrams: Long, reps: Int = 10) =
        past.correctSet(setsOf(workout).first().id, Weight(weightGrams), reps, false)

    /** Every row of every table, by table and id. */
    private suspend fun rows(): Map<String, Map<String, String?>> =
        database.useReaderConnection { connection ->
            val tables =
                listOf(
                    "exercise",
                    "playlist",
                    "playlist_exercise",
                    "rotation_item",
                    "settings",
                    "workout",
                    "workout_exercise",
                    "logged_set"
                )
            buildMap {
                tables.forEach { table ->
                    connection.usePrepared("SELECT * FROM $table") { statement ->
                        while (statement.step()) {
                            val row =
                                (0 until statement.getColumnCount()).associate {
                                    statement.getColumnName(it) to
                                        if (statement.isNull(it)) null else statement.getText(it)
                                }
                            put("$table ${row["id"]}", row)
                        }
                    }
                }
            }
        }

    /** The rows that differ, each with its changed columns, or "new" or "gone". */
    private suspend fun changesDuring(block: suspend () -> Unit): Map<String, Set<String>> {
        val before = rows()
        block()
        val after = rows()
        return (before.keys + after.keys)
            .associateWith { key ->
                val old = before[key]
                val new = after[key]
                when {
                    old == null -> setOf("new")
                    new == null -> setOf("gone")
                    else -> old.keys.filter { old[it] != new[it] }.toSet()
                }
            }
            .filterValues { it.isNotEmpty() }
    }

    @Test
    fun `a missed set counts what the exercise's last set counted`() {
        val sets = listOf(set(2, 68_000, 90), set(1, 66_000, 80))

        assertEquals(SetBasis(68_000, 90), setBasis(sets, sets, 100, 75_000))
        // Even when the share is unknown by now.
        assertEquals(SetBasis(68_000, 90), setBasis(sets, sets, null, null))
    }

    @Test
    fun `without a set of it, the share now and the workout's latest body weight`() {
        val others =
            listOf(set(1, 66_000, 100, sequence = 1), set(2, 67_000, 0, sequence = 2)) +
                set(3, 0, 0, sequence = 3)

        assertEquals(SetBasis(67_000, 100), setBasis(emptyList(), others, 100, 75_000))
    }

    @Test
    fun `with no body weight in the workout, the saved one`() {
        val others = listOf(set(1, 0, 0))

        assertEquals(SetBasis(75_000, 100), setBasis(emptyList(), others, 100, 75_000))
    }

    @Test
    fun `with no body weight known, only a share of 0 can be counted`() {
        assertNull(setBasis(emptyList(), emptyList(), 100, null))
        assertEquals(SetBasis(0, 0), setBasis(emptyList(), emptyList(), 0, null))
    }

    @Test
    fun `an unknown share can't be counted`() {
        assertNull(setBasis(emptyList(), emptyList(), null, 75_000))
    }

    @Test
    fun `a finished workout has its results and its list in order`() = test {
        val id = started()
        include(id, "pullup")
        log(id, "bench", 40_000, 10)
        log(id, "bench", 42_500, 8)
        repository.finish(id)

        val workout = past.workout(id).first()!!

        assertEquals(
            DayWorkout(
                id,
                LocalDate.parse("2026-12-26"),
                "Pull day",
                740_000,
                HeatLevel.THREE,
                null
            ),
            workout.workout
        )
        val (bench, pullup) = workout.exercises
        assertEquals("bench" to "Bench", bench.exerciseId to bench.name)
        assertEquals(Plan(3, 8, 40_000), bench.plan)
        assertEquals(listOf(1, 2), bench.sets.map { it.setNumber })
        assertEquals(listOf(40_000L, 42_500L), bench.sets.map { it.weight.grams })
        assertEquals(SetBasis(70_000, 0), bench.basis)
        assertEquals("pullup", pullup.exerciseId)
        assertEquals(100, pullup.sharePercent)
        assertEquals(emptyList<WorkoutSet>(), pullup.sets)
        assertEquals(SetBasis(70_000, 100), pullup.basis)
    }

    @Test
    fun `a deleted or renamed playlist still names its workout`() = test {
        val id = finishedPull()
        val workout = past.workout(id)

        database.playlistDao().rename("pull", "Back day")
        assertEquals("Back day", workout.first()!!.workout.playlistName)

        database.playlistDao().hide("pull", 1)
        assertEquals("Back day", workout.first()!!.workout.playlistName)
    }

    @Test
    fun `an unfinished or missing workout isn't a past one`() = test {
        val id = started()
        log(id, "bench", 40_000, 10)

        assertNull(past.workout(id).first())
        assertNull(past.workout("gone").first())
    }

    @Test
    fun `the workout follows a change`() = test {
        val id = started()
        log(id, "bench", 40_000, 10)
        val workout = past.workout(id)
        assertNull(workout.first())

        repository.finish(id)
        assertEquals(400_000L, workout.first()!!.workout.volumeGrams)

        workouts.delete(workouts.get(id)!!)
        assertNull(workout.first())
    }

    @Test
    fun `a fix rates the workout against the ones before it only`() = test {
        threeBefore()
        finished(200_000, "push")
        val target = finished(45_000)
        val heavier = finished(100_000)
        // An unfinished one that started before the target. Only the database can
        // hold it there, as the app keeps an open workout the newest.
        val start = workouts.get(target)!!.startedAt - 1
        workouts.insert(WorkoutEntity("open", "pull", LocalDate.parse("2026-12-26"), start))
        val heavierRating = rating(heavier)
        assertEquals(Triple(450_000L, 500_000L, HeatLevel.ONE), rating(target))

        correct(target, 55_000)
        assertEquals(Triple(550_000L, 500_000L, HeatLevel.FOUR), rating(target))

        // Up to a new best, though a later one is heavier, and down from it.
        correct(target, 61_000)
        assertEquals(Triple(610_000L, 500_000L, HeatLevel.NEW_BEST), rating(target))
        correct(target, 49_000)
        assertEquals(Triple(490_000L, 500_000L, HeatLevel.TWO), rating(target))
        assertEquals(heavierRating, rating(heavier))
    }

    @Test
    fun `of two equal starts only the lower id is before the other`() = test {
        threeBefore()
        later()
        val one = started()
        log(one, "bench", 90_000, 10)
        repository.finish(one)
        val other = started()
        log(other, "bench", 90_000, 10)
        repository.finish(other)
        val (lower, higher) = listOf(one, other).sorted()

        correct(lower, 70_000)
        correct(higher, 65_000)

        assertEquals(Triple(700_000L, 500_000L, HeatLevel.NEW_BEST), rating(lower))
        // The usual has the lower one in it, and its 700 is still the best.
        assertEquals(Triple(650_000L, 550_000L, HeatLevel.FOUR), rating(higher))
    }

    @Test
    fun `a usual takes the latest eight before, and a best all of them`() = test {
        finished(200_000)
        finished(90_000)
        (1..8).forEach { _ -> finished(50_000) }
        val target = finished(40_000)

        correct(target, 100_000)

        assertEquals(Triple(1_000_000L, 500_000L, HeatLevel.FOUR), rating(target))
    }

    @Test
    fun `an added past workout gives its plan, and deleting a later one too`() = test {
        fun missed(id: String, daysBack: Long, plan: Plan) = MissedWorkout(
            id,
            "pull",
            LocalDate.of(2026, 12, 26).minusDays(daysBack),
            70_000,
            listOf(MissedExercise("bench", plan, listOf(MissedSet(Weight(55_000), 10)), 0)),
            emptyMap()
        )
        past.add(missed("earlier", 6, Plan(4, 6, 40_000)))
        suspend fun lastTimePlan() = detail(started())!!.exercises.single().lastTimePlan
        assertEquals(Plan(4, 6, 40_000), lastTimePlan())

        past.add(missed("later", 3, Plan(2, 12, 40_000)))
        assertEquals(Plan(2, 12, 40_000), lastTimePlan())

        past.delete("later")
        assertEquals(Plan(4, 6, 40_000), lastTimePlan())
    }

    @Test
    fun `with fewer than three before there is no usual, also after a delete`() = test {
        val first = finished(40_000)
        finished(50_000)
        val third = finished(60_000)
        val fourth = finished(45_000)

        correct(third, 70_000)
        assertEquals(Triple(700_000L, null, HeatLevel.THREE), rating(third))

        past.delete(first)
        correct(fourth, 80_000)
        assertEquals(Triple(800_000L, null, HeatLevel.THREE), rating(fourth))
    }

    @Test
    fun `each change touches its own workout only`() = test {
        threeBefore()
        later()
        val target = started()
        log(target, "bench", 45_000, 10)
        log(target, "bench", 0, 10)
        repository.finish(target)
        finished(55_000)
        val open = started()
        log(open, "bench", 80_000, 5)
        val (first, second) = setsOf(target)
        // On the finished workouts' own playlist, so a wrong rotation move would show.
        database.settingsDao().moveMarker("first")

        assertEquals(
            mapOf(
                "logged_set ${first.id}" to setOf("weightGrams", "reps"),
                "workout $target" to setOf("volumeGrams", "level")
            ),
            changesDuring { past.correctSet(first.id, Weight(55_000), 11, false) }
        )

        val added =
            changesDuring { assertTrue(past.addSet(target, "bench", 3, Weight(1_000), 10, 0)) }
        val third = setsOf(target).last()
        assertEquals(
            mapOf(
                "logged_set ${third.id}" to setOf("new"),
                "workout $target" to setOf("volumeGrams")
            ),
            added
        )

        assertEquals(
            mapOf(
                "logged_set ${first.id}" to setOf("gone"),
                "logged_set ${second.id}" to setOf("setNumber"),
                "logged_set ${third.id}" to setOf("setNumber"),
                "workout $target" to setOf("volumeGrams", "level")
            ),
            changesDuring { assertTrue(past.removeSet(first.id)) }
        )

        val entry = workouts.exercises(target).single()
        assertEquals(
            listOf(
                "logged_set ${second.id}",
                "logged_set ${third.id}",
                "workout $target",
                "workout_exercise ${entry.id}"
            ).associateWith { setOf("gone") },
            changesDuring { past.delete(target) }
        )
    }

    @Test
    fun `a fix that can't save its result saves nothing`() = test {
        threeBefore()
        later()
        val target = started()
        log(target, "bench", 45_000, 10)
        log(target, "bench", 45_000, 9)
        repository.finish(target)
        val set = setsOf(target).first().id
        fail("UPDATE OF volumeGrams ON workout")

        val before = rows()
        listOf<suspend () -> Unit>(
            { past.correctSet(set, Weight(55_000), 10, false) },
            { past.addSet(target, "bench", 3, Weight(55_000), 10, 0) },
            { past.removeSet(set) }
        ).forEach { fix ->
            assertTrue(runCatching { fix() }.isFailure)
            assertEquals(before, rows())
        }
    }

    @Test
    fun `saving a set as it was changes nothing, not even the color`() = test {
        val (first) = threeBefore()
        val target = finished(55_000)
        // An earlier one is now far heavier, so rating the later one again would differ.
        correct(first, 90_000)
        val set = setsOf(target).single()

        assertEquals(
            emptyMap<String, Set<String>>(),
            changesDuring { past.correctSet(set.id, set.weight, set.reps, false) }
        )
    }

    @Test
    fun `set numbers stay in a row when the first, middle or last is removed`() = test {
        later()
        val target = started()
        (1..4).forEach { log(target, "bench", it * 10_000L, 10) }
        repository.finish(target)
        suspend fun numbered() = setsOf(target).map { it.setNumber to it.weightGrams / 10_000 }

        assertTrue(past.removeSet(setsOf(target)[0].id))
        assertEquals(listOf(1 to 2L, 2 to 3L, 3 to 4L), numbered())
        assertTrue(past.removeSet(setsOf(target)[1].id))
        assertEquals(listOf(1 to 2L, 2 to 4L), numbered())
        assertTrue(past.removeSet(setsOf(target)[1].id))
        assertEquals(listOf(1 to 2L), numbered())
        assertTrue(past.addSet(target, "bench", 2, Weight(50_000), 10, 0))
        assertEquals(listOf(1 to 2L, 2 to 5L), numbered())
        assertEquals(700_000L, workouts.get(target)!!.volumeGrams)
    }

    @Test
    fun `the only set of a workout stays`() = test {
        val target = finished(40_000)
        val set = setsOf(target).single().id

        assertEquals(
            emptyMap<String, Set<String>>(),
            changesDuring { assertFalse(past.removeSet(set)) }
        )
    }

    @Test
    fun `an exercise's only set can go while the workout has others`() = test {
        later()
        val target = started()
        include(target, "pullup")
        log(target, "bench", 40_000, 10)
        log(target, "pullup", 0, 5)
        repository.finish(target)

        assertTrue(past.removeSet(setsOf(target, "pullup").single().id))

        assertEquals(400_000L, workouts.get(target)!!.volumeGrams)
    }

    @Test
    fun `an added set goes last, at the finish, and only once`() = test {
        later()
        val target = started()
        include(target, "pullup")
        log(target, "bench", 40_000, 10)
        later(60)
        log(target, "bench", 40_000, 10)
        later(60)
        repository.finish(target)
        later()

        assertTrue(past.addSet(target, "pullup", 1, Weight(5_000), 6, 100))
        assertFalse(past.addSet(target, "pullup", 1, Weight(5_000), 6, 100))
        assertFalse(past.addSet(target, "pullup", 3, Weight(5_000), 6, 100))

        val added = setsOf(target, "pullup").single()
        assertEquals(3, added.sequence)
        assertEquals(workouts.get(target)!!.finishedAt, added.loggedAt)
        assertEquals(5_000L to 6, added.weightGrams to added.reps)
    }

    @Test
    fun `an added set counts what the workout counted then`() = test {
        later()
        val target = started()
        include(target, "pullup")
        log(target, "bench", 40_000, 10)
        repository.finish(target)
        database.settingsDao().updateBodyWeight(90_000)
        database.exerciseDao().setShare("bench", 50)

        assertTrue(past.addSet(target, "bench", 2, Weight(40_000), 10, 0))
        assertTrue(past.addSet(target, "pullup", 1, Weight(0), 10, 100))

        // Bench as its set before; pull-up its share now, with the weight of then.
        val bench = setsOf(target).last()
        assertEquals(70_000L to 0, bench.bodyWeightGrams to bench.sharePercent)
        val pullup = setsOf(target, "pullup").single()
        assertEquals(70_000L to 100, pullup.bodyWeightGrams to pullup.sharePercent)
        assertEquals(1_500_000L, workouts.get(target)!!.volumeGrams)
    }

    @Test
    fun `a set that can't be counted or isn't in the list is refused`() = test {
        database.settingsDao().save(SettingsEntity())
        later()
        val target = started()
        include(target, "pullup")
        include(target, "row")
        log(target, "bench", 40_000, 10)
        repository.finish(target)

        assertEquals(
            emptyMap<String, Set<String>>(),
            changesDuring {
                // No body weight anywhere, then an unknown share.
                assertRefused { past.addSet(target, "pullup", 1, Weight(0), 10, 100) }
                assertRefused { past.addSet(target, "row", 1, Weight(0), 10, 0) }
                exercise("fly")
                assertRefused { past.addSet(target, "fly", 1, Weight(0), 10, 0) }
                database.exerciseDao().delete(database.exerciseDao().get("fly")!!)
            }
        )
    }

    @Test
    fun `numbers outside the limits are refused`() = test {
        val target = finished(40_000)
        val set = setsOf(target).single().id

        assertEquals(
            emptyMap<String, Set<String>>(),
            changesDuring {
                assertRefused { past.correctSet(set, Weight(40_000), 0, false) }
                assertRefused { past.correctSet(set, Weight(-1), 10, false) }
                assertRefused { past.addSet(target, "bench", 2, Weight(40_000), 0, 0) }
                assertRefused { past.addSet(target, "bench", 2, Weight(-1), 10, 0) }
            }
        )
    }

    @Test
    fun `an unfinished workout is never changed here`() = test {
        val open = started()
        log(open, "bench", 40_000, 10)
        log(open, "bench", 40_000, 10)
        val set = setsOf(open).first().id

        assertEquals(
            emptyMap<String, Set<String>>(),
            changesDuring {
                assertRefused { past.correctSet(set, Weight(50_000), 10, false) }
                assertRefused { past.correctSet(set, Weight(40_000), 10, false) }
                assertRefused { past.addSet(open, "bench", 3, Weight(40_000), 10, 0) }
                assertRefused { past.removeSet(set) }
                assertRefused { past.delete(open) }
            }
        )
    }

    @Test
    fun `a set or workout that is gone`() = test {
        finished(40_000)

        assertEquals(
            emptyMap<String, Set<String>>(),
            changesDuring {
                assertRefused { past.correctSet("gone", Weight(40_000), 10, false) }
                assertRefused { past.removeSet("gone") }
                assertRefused { past.addSet("gone", "bench", 1, Weight(40_000), 10, 0) }
                past.delete("gone")
            }
        )
    }

    @Test
    fun `every screen reads the fixed numbers`() = test {
        threeBefore()
        val target = finished(45_000)
        val last = finished(55_000)
        val open = started()
        log(open, "bench", 20_000, 10)
        val lastRating = rating(last)

        correct(target, 100_000)

        val month = results.month(december).first().associateBy { it.id }
        assertEquals(1_000_000L, month.getValue(target).volumeGrams)
        assertEquals(HeatLevel.NEW_BEST, month.getValue(target).level)
        assertEquals(lastRating, rating(last))
        assertEquals(1_000_000L, results.records.first().getValue("pull").bestGrams)
        assertEquals(
            1_000_000L,
            results.history.first().single { it.workout.id == target }.workout.volumeGrams
        )
        assertEquals(100_000L, results.lifts.first().single().values[3])

        correct(last, 65_000, 8)

        val entry = detail(open)!!.exercises.single()
        assertEquals(listOf(SetValues(1, Weight(65_000), 8, 0)), entry.lastTimeSets)
        assertEquals(520_000L, detail(open)!!.earlierVolumes.first())
        assertEquals(listOf(20_000L), entry.sets.map { it.weight.grams })
        later(60)
        repository.finish(open)
        val result = results.result(open)!!
        assertEquals(520_000L, result.previousVolumeGrams)
        assertEquals(
            listOf(SetValues(1, Weight(65_000), 8, 0)),
            result.exercises.single().lastTimeSets
        )
    }

    @Test
    fun `every screen drops a deleted workout`() = test {
        threeBefore()
        val target = finished(45_000)
        val last = finished(100_000)
        val open = started()
        log(open, "bench", 20_000, 10)

        past.delete(last)

        assertFalse(results.month(december).first().any { it.id == last })
        assertFalse(results.history.first().any { it.workout.id == last })
        assertEquals(600_000L, results.records.first().getValue("pull").bestGrams)
        assertEquals(45_000L, results.lifts.first().single().values.last())
        assertEquals(
            listOf(SetValues(1, Weight(45_000), 10, 0)),
            detail(open)!!.exercises.single().lastTimeSets
        )
        assertEquals(450_000L, detail(open)!!.earlierVolumes.first())
        later(60)
        repository.finish(open)
        assertEquals(450_000L, results.result(open)!!.previousVolumeGrams)
        assertEquals(target, results.history.first()[1].workout.id)
    }

    @Test
    fun `a finished workout's warm-ups are apart, and count for a missed set`() = test {
        val id = started()
        include(id, "pullup")
        add(id, "bench", 40_000, 10)
        add(id, "pullup", 0, 5, warmUp = true)
        add(id, "bench", 20_000, 10, warmUp = true)
        repository.finish(id)
        // A share changed since doesn't reach what was logged.
        database.exerciseDao().setShare("pullup", 90)

        val (bench, pullup) = past.workout(id).first()!!.exercises

        assertEquals(listOf(40_000L), bench.sets.map { it.weight.grams })
        assertEquals(listOf(20_000L), bench.warmUps.map { it.weight.grams })
        assertEquals(listOf(true), bench.warmUps.map { it.isWarmUp })
        assertEquals(emptyList<WorkoutSet>(), pullup.sets)
        // Warmed up only, and that is still what its missed set counts.
        assertEquals(SetBasis(70_000, 100), pullup.basis)
    }

    @Test
    fun `the last set of an exercise is the last logged, whatever its number`() {
        val sets = listOf(set(3, 66_000, 80, sequence = 1), set(1, 68_000, 90, sequence = 2))

        assertEquals(SetBasis(68_000, 90), setBasis(sets, sets, 100, 75_000))
    }

    /** The kind and number of each of an exercise's sets, in the order logged. */
    private suspend fun shape(workout: String, exercise: String = "bench") =
        workouts.sets(workout, exercise).joinToString(" ") {
            (if (it.isWarmUp) "W" else "S") + it.setNumber
        }

    /** Marks or unmarks the set logged in this place, keeping its numbers. */
    private suspend fun mark(workout: String, place: Int, warmUp: Boolean = true): Boolean {
        val set = workouts.sets(workout, "bench")[place]
        return past.correctSet(set.id, set.weight, set.reps, warmUp)
    }

    /** A finished pull day with [count] bench sets of 10, 20, 30... kg. */
    private suspend fun benchSets(count: Int): String {
        later()
        val id = started()
        (1..count).forEach { log(id, "bench", it * 10_000L, 10) }
        repository.finish(id)
        return id
    }

    @Test
    fun `marking and unmarking number both kinds in the order logged`() = test {
        later()
        val target = started()
        include(target, "pullup")
        add(target, "pullup", 0, 5, warmUp = true)
        add(target, "pullup", 0, 5)
        (1..4).forEach { log(target, "bench", it * 10_000L, 10) }
        repository.finish(target)
        val other = benchSets(2)
        val untouched = workouts.sets(other) + workouts.sets(target, "pullup")

        // First, middle and last, from the front.
        assertTrue(mark(target, 0))
        assertEquals("W1 S1 S2 S3", shape(target))
        assertTrue(mark(target, 1))
        assertEquals("W1 W2 S1 S2", shape(target))
        assertTrue(mark(target, 3))
        assertEquals("W1 W2 S1 W3", shape(target))
        assertTrue(mark(target, 0, warmUp = false))
        assertEquals("S1 W1 S2 W2", shape(target))
        assertTrue(mark(target, 1, warmUp = false))
        assertEquals("S1 S2 S3 W1", shape(target))
        assertTrue(mark(target, 3, warmUp = false))
        assertEquals("S1 S2 S3 S4", shape(target))
        // And from the back.
        assertTrue(mark(target, 3))
        assertEquals("S1 S2 S3 W1", shape(target))
        assertTrue(mark(target, 1))
        assertEquals("S1 W1 S2 W2", shape(target))
        assertTrue(mark(target, 0))
        assertEquals("W1 W2 S1 W3", shape(target))
        assertTrue(mark(target, 3, warmUp = false))
        assertEquals("W1 W2 S1 S2", shape(target))

        assertEquals(untouched, workouts.sets(other) + workouts.sets(target, "pullup"))
    }

    @Test
    fun `a set is marked and given new numbers at once`() = test {
        val target = benchSets(2)

        assertTrue(past.correctSet(setsOf(target)[0].id, Weight(15_000), 6, true))

        val (warmUp, working) = workouts.sets(target)
        assertEquals(
            listOf(true, 1, 15_000L, 6),
            listOf(warmUp.isWarmUp, warmUp.setNumber, warmUp.weightGrams, warmUp.reps)
        )
        assertEquals(1, working.setNumber)
        assertEquals(200_000L, workouts.get(target)!!.volumeGrams)
    }

    @Test
    fun `marking rates against earlier workouts only, and unmarking restores`() = test {
        threeBefore()
        later()
        val target = started()
        log(target, "bench", 50_000, 10)
        log(target, "bench", 25_000, 10)
        repository.finish(target)
        val later = finished(90_000)
        val before = rating(target)
        val laterRating = rating(later)

        assertTrue(mark(target, 0))
        assertEquals(Triple(250_000L, 500_000L, HeatLevel.ONE), rating(target))
        assertEquals(laterRating, rating(later))

        assertTrue(mark(target, 0, warmUp = false))
        assertEquals(before, rating(target))
    }

    @Test
    fun `the only working set can't be marked or removed`() = test {
        val target = benchSets(2)
        assertTrue(mark(target, 0))
        val last = setsOf(target).single { !it.isWarmUp }
        val before = database.rows()

        assertFalse(past.correctSet(last.id, last.weight, last.reps, true))
        assertFalse(past.correctSet(last.id, Weight(55_000), 5, true))
        assertFalse(past.removeSet(last.id))

        assertEquals(before, database.rows())
        // Its numbers can still be fixed, and the warm-up can go.
        assertTrue(past.correctSet(last.id, Weight(55_000), 5, false))
        assertTrue(past.removeSet(setsOf(target).single { it.isWarmUp }.id))
        assertEquals("S1", shape(target))
    }

    @Test
    fun `an exercise's only working set can be marked while another has one`() = test {
        later()
        val target = started()
        include(target, "pullup")
        log(target, "bench", 40_000, 10)
        log(target, "pullup", 0, 5)
        repository.finish(target)

        assertTrue(mark(target, 0))

        assertEquals("W1", shape(target))
        assertEquals("S1", shape(target, "pullup"))
        assertEquals(350_000L, workouts.get(target)!!.volumeGrams)
    }

    @Test
    fun `removing moves down the later sets of the same kind only`() = test {
        val target = benchSets(4)
        assertTrue(mark(target, 0))
        assertTrue(mark(target, 2))
        assertEquals("W1 S1 W2 S2", shape(target))

        assertTrue(past.removeSet(workouts.sets(target)[0].id))
        assertEquals("S1 W1 S2", shape(target))
        assertTrue(past.removeSet(workouts.sets(target)[0].id))
        assertEquals("W1 S1", shape(target))
    }

    @Test
    fun `an added set is a working set, numbered after the working ones`() = test {
        val target = benchSets(2)
        assertTrue(mark(target, 0))

        assertFalse(past.addSet(target, "bench", 3, Weight(40_000), 10, 0))
        assertTrue(past.addSet(target, "bench", 2, Weight(40_000), 10, 0))

        assertEquals("W1 S1 S2", shape(target))
    }

    @Test
    fun `saving a warm-up as it was changes nothing`() = test {
        val target = benchSets(2)
        assertTrue(mark(target, 0))
        val before = database.rows()

        assertTrue(mark(target, 0))

        assertEquals(before, database.rows())
    }

    /** Marks the first of three sets while writes of [event] fail, changing nothing. */
    private suspend fun failedMark(event: String, condition: (lastId: String) -> String) {
        val target = benchSets(3)
        database.failWhen(event, condition(workouts.sets(target).last().id))
        val before = database.rows()

        assertTrue(runCatching { mark(target, 0) }.isFailure)

        assertEquals(before, database.rows())
    }

    @Test
    fun `marking that can't save its last number saves nothing`() = test {
        failedMark("UPDATE OF setNumber ON logged_set") { "NEW.setNumber > 0 AND NEW.id = '$it'" }
    }

    @Test
    fun `marking that can't save the results saves nothing`() = test {
        failedMark("UPDATE OF volumeGrams ON workout") { "1" }
    }

    @Test
    fun `marking that can't mark the workout for upload saves nothing`() = test {
        failedMark("INSERT ON sync_item") { "1" }
    }

    @Test
    fun `every screen reads the new numbers`() = test {
        val target = benchSets(3)

        assertTrue(mark(target, 0))

        val bench = past.workout(target).first()!!.exercises.single()
        assertEquals(
            listOf(1 to 20_000L, 2 to 30_000L),
            bench.sets.map {
                it.setNumber to
                    it.weight.grams
            }
        )
        assertEquals(listOf(1 to 10_000L), bench.warmUps.map { it.setNumber to it.weight.grams })
        val working =
            listOf(SetValues(1, Weight(20_000), 10, 0), SetValues(2, Weight(30_000), 10, 0))
        assertEquals(working, results.result(target)!!.exercises.first().sets)
        later()
        assertEquals(working, detail(started())!!.exercises.single().lastTimeSets)
        assertEquals(listOf(30_000L), results.lifts.first().single().values)
    }

    private suspend fun note(workout: String) = workouts.get(workout)!!.note

    private suspend fun marks() = database.syncDao().all().associateBy { it.kind to it.itemId }

    @Test
    fun `a workout's note is saved trimmed, and a blank one removes it`() = test {
        val id = finishedPull()

        past.setNote(id, "\n Slept badly\nLegs sore  ")
        assertEquals("Slept badly\nLegs sore", note(id))

        past.setNote(id, "")
        assertNull(note(id))
    }

    @Test
    fun `a note of 500 characters is saved, and one of 501 is refused`() = test {
        val id = finishedPull()
        val longest = "x".repeat(WORKOUT_NOTE_LENGTH)

        past.setNote(id, "$longest\n")
        assertRefused { past.setNote(id, "${longest}y") }

        assertEquals(500, WORKOUT_NOTE_LENGTH)
        assertEquals(longest, note(id))
    }

    @Test
    fun `an unfinished or missing workout takes no note`() = test {
        val open = started()
        val rows = rows()

        assertRefused { past.setNote(open, "Slept badly") }
        assertRefused { past.setNote("none", "Slept badly") }

        assertEquals(rows, rows())
    }

    @Test
    fun `a note changes nothing but the note and the workout's mark`() = test {
        threeBefore()
        val id = finished(70_000)
        // Not what working it out again would give.
        workouts.updateResults(id, 1, 2, HeatLevel.ONE)
        val marks = marks()
        later()

        val changes = changesDuring { past.setNote(id, "Slept badly") }

        assertEquals(mapOf("workout $id" to setOf("note")), changes)
        val changed = marks().filter { (key, mark) -> marks[key] != mark }
        assertEquals(setOf(SyncKind.WORKOUT to id), changed.keys)
    }

    @Test
    fun `changes to a workout's sets keep its note`() = test {
        val id = finishedPull()
        past.setNote(id, "Slept badly")
        val first = setsOf(id).first()

        assertTrue(past.correctSet(first.id, Weight(45_000), 8, false))
        assertEquals("Slept badly", note(id))
        assertTrue(past.correctSet(first.id, Weight(45_000), 8, true))
        assertEquals("Slept badly", note(id))
        assertTrue(past.addSet(id, "bench", 2, Weight(40_000), 10, 0))
        assertEquals("Slept badly", note(id))
        assertTrue(past.removeSet(first.id))
        assertEquals("Slept badly", note(id))
    }

    @Test
    fun `a note whose own update fails leaves every row as it was`() = test {
        val id = finishedPull()
        val marks = marks()
        fail("UPDATE OF note ON workout")
        val rows = rows()

        assertTrue(runCatching { past.setNote(id, "Slept badly") }.isFailure)

        assertEquals(rows, rows())
        assertEquals(marks, marks())
    }

    @Test
    fun `every read of a workout shows its note`() = test {
        val id = finishedPull()
        val page = Channel<Pair<String?, Boolean?>>(Channel.UNLIMITED)
        val month = Channel<Boolean>(Channel.UNLIMITED)
        val history = Channel<Boolean>(Channel.UNLIMITED)
        val record = Channel<Boolean>(Channel.UNLIMITED)
        val collecting = listOf(
            launch { past.workout(id).collect { page.send(it?.note to it?.workout?.hasNote) } },
            launch { results.month(december).collect { month.send(it.single().hasNote) } },
            launch { results.history.collect { history.send(it.single().workout.hasNote) } },
            launch {
                results.record("pull").collect { record.send(it!!.recent.single().hasNote) }
            }
        )
        assertEquals(null to false, page.receive())
        assertEquals(
            listOf(false, false, false),
            listOf(month, history, record).map {
                it.receive()
            }
        )
        assertNull(results.result(id)?.note)

        past.setNote(id, "Slept badly")

        assertEquals("Slept badly" to true, page.receive())
        assertEquals(listOf(true, true, true), listOf(month, history, record).map { it.receive() })
        assertEquals("Slept badly", results.result(id)?.note)
        collecting.forEach { it.cancel() }
    }

    @Test
    fun `a workout on show has each exercise's note`() = test {
        val workout = started()
        val seen = Channel<String?>(Channel.UNLIMITED)
        val collecting = launch {
            repository.workout(workout).collect { seen.send(it!!.exercises.single().note) }
        }
        assertNull(seen.receive())

        database.exerciseDao().setNote("bench", "Seat 4")

        assertEquals("Seat 4", seen.receive())
        collecting.cancel()
    }

    @Test
    fun `a set added to an exercise with none takes the share the page showed`() = test {
        val target = started()
        include(target, "pullup")
        log(target, "bench", 40_000, 10)
        repository.finish(target)
        database.exerciseDao().setShare("pullup", 0)

        assertTrue(past.addSet(target, "pullup", 1, Weight(5_000), 6, 100))

        assertEquals(listOf(100), setsOf(target, "pullup").map { it.sharePercent })
        assertEquals(listOf(70_000L), setsOf(target, "pullup").map { it.bodyWeightGrams })
    }

    /** 20 kg and 45 lb. */
    private val both = Weight(40_412, 20_412)

    private suspend fun parts(workout: String) =
        setsOf(workout).map { it.weightGrams to it.lbPartGrams }

    /** A finished pull day with one bench set of [weight]. */
    private suspend fun finishedWith(weight: Weight): String {
        later()
        val id = started()
        assertTrue(repository.logSet(id, "bench", 1, weight, 10))
        repository.finish(id)
        return id
    }

    private suspend fun mark(workout: String) =
        database.syncDao().get(SyncKind.WORKOUT, workout)!!.changedAt

    @Test
    fun `a correction of a finished set replaces both parts`() = test {
        val workout = finishedWith(both)
        val id = setsOf(workout).single().id

        assertTrue(past.correctSet(id, Weight(50_000), 10, false))
        assertEquals(listOf(50_000L to null), parts(workout))
        assertTrue(past.correctSet(id, both, 10, false))
        assertEquals(listOf(40_412L to 20_412L), parts(workout))
        assertTrue(past.correctSet(id, Weight(45_000, 25_000), 10, false))
        assertEquals(listOf(45_000L to 25_000L), parts(workout))
    }

    @Test
    fun `a change of parts alone is saved and marked`() = test {
        val workout = finishedWith(both)
        val id = setsOf(workout).single().id
        val before = mark(workout)
        later()

        assertTrue(past.correctSet(id, Weight(40_412, 30_000), 10, false))

        assertEquals(listOf(40_412L to 30_000L), parts(workout))
        assertTrue(mark(workout) > before)
    }

    @Test
    fun `the same weight again writes nothing, and the level is kept`() = test {
        val workout = finishedWith(both)
        workouts.updateResults(workout, 404_120, null, HeatLevel.ONE)
        later()
        val rows = database.rows()

        assertTrue(past.correctSet(setsOf(workout).single().id, both.copy(), 10, false))

        assertEquals(rows, database.rows())
    }

    @Test
    fun `an added set and a past workout are saved with both parts`() = test {
        val workout = finishedWith(Weight(40_000))
        assertTrue(past.addSet(workout, "bench", 2, both, 10, 0))
        assertEquals(listOf(40_000L to null, 40_412L to 20_412L), parts(workout))

        later()
        val missed = listOf(MissedSet(both, 10), MissedSet(Weight(20_412, 20_412), 8))
        past.add(
            MissedWorkout(
                "added",
                "pull",
                LocalDate.parse("2026-12-01"),
                null,
                listOf(MissedExercise("bench", Plan(), missed, 0))
            )
        )

        assertEquals(listOf(40_412L to 20_412L, 20_412L to 20_412L), parts("added"))
    }

    @Test
    fun `a correction, added set or workout that can't save the lb part saves nothing`() = test {
        val workout = finishedWith(both)
        val id = setsOf(workout).single().id
        database.failWhen("INSERT ON logged_set", "NEW.lbPartGrams IS NOT NULL", "no_insert")
        database.failWhen(
            "UPDATE OF lbPartGrams ON logged_set",
            "NEW.lbPartGrams IS NOT NULL",
            "no_update"
        )
        val rows = database.rows()

        assertTrue(runCatching { past.correctSet(id, Weight(50_000, 0), 8, false) }.isFailure)
        assertTrue(runCatching { past.addSet(workout, "bench", 2, both, 10, 0) }.isFailure)
        // The plain set goes in first, so the workout is half written when the other fails.
        val missed = listOf(MissedSet(Weight(40_000), 10), MissedSet(both, 8))
        val added =
            MissedWorkout(
                "added",
                "pull",
                LocalDate.parse("2026-12-01"),
                null,
                listOf(MissedExercise("bench", Plan(), missed, 0))
            )
        assertTrue(runCatching { past.add(added) }.isFailure)

        assertEquals(rows, database.rows())
    }
}
