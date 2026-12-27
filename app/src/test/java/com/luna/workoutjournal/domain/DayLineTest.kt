package com.luna.workoutjournal.domain

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DayLineTest {
    private val today = LocalDate.parse("2026-12-27")
    private val yesterday = today.minusDays(1)

    private fun workout(
        volumeGrams: Long = 6_000_000,
        usualGrams: Long? = null,
        level: HeatLevel = HeatLevel.THREE,
        date: LocalDate = today,
        id: String = "a"
    ) = DayWorkout(id, date, "Pull day", volumeGrams, level, usualGrams)

    private fun day(
        date: LocalDate = today,
        time: DayTime = DayTime.TODAY,
        workouts: List<DayWorkout> = emptyList()
    ) = DaySquare(date, workouts.maxOfOrNull { it.level }, workouts, time)

    private fun done(workout: DayWorkout) =
        dayLines(day(workouts = listOf(workout)), null).single() as DayLine.Done

    @Test
    fun `a past day without workouts is a rest day`() {
        val day = day(yesterday, DayTime.PAST)

        assertEquals(listOf(DayLine.Rest), dayLines(day, null))
    }

    @Test
    fun `today without workouts`() {
        assertEquals(listOf(DayLine.TodayEmpty), dayLines(day(), null))
    }

    @Test
    fun `today with an unfinished workout`() {
        assertEquals(listOf(DayLine.TodayUnfinished), dayLines(day(), today))
    }

    @Test
    fun `a day ahead`() {
        val day = day(today.plusDays(2), DayTime.FUTURE)

        assertEquals(listOf(DayLine.Ahead), dayLines(day, null))
    }

    @Test
    fun `two workouts are listed in the order given`() {
        val first = workout(id = "a")
        val second = workout(id = "b")

        val lines = dayLines(day(workouts = listOf(first, second)), null)

        assertEquals(listOf(first, second), lines.map { (it as DayLine.Done).workout })
    }

    @Test
    fun `a finished workout takes the place of the unfinished one`() {
        val finished = workout()

        val lines = dayLines(day(workouts = listOf(finished)), today)

        assertEquals(listOf(DayLine.Done(finished, null, newBest = false)), lines)
    }

    @Test
    fun `a workout left unfinished yesterday leaves both days empty`() {
        assertEquals(
            listOf(DayLine.Rest),
            dayLines(day(yesterday, DayTime.PAST), yesterday)
        )
        assertEquals(listOf(DayLine.TodayEmpty), dayLines(day(), yesterday))
    }

    @Test
    fun `above, below and the same as the usual`() {
        val usual = 6_000_000L

        assertEquals(
            ResultLine.AboveUsual(5),
            done(workout(6_300_000, usual, HeatLevel.FOUR)).comparison
        )
        assertEquals(
            ResultLine.BelowUsual(5),
            done(workout(5_700_000, usual, HeatLevel.ONE)).comparison
        )
        assertEquals(ResultLine.SameAsUsual, done(workout(usual, usual)).comparison)
    }

    @Test
    fun `no comparison without a usual`() {
        assertEquals(null, done(workout()).comparison)
    }

    @Test
    fun `a new best is marked, even at 0 percent`() {
        val best = done(workout(6_600_000, 6_000_000, HeatLevel.NEW_BEST))
        val barely = done(workout(6_000_100, 6_000_000, HeatLevel.NEW_BEST))

        assertEquals(ResultLine.AboveUsual(10), best.comparison)
        assertEquals(true, best.newBest)
        assertEquals(ResultLine.SameAsUsual, barely.comparison)
        assertEquals(true, barely.newBest)
    }

    @Test
    fun `a usual of 0 compares as the same`() {
        assertEquals(ResultLine.SameAsUsual, done(workout(100, 0)).comparison)
    }

    @Test
    fun `the percent agrees with the color levels of the rules`() {
        // Volume, usual and previous best in kg, then the percent shown.
        val rows =
            listOf(
                listOf(9_900L, 10_500L, 11_300L) to ResultLine.BelowUsual(6),
                listOf(6_120L, 6_400L, 6_700L) to ResultLine.BelowUsual(4),
                listOf(5_610L, 5_600L, 6_000L) to ResultLine.SameAsUsual,
                listOf(11_250L, 10_500L, 11_300L) to ResultLine.AboveUsual(7),
                listOf(6_050L, 5_600L, 6_000L) to ResultLine.AboveUsual(8)
            )

        rows.forEach { (kg, expected) ->
            val (volume, usual) = kg

            assertEquals(expected, compareWithUsual(volume * 1_000, usual * 1_000))
        }
    }

    @Test
    fun `a workout is compared with its usual, if it has one`() {
        assertEquals(
            ResultLine.AboveUsual(20),
            workout(volumeGrams = 6_000_000, usualGrams = 5_000_000).comparison
        )
        assertNull(workout().comparison)
    }
}
