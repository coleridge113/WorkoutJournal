package com.luna.workoutjournal.data

import com.luna.workoutjournal.data.db.ExerciseEntity
import com.luna.workoutjournal.data.db.PlaylistExerciseEntity
import com.luna.workoutjournal.data.db.rows
import com.luna.workoutjournal.domain.SetValues
import com.luna.workoutjournal.domain.StartResult
import com.luna.workoutjournal.domain.Weight
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Workouts that hold an exercise deleted since. */
class DeletedExerciseWorkoutTest : WorkoutRepositoryFixture() {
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
}
