package com.luna.workoutjournal.data

import androidx.room3.useReaderConnection
import com.luna.workoutjournal.data.db.SettingsEntity
import com.luna.workoutjournal.data.db.WorkoutEntity
import com.luna.workoutjournal.domain.DayWorkout
import com.luna.workoutjournal.domain.HeatLevel
import com.luna.workoutjournal.domain.Plan
import com.luna.workoutjournal.domain.SetBasis
import com.luna.workoutjournal.domain.SetValues
import com.luna.workoutjournal.domain.WorkoutSet
import com.luna.workoutjournal.domain.setBasis
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PastWorkoutRepositoryTest : WorkoutRepositoryFixture() {
    private val past = RoomPastWorkoutRepository(database) { now }

    /** A finished pull day with two bench sets. */
    private suspend fun finishedPull(): String {
        val id = started()
        log(id, "bench", 40_000, 10)
        log(id, "bench", 42_500, 8)
        repository.finish(id)
        return id
    }

    private fun set(number: Int, bodyWeightGrams: Long, sharePercent: Int, sequence: Int = number) =
        WorkoutSet("set $sequence", number, 0, 10, bodyWeightGrams, sharePercent, 0, sequence)

    private val results = RoomResultRepository(database)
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
        past.correctSet(setsOf(workout).first().id, weightGrams, reps)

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
        assertEquals(listOf(40_000L, 42_500L), bench.sets.map { it.weightGrams })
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
            changesDuring { past.correctSet(first.id, 55_000, 11) }
        )

        val added = changesDuring { assertTrue(past.addSet(target, "bench", 3, 1_000, 10)) }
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
            { past.correctSet(set, 55_000, 10) },
            { past.addSet(target, "bench", 3, 55_000, 10) },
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
            changesDuring { past.correctSet(set.id, set.weightGrams, set.reps) }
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
        assertTrue(past.addSet(target, "bench", 2, 50_000, 10))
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

        assertTrue(past.addSet(target, "pullup", 1, 5_000, 6))
        assertFalse(past.addSet(target, "pullup", 1, 5_000, 6))
        assertFalse(past.addSet(target, "pullup", 3, 5_000, 6))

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

        assertTrue(past.addSet(target, "bench", 2, 40_000, 10))
        assertTrue(past.addSet(target, "pullup", 1, 0, 10))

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
                assertRefused { past.addSet(target, "pullup", 1, 0, 10) }
                assertRefused { past.addSet(target, "row", 1, 0, 10) }
                exercise("fly")
                assertRefused { past.addSet(target, "fly", 1, 0, 10) }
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
                assertRefused { past.correctSet(set, 40_000, 0) }
                assertRefused { past.correctSet(set, -1, 10) }
                assertRefused { past.addSet(target, "bench", 2, 40_000, 0) }
                assertRefused { past.addSet(target, "bench", 2, -1, 10) }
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
                assertRefused { past.correctSet(set, 50_000, 10) }
                assertRefused { past.correctSet(set, 40_000, 10) }
                assertRefused { past.addSet(open, "bench", 3, 40_000, 10) }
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
                assertRefused { past.correctSet("gone", 40_000, 10) }
                assertRefused { past.removeSet("gone") }
                assertRefused { past.addSet("gone", "bench", 1, 40_000, 10) }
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
        assertEquals(listOf(SetValues(1, 65_000, 8)), entry.lastTimeSets)
        assertEquals(520_000L, detail(open)!!.earlierVolumes.first())
        assertEquals(listOf(20_000L), entry.sets.map { it.weightGrams })
        later(60)
        repository.finish(open)
        val result = results.result(open)!!
        assertEquals(520_000L, result.previousVolumeGrams)
        assertEquals(listOf(SetValues(1, 65_000, 8)), result.exercises.single().lastTimeSets)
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
            listOf(SetValues(1, 45_000, 10)),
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

        assertEquals(listOf(40_000L), bench.sets.map { it.weightGrams })
        assertEquals(listOf(20_000L), bench.warmUps.map { it.weightGrams })
        assertEquals(emptyList<WorkoutSet>(), pullup.sets)
        // Warmed up only, and that is still what its missed set counts.
        assertEquals(SetBasis(70_000, 100), pullup.basis)
    }

    @Test
    fun `the last set of an exercise is the last logged, whatever its number`() {
        val sets = listOf(set(3, 66_000, 80, sequence = 1), set(1, 68_000, 90, sequence = 2))

        assertEquals(SetBasis(68_000, 90), setBasis(sets, sets, 100, 75_000))
    }
}
