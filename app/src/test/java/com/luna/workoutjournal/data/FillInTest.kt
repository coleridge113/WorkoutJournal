package com.luna.workoutjournal.data

import com.luna.workoutjournal.data.db.PlaylistExerciseEntity
import com.luna.workoutjournal.data.db.WorkoutEntity
import com.luna.workoutjournal.domain.DayWorkout
import com.luna.workoutjournal.domain.DraftExercise
import com.luna.workoutjournal.domain.DraftSet
import com.luna.workoutjournal.domain.HeatLevel
import com.luna.workoutjournal.domain.MissedExercise
import com.luna.workoutjournal.domain.MissedSet
import com.luna.workoutjournal.domain.MissedWorkout
import com.luna.workoutjournal.domain.PastDraft
import com.luna.workoutjournal.domain.Plan
import com.luna.workoutjournal.domain.PlaylistWorkout
import com.luna.workoutjournal.domain.Weight
import com.luna.workoutjournal.domain.lastDoneBefore
import com.luna.workoutjournal.domain.rateWorkout
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private val DAY = LocalDate.of(2026, 12, 20)

class FillInTest : WorkoutRepositoryFixture() {
    private val results = RoomResultRepository(database) { zone }
    private val past = RoomPastWorkoutRepository(database, { now }, { zone })

