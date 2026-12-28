package com.luna.workoutjournal.data

import androidx.sqlite.SQLiteException
import com.luna.workoutjournal.data.db.ExerciseEntity
import com.luna.workoutjournal.data.db.PlaylistExerciseEntity
import com.luna.workoutjournal.data.db.rows
import com.luna.workoutjournal.domain.Weight
import com.luna.workoutjournal.ui.workout.replacement
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Changing today's list: adding, swapping and removing. */
class TodaysListTest : WorkoutRepositoryFixture() {
    /** Bench, pull-up and curl in today's list. */
    private suspend fun three(): String {
        exercise("curl")
        exercise("dip")
        val workout = started()
        include(workout, "pullup")
        include(workout, "curl")
        return workout
    }

    @Test
    fun `today's exercise ids are gone once the workout is finished`() = test {
        val workout = started()
        log(workout, "bench", 40_000, 10)
        assertEquals(setOf("bench"), repository.exerciseIds(workout).first())

        repository.finish(workout)

        assertEquals(emptySet<String>(), repository.exerciseIds(workout).first())
    }

    @Test
    fun `adding goes to the end of today's list only`() = test {
        exercise("curl", share = null)
        val workout = started()

        assertTrue(
            repository.addExercises(
                workout,
                listOf("curl", "bench", "pullup", "curl"),
                mapOf("curl" to 0)
            )
        )

        assertEquals(listOf("bench", "curl", "pullup"), list(workout))
        assertEquals(listOf(0, 1, 2), workouts.exercises(workout).map { it.position })
        val added = workouts.exercises(workout)[1]
        assertEquals(3, added.plannedSets)
        assertEquals(10, added.plannedReps)
        assertNull(added.plannedWeightGrams)
        assertNull(added.restSeconds)
        assertEquals(0, share("curl"))
        assertEquals(1, database.playlistDao().exercises("pull").size)
    }

    @Test
    fun `adding with an unknown share changes nothing`() = test {
        exercise("curl", share = null)
        val workout = started()

        assertFalse(
            repository.addExercises(workout, listOf("curl", "row"), mapOf("curl" to 50))
        )

        assertEquals(listOf("bench"), list(workout))
        assertNull(share("curl"))
    }

    @Test
    fun `swapping before any set takes the old one's place`() = test {
        val workout = three()
        exercise("new", share = null)
        database.playlistDao().insert(
            PlaylistExerciseEntity("second-entry", "push", "pullup", 1, 4, 6, 10_000, 45)
        )
        val push = started("push")

        assertTrue(repository.swapExercise(push, "pullup", "new", mapOf("new" to 30)))

        assertEquals(listOf("bench", "new"), list(push))
        val new = workouts.exercises(push)[1]
        assertEquals(1, new.position)
        assertEquals(4, new.plannedSets)
        assertEquals(6, new.plannedReps)
        assertNull(new.plannedWeightGrams)
        assertEquals(45, new.restSeconds)
        assertEquals(30, share("new"))
        assertEquals(2, database.playlistDao().exercises("push").size)
    }

    @Test
    fun `swapping after some sets keeps the old one and gives the new one the rest`() = test {
        val workout = three()
        log(workout, "pullup", 0, 8)

        assertTrue(repository.swapExercise(workout, "pullup", "dip", emptyMap()))

        assertEquals(listOf("bench", "pullup", "dip", "curl"), list(workout))
        val entries = workouts.exercises(workout)
        assertEquals(listOf(0, 1, 2, 3), entries.map { it.position })
        assertEquals(listOf(3, 1, 2, 3), entries.map { it.plannedSets })
        assertEquals(1, workouts.sets(workout).size)
    }

    @Test
    fun `refuses a swap with every set done`() = test {
        val workout = three()
        repeat(3) { log(workout, "bench", 60_000, 10) }
        val before = workouts.exercises(workout)

        assertFalse(repository.swapExercise(workout, "bench", "dip", emptyMap()))
        log(workout, "bench", 60_000, 10)
        assertFalse(repository.swapExercise(workout, "bench", "dip", emptyMap()))

        assertEquals(before, workouts.exercises(workout))
    }

    @Test
    fun `refuses a swap for one already there, of one that isn't, or unknown`() = test {
        val workout = three()
        val before = workouts.exercises(workout)

        assertFalse(repository.swapExercise(workout, "bench", "curl", emptyMap()))
        assertFalse(repository.swapExercise(workout, "bench", "bench", emptyMap()))
        assertFalse(repository.swapExercise(workout, "dip", "row", mapOf("row" to 50)))
        assertFalse(repository.swapExercise(workout, "bench", "row", emptyMap()))

        assertEquals(before, workouts.exercises(workout))
        assertNull(share("row"))
    }

