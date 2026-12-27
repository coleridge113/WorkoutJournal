package com.luna.workoutjournal.data

import com.luna.workoutjournal.domain.DayWorkout
import com.luna.workoutjournal.domain.HeatLevel
import com.luna.workoutjournal.domain.Plan
import com.luna.workoutjournal.domain.SetBasis
import com.luna.workoutjournal.domain.WorkoutSet
import com.luna.workoutjournal.domain.setBasis
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PastWorkoutRepositoryTest : WorkoutRepositoryFixture() {
    private val past = RoomPastWorkoutRepository(database)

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
}