    /** A workout on [day] with these bench sets, unfinished unless [finished]. */
    private suspend fun logged(
        id: String,
        day: LocalDate,
        vararg weights: Long,
        playlistId: String = "pull",
        finished: Boolean = true,
        hour: Int = 12,
        warmUp: Long? = null
    ) {
        val start = day.atTime(hour, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        val volume = weights.sum() * 10
        workouts.insert(
            if (finished) {
                WorkoutEntity(
                    id,
                    playlistId,
                    day,
                    start,
                    start,
                    volume,
                    null,
                    HeatLevel.THREE
                )
            } else {
                WorkoutEntity(id, playlistId, day, start)
            }
        )
        include(id, "bench")
        warmUp?.let { add(id, "bench", it, 3, warmUp = true) }
        weights.forEach { add(id, "bench", it, 10) }
    }

    private suspend fun fillIn(playlistId: String = "pull") =
        results.fillIn(playlistId, DAY, "added")!!

    private fun DraftExercise.weights() = sets.map { it.weight?.grams }

    private suspend fun entry(
        exerciseId: String,
        position: Int,
        sets: Int = 3,
        reps: Int? = 8,
        weightGrams: Long? = null
    ) = database.playlistDao().insert(
        PlaylistExerciseEntity(
            exerciseId,
            "pull",
            exerciseId,
            position,
            sets,
            reps,
            weightGrams
        )
    )

    // R8

    @Test
    fun `it is filled in from the last finished workout before the day`() = test {
        logged("older", DAY.minusDays(9), 30_000)
        logged("last", DAY.minusDays(4), 40_000, 42_500, warmUp = 90_000)
        logged("on the day", DAY, 50_000, hour = 8)
        logged("after", DAY.plusDays(2), 60_000)
        logged("unfinished", DAY.minusDays(1), 70_000, finished = false)
        logged("other", DAY.minusDays(1), 80_000, playlistId = "push")

        val filled = fillIn()

        assertEquals(DAY.minusDays(4), filled.lastDate)
        assertEquals(listOf(40_000L, 42_500L), filled.exercises.single().weights())
        assertEquals(listOf(10, 10), filled.exercises.single().sets.map { it.reps })
    }

    @Test
    fun `a picked exercise is filled from its last time before the day, anywhere`() = test {
        logged("older", DAY.minusDays(9), 30_000)
        logged("last", DAY.minusDays(4), 40_000, playlistId = "push", warmUp = 90_000)
        logged("on the day", DAY, 50_000, hour = 8)
        logged("after", DAY.plusDays(2), 60_000)
        logged("unfinished", DAY.minusDays(1), 70_000, finished = false)
        // Only warm-ups of it, after its last working set.
        logged("warm-ups", DAY.minusDays(2), warmUp = 90_000)

        val picked = results.lastSets(listOf("bench"), DAY).single()

        assertEquals(listOf(40_000L), picked.weights())
        assertEquals("Bench", picked.name)
        assertEquals(Plan(), picked.plan)
    }

    @Test
    fun `picked exercises never done get three sets of 10, in the order picked`() = test {
        val picked = results.lastSets(listOf("pullup", "bench", "row"), DAY)

        assertEquals(listOf("pullup", "bench", "row"), picked.map { it.exerciseId })
        assertEquals(List(3) { DraftSet(Weight(0), 10) }, picked[0].sets)
        assertEquals(List(3) { DraftSet(null, 10) }, picked[1].sets)
        assertNull(picked[2].sharePercent)
    }

    @Test
    fun `the playlist's exercises and order now are used`() = test {
        logged("last", DAY.minusDays(4), 40_000)
        // Done then, and since removed from the playlist.
        include("last", "row")
        add("last", "pullup", 5_000, 6)
        entry("pullup", 1, sets = 2, reps = null)

        val filled = fillIn().exercises

        assertEquals(listOf("bench", "pullup"), filled.map { it.exerciseId })
        assertEquals(listOf(DraftSet(Weight(5_000), 6)), filled[1].sets)
        assertEquals(Plan(3, 8, 40_000), filled[0].plan)
    }

    @Test
    fun `one added since or skipped last time gets its plan, weights blank`() = test {
        logged("last", DAY.minusDays(4), 40_000)
        // Listed then with no sets of it.
        include("last", "row")
        exercise("curl")
        entry("row", 1, sets = 2, reps = null)
        entry("curl", 2, sets = 2, reps = 6, weightGrams = 15_000)
        entry("pullup", 3, sets = 1, weightGrams = 5_000)

        val filled = fillIn().exercises

        assertEquals(List(2) { DraftSet(null, 10) }, filled[1].sets)
        assertEquals(List(2) { DraftSet(null, 6) }, filled[2].sets)
        assertEquals(listOf(DraftSet(Weight(0), 8)), filled[3].sets)
    }

    @Test
    fun `a playlist never done before is all plan`() = test {
        logged("after", DAY.plusDays(2), 60_000)

        val filled = fillIn()

        assertNull(filled.lastDate)
        assertEquals("Pull day", filled.playlistName)
        assertEquals(70_000L, filled.bodyWeightGrams)
        assertEquals(List(3) { DraftSet(null, 8) }, filled.exercises.single().sets)
    }

    @Test
    fun `a deleted playlist can still be filled in, a missing one can't`() = test {
        database.playlistDao().hide("pull", 1)

        assertEquals("Pull day", fillIn().playlistName)
        assertNull(results.fillIn("none", DAY, "added"))
    }

    @Test
    fun `the level shown is the one saving gives`() = test {
        logged("a", DAY.minusDays(9), 40_000)
        logged("b", DAY.minusDays(6), 50_000)
        logged("c", DAY.minusDays(3), 60_000)
        logged("that evening", DAY, 70_000, hour = 20)
        logged("after", DAY.plusDays(1), 200_000)
        val filled = fillIn()
        val draft = PastDraft(filled.exercises, filled.bodyWeightGrams)
        val shown = rateWorkout(draft.volumeGrams, filled.earlierVolumes)

        past.add(
            MissedWorkout(
                "added",
                "pull",
                DAY,
                draft.bodyWeightGrams,
                draft.exercises.map { exercise ->
                    MissedExercise(
                        exercise.exerciseId,
                        exercise.plan,
                        exercise.sets.map { MissedSet(it.weight!!, it.reps) },
                        exercise.sharePercent!!
                    )
                }
            )
        )

        val saved = workouts.get("added")!!
        assertEquals(shown.usualGrams, saved.usualGrams)
        assertEquals(shown.level, saved.level)
        assertEquals(4, filled.earlierVolumes.size)
    }

    @Test
    fun `last done is the latest start before the day, by playlist`() {
        fun done(playlistId: String, day: LocalDate) = PlaylistWorkout(
            playlistId,
            DayWorkout("$playlistId $day", day, playlistId, 1, HeatLevel.THREE)
        )
        // The latest start first, as the history is.
        val history =
            listOf(
                done("pull", DAY.plusDays(1)),
                done("push", DAY),
                done("pull", DAY.minusDays(2)),
                done("pull", DAY.minusDays(5))
            )

        assertEquals(mapOf("pull" to DAY.minusDays(2)), lastDoneBefore(history, DAY))
    }
}
