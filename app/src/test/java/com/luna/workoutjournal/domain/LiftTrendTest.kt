package com.luna.workoutjournal.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LiftTrendTest {
    /** A set of the workout that started on [day]. */
    private fun set(
        day: Int,
        weightGrams: Long,
        reps: Int = 8,
        exercise: String = "Bench",
        sharePercent: Int = 0
    ) = LiftSet(
        exercise.lowercase(),
        exercise,
        "w$day",
        day.toLong(),
        weightGrams,
        reps,
        sharePercent
    )

    private fun trend(vararg sets: LiftSet) = liftTrends(sets.toList()).single()

    @Test
    fun `up, down and no change compare the latest with the oldest`() {
        assertEquals(5_000L, trend(set(1, 60_000), set(2, 70_000), set(3, 65_000)).change)
        assertEquals(-2_500L, trend(set(1, 60_000), set(2, 57_500)).change)
        assertEquals(0L, trend(set(1, 60_000, 5), set(2, 60_000, 9)).change)
    }

    @Test
    fun `one session has no change`() {
        val trend = trend(set(1, 60_000))

        assertEquals(listOf(60_000L), trend.values)
        assertNull(trend.change)
    }

    @Test
    fun `a session counts its heaviest set, not its last, oldest first`() {
        val trend = trend(set(2, 70_000), set(2, 50_000), set(1, 40_000), set(1, 30_000))

        assertEquals(listOf(40_000L, 70_000L), trend.values)
        assertFalse(trend.countsReps)
    }

    @Test
    fun `with no weight anywhere, the most reps in one set count`() {
        val trend = trend(set(1, 0, 8), set(2, 0, 12), set(2, 0, 10))

        assertTrue(trend.countsReps)
        assertEquals(listOf(8L, 12L), trend.values)
        assertEquals(4L, trend.change)
    }

    @Test
    fun `weight in one of five sessions compares weights from 0`() {
        val trend = trend(set(1, 0), set(2, 0), set(3, 0), set(4, 0), set(5, 5_000))

        assertFalse(trend.countsReps)
        assertEquals(listOf(0L, 0L, 0L, 0L, 5_000L), trend.values)
        assertEquals(5_000L, trend.change)
    }

    @Test
    fun `weight added to a body-weight move is marked by the latest heaviest set`() {
        assertTrue(trend(set(1, 10_000, sharePercent = 100)).addedToBodyWeight)
        assertFalse(trend(set(1, 10_000)).addedToBodyWeight)
    }

    @Test
    fun `the latest session comes first, and one workout's exercises go A to Z`() {
        val trends =
            liftTrends(
                listOf(
                    set(1, 40_000, exercise = "Curl"),
                    set(2, 40_000, exercise = "Squat"),
                    set(2, 40_000, exercise = "deadlift")
                )
            )

        assertEquals(listOf("deadlift", "Squat", "Curl"), trends.map { it.name })
    }

    @Test
    fun `chart points spread over the width, the highest at the top`() {
        assertEquals(
            listOf(ChartPoint(0f, 0f), ChartPoint(1f, 1f)),
            chartPoints(listOf(10, 20))
        )
        assertEquals(
            listOf(
                ChartPoint(0f, 0.5f),
                ChartPoint(0.25f, 1f),
                ChartPoint(0.5f, 0f),
                ChartPoint(0.75f, 0.5f),
                ChartPoint(1f, 0.5f)
            ),
            chartPoints(listOf(20, 30, 10, 20, 20))
        )
    }

    @Test
    fun `equal values give a level line in the middle`() {
        assertEquals(
            listOf(ChartPoint(0f, 0.5f), ChartPoint(1f, 0.5f)),
            chartPoints(listOf(7, 7))
        )
    }

    @Test
    fun `one value is a dot on the right`() {
        assertEquals(listOf(ChartPoint(1f, 0.5f)), chartPoints(listOf(7)))
    }

    private fun lift(vararg values: Long, countsReps: Boolean = false) =
        LiftTrend("bench", "Bench", countsReps, values.toList(), addedToBodyWeight = false)

    @Test
    fun `weights too close to tell apart are no change, and the line is level`() {
        listOf(
            WeightUnit.LBS to lift(62_500, 62_505),
            WeightUnit.KG to lift(63_503, 63_500)
        ).forEach { (unit, lift) ->
            val shown = lift.shownIn(unit)

            assertEquals(0L, shown.change)
            assertEquals(shown.values.first(), shown.values.last())
        }
    }

    @Test
    fun `weights are compared as shown, and reps are left alone`() {
        assertEquals(listOf(1_378L, 1_400L), lift(62_500, 63_503).shownIn(WeightUnit.LBS).values)
        assertEquals(listOf(6_250L, 6_350L), lift(62_500, 63_503).shownIn(WeightUnit.KG).values)

        val reps = lift(8, 10, countsReps = true)
        assertEquals(reps, reps.shownIn(WeightUnit.LBS))
    }

    @Test
    fun `only sets of the latest kind are compared`() {
        // The plain session between is left out.
        val trend =
            trend(
                set(1, 10_000, sharePercent = 100),
                set(2, 40_000),
                set(3, 12_500, sharePercent = 50)
            )

        assertEquals(listOf(10_000L, 12_500L), trend.values)
        assertEquals(2_500L, trend.change)
        assertTrue(trend.addedToBodyWeight)
    }

    @Test
    fun `a session with both kinds is judged on the latest kind, set by the last set`() {
        val trend =
            trend(
                set(1, 40_000),
                set(1, 20_000, sharePercent = 100),
                set(2, 50_000),
                set(2, 10_000, sharePercent = 100),
                set(2, 45_000)
            )

        assertEquals(listOf(40_000L, 50_000L), trend.values)
        assertEquals(10_000L, trend.change)
        assertFalse(trend.addedToBodyWeight)
    }

    @Test
    fun `one session left of the latest kind has no change, and is not the first`() {
        val crossed = trend(set(1, 10_000, sharePercent = 100), set(2, 40_000))

        assertEquals(listOf(40_000L), crossed.values)
        assertNull(crossed.change)
        assertTrue(crossed.otherKindLeftOut)
        assertTrue(crossed.shownIn(WeightUnit.KG).otherKindLeftOut)
        assertFalse(trend(set(1, 10_000)).otherKindLeftOut)
    }

    @Test
    fun `weight of the other kind does not stop reps counting`() {
        val trend =
            trend(
                set(1, 40_000),
                set(2, 0, 5, sharePercent = 100),
                set(3, 0, 12, sharePercent = 100)
            )

        assertTrue(trend.countsReps)
        assertEquals(listOf(5L, 12L), trend.values)
        assertEquals(7L, trend.change)
    }

    @Test
    fun `reps are compared whatever used body weight`() {
        assertEquals(2L, trend(set(1, 0, 8, sharePercent = 100), set(2, 0, 10)).change)
    }
}
