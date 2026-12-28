package com.luna.workoutjournal.data

import com.luna.workoutjournal.domain.FinishResult
import com.luna.workoutjournal.domain.FinishedWorkout
import com.luna.workoutjournal.domain.LiftHistory
import com.luna.workoutjournal.domain.LiftTrend
import com.luna.workoutjournal.domain.MuscleSets
import com.luna.workoutjournal.domain.Plan
import com.luna.workoutjournal.domain.PreFill
import com.luna.workoutjournal.domain.SetValues
import com.luna.workoutjournal.domain.Weight
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** No figure the app shows counts a warm-up. */
class WarmUpsDontCountTest : WorkoutRepositoryFixture() {
    private val results = RoomResultRepository(database) { zone }

    /** Everything worked out from a history, without the random ids. */
    private data class Figures(
        val liveVolume: Long?,
        val earlierVolumes: List<Long>,
        val sets: List<List<SetValues>>,
        val lastTimeSets: List<List<SetValues>>,
        val lastTimePlan: List<Plan?>,
        val preFills: List<PreFill>,
        val finished: FinishResult,
        val result: FinishedWorkout,
        val records: List<String>,
        val month: List<String>,
        val history: List<String>,
        val lifts: List<LiftTrend>,
        val liftPages: List<LiftHistory>,
        val muscleSets: MuscleSets,
        val pastSets: List<List<SetValues>>,
        val correctedVolume: Long
    )

    private class History : WorkoutRepositoryFixture() {
        private val results = RoomResultRepository(database) { zone }
        private val past = RoomPastWorkoutRepository(database, { now }, { zone })

        /**
         * Six finished pull days of bench and pull-ups, and a seventh still open
         * when it is first looked at. With [warmUps], each exercise has a heavy
         * one before and after its working sets.
         */
        fun figures(warmUps: Boolean): Figures {
            var figures: Figures? = null
            test {
                suspend fun exercise(workout: String, id: String, weight: Long, reps: Int) {
                    if (warmUps) add(workout, id, 500_000, 20, warmUp = true)
                    add(workout, id, weight, reps)
                    add(workout, id, weight + 2_500, reps - 2)
                    if (warmUps) add(workout, id, 600_000, 20, warmUp = true)
                }

                suspend fun day(number: Long): String {
                    later()
                    val id = started()
                    include(id, "pullup")
                    exercise(id, "bench", 40_000 + number * 2_500, 10)
                    exercise(id, "pullup", number * 1_000, 8)
                    return id
                }

                (1L..6L).forEach { repository.finish(day(it)) }
                val open = day(7)
                val detail = detail(open)!!
                val preFills = detail.exercises.map { preFill(open, it.exerciseId) }
                val finished = repository.finish(open)
                val result = results.result(open)!!
                val records = results.records.first().getValue("pull")
                val month = results.month(YearMonth.of(2027, 1)).first() +
                    results.month(YearMonth.of(2026, 12)).first()
                val history = results.history.first()
                val lifts = results.lifts.first()
                val liftPages =
                    listOf("bench", "pullup").map { exercise ->
                        val lift = results.lift(exercise).first()!!
                        lift.copy(sessions = lift.sessions.map { it.copy(workoutId = "") })
                    }
                val muscleSets = results.muscleSets(LocalDate.parse("2026-01-01")).first()
                val shown = past.workout(open).first()!!
                // A fix works the volume out again.
                past.correctSet(shown.exercises.first().sets.first().id, Weight(45_000), 10, false)
                figures =
                    Figures(
                        liveVolume = detail.volumeGrams,
                        earlierVolumes = detail.earlierVolumes,
                        sets =
                            detail.exercises.map { entry ->
                                entry.sets.map {
                                    SetValues(
                                        it.setNumber,
                                        it.weight,
                                        it.reps,
                                        it.sharePercent
                                    )
                                }
                            },
                        lastTimeSets = detail.exercises.map { it.lastTimeSets },
                        lastTimePlan = detail.exercises.map { it.lastTimePlan },
                        preFills = preFills,
                        finished = finished,
                        result = result,
                        records = listOf(records.copyWithoutIds()),
                        month = month.map { it.copy(id = "").toString() },
                        history = history.map { it.workout.copy(id = "").toString() },
                        lifts = lifts,
                        liftPages = liftPages,
                        muscleSets = muscleSets,
                        pastSets =
                            shown.exercises.map { entry ->
                                entry.sets.map {
                                    SetValues(
                                        it.setNumber,
                                        it.weight,
                                        it.reps,
                                        it.sharePercent
                                    )
                                }
                            },
                        correctedVolume = workouts.get(open)!!.volumeGrams!!
                    )
            }
            close()
            return figures!!
        }

        private fun com.luna.workoutjournal.domain.PlaylistRecord.copyWithoutIds() =
            copy(recent = recent.map { it.copy(id = "") }).toString()
    }

    @Test
    fun `a history with heavy warm-ups adds up to the same as without`() {
        val without = History().figures(warmUps = false)
        val with = History().figures(warmUps = true)

        assertEquals(without, with)
    }

    /** A finished pull day with a bench warm-up of [weightGrams] and no bench set. */
    private suspend fun warmedUpOnly(weightGrams: Long) {
        later()
        val id = started()
        include(id, "pullup")
        add(id, "bench", weightGrams, 10, warmUp = true)
        add(id, "pullup", 0, 5)
        repository.finish(id)
    }

    @Test
    fun `last time was warm-ups only, so the workout before it is used`() = test {
        bench(40_000)
        warmedUpOnly(20_000)
        later()

        val bench = detail(started())!!.exercises.single()

        assertEquals(listOf(SetValues(1, Weight(40_000), 10, 0)), bench.lastTimeSets)
    }

    @Test
    fun `a session of only warm-ups is a missed one`() = test {
        bench(40_000)
        warmedUpOnly(20_000)
        later()

        val bench = detail(started())!!.exercises.single()

        assertNull(bench.lastTimePlan)
        assertEquals(listOf(SetValues(1, Weight(40_000), 10, 0)), bench.lastTimeSets)
    }

    @Test
    fun `a session of warm-ups isn't one of a lift's five`() = test {
        (1L..6L).forEach { bench(it * 10_000) }
        warmedUpOnly(500_000)

        val lift = results.lifts.first().single { it.exerciseId == "bench" }

        assertEquals((2L..6L).map { it * 10_000 }, lift.values)
    }

    @Test
    fun `an exercise only ever warmed up counts as never logged`() = test {
        warmedUpOnly(40_000)
        later()

        val bench = detail(started())!!.exercises.single()

        assertEquals(emptyList<SetValues>(), bench.lastTimeSets)
        assertEquals(listOf("pullup"), results.lifts.first().map { it.exerciseId })
    }

    @Test
    fun `a session of warm-ups isn't on a lift's page`() = test {
        bench(40_000)
        warmedUpOnly(500_000)

        val lift = results.lift("bench").first()!!

        assertEquals(listOf(40_000L), lift.sessions.single().sets.map { it.weight.grams })
    }
}