    @Test
    fun `a swap that fails partway changes nothing`() = test {
        val workout = three()
        log(workout, "pullup", 0, 8)
        val before = workouts.exercises(workout)
        fail("INSERT ON workout_exercise")

        val failures =
            listOf("bench", "pullup").map { old ->
                runCatching {
                    repository.swapExercise(workout, old, "row", mapOf("row" to 50))
                }.exceptionOrNull()?.javaClass
            }

        assertEquals(List(2) { SQLiteException::class.java }, failures)
        assertEquals(before, workouts.exercises(workout))
        assertNull(share("row"))
    }

    @Test
    fun `removing takes an exercise out of today's list`() = test {
        val workout = three()

        assertTrue(repository.removeExercise(workout, "pullup"))
        assertEquals(listOf("bench", "curl"), list(workout))

        assertTrue(repository.addExercises(workout, listOf("dip"), emptyMap()))
        assertEquals(listOf(0, 2, 3), workouts.exercises(workout).map { it.position })
    }

    @Test
    fun `refuses removing one with sets, the last one or one not there`() = test {
        val workout = started()
        assertFalse(repository.removeExercise(workout, "bench"))

        include(workout, "pullup")
        log(workout, "bench", 60_000, 10)

        assertFalse(repository.removeExercise(workout, "bench"))
        assertFalse(repository.removeExercise(workout, "nothing"))
        assertEquals(listOf("bench", "pullup"), list(workout))
    }

    @Test
    fun `the list of a finished workout can't be changed`() = test {
        val workout = three()
        log(workout, "bench", 60_000, 10)
        repository.finish(workout)

        assertRefused { repository.addExercises(workout, listOf("dip"), emptyMap()) }
        assertRefused { repository.swapExercise(workout, "curl", "dip", emptyMap()) }
        assertRefused { repository.removeExercise(workout, "curl") }

        assertEquals(listOf("bench", "pullup", "curl"), list(workout))
    }

    /** Every set's exercise, which must each be in today's list to be seen. */
    private suspend fun everySetIsListed(workout: String) =
        assertTrue(list(workout).containsAll(workouts.sets(workout).map { it.exerciseId }))

    @Test
    fun `swapping after warm-ups keeps the old one with no sets planned`() = test {
        val workout = three()
        assertTrue(repository.logSet(workout, "pullup", 1, Weight(0), 5, warmUp = true))
        val before = detail(workout)!!

        assertTrue(repository.swapExercise(workout, "pullup", "dip", emptyMap()))

        assertEquals(listOf("bench", "pullup", "dip", "curl"), list(workout))
        assertEquals(listOf(3, 0, 3, 3), workouts.exercises(workout).map { it.plannedSets })
        everySetIsListed(workout)
        // The screen moves on to the new one.
        assertEquals("dip", before.replacement("pullup", detail(workout)!!))

        repository.undoLastSet(workout)
        assertTrue(repository.removeExercise(workout, "pullup"))
        assertEquals(listOf("bench", "dip", "curl"), list(workout))
    }

    @Test
    fun `a swap counts the working sets, and warm-ups stay with the old one`() = test {
        val workout = three()
        assertTrue(repository.logSet(workout, "pullup", 1, Weight(0), 5, warmUp = true))
        log(workout, "pullup", 0, 8)

        assertTrue(repository.swapExercise(workout, "pullup", "dip", emptyMap()))

        assertEquals(listOf(3, 1, 2, 3), workouts.exercises(workout).map { it.plannedSets })
        assertFalse(repository.removeExercise(workout, "pullup"))
        everySetIsListed(workout)
    }

    @Test
    fun `a deleted exercise is not added to today's list`() = test {
        exercise("curl", share = null)
        database.exerciseDao().update(
            ExerciseEntity("curl", "curl", "biceps", "cable", null, hiddenAt = 1)
        )
        val workout = started()

        assertTrue(repository.addExercises(workout, listOf("curl", "pullup"), emptyMap()))

        assertEquals(listOf("bench", "pullup"), list(workout))
    }

    @Test
    fun `a deleted exercise is not swapped in, and nothing changes`() = test {
        database.exerciseDao().insert(
            ExerciseEntity("curl", "curl", "biceps", "cable", null, hiddenAt = 1)
        )
        val workout = started()
        log(workout, "bench", 40_000, 10)
        val rows = database.rows()

        assertFalse(repository.swapExercise(workout, "bench", "curl", mapOf("curl" to 50)))

        assertEquals(rows, database.rows())
    }
}
