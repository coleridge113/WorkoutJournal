package com.luna.workoutjournal.domain

import com.luna.workoutjournal.domain.HeatLevel.FOUR
import com.luna.workoutjournal.domain.HeatLevel.NEW_BEST
import com.luna.workoutjournal.domain.HeatLevel.ONE
import com.luna.workoutjournal.domain.HeatLevel.THREE
import com.luna.workoutjournal.domain.HeatLevel.TWO
import org.junit.Assert.assertEquals
import org.junit.Test

class HeatLevelTest {
    /** Earlier volumes that average to [usual] and peak at [best]. */
    private fun history(usual: Long, best: Long) = listOf(usual, best, 2 * usual - best)

    private fun level(volume: Long, usual: Long = 10_000, best: Long = 12_000) =
        rateWorkout(volume, history(usual, best)).level

    @Test
    fun `the color examples`() {
        assertEquals(ONE, level(9_900, usual = 10_500, best = 11_300))
        assertEquals(TWO, level(6_120, usual = 6_400, best = 6_700))
        assertEquals(THREE, level(5_610, usual = 5_600, best = 6_000))
        assertEquals(FOUR, level(11_250, usual = 10_500, best = 11_300))
        assertEquals(NEW_BEST, level(6_050, usual = 5_600, best = 6_000))
    }

    @Test
    fun `the cut-offs`() {
        assertEquals(ONE, level(9_500))
        assertEquals(TWO, level(9_600))
        assertEquals(TWO, level(9_900))
        assertEquals(THREE, level(10_000))
        assertEquals(THREE, level(10_400))
        assertEquals(FOUR, level(10_500))
    }

    @Test
    fun `halves round up`() {
        // 4.5 becomes 5 and -4.5 becomes -4.
        assertEquals(FOUR, level(10_450))
        assertEquals(TWO, level(9_550))
    }

    @Test
    fun `equalling the best is not a new best`() {
        assertEquals(FOUR, level(12_000))
        assertEquals(NEW_BEST, level(12_001))
    }

    @Test
    fun `fewer than three earlier workouts give level three and no usual`() {
        assertEquals(Rating(null, THREE), rateWorkout(9_000, emptyList()))
        assertEquals(Rating(null, THREE), rateWorkout(9_000, listOf(1_000, 1_000)))
        assertEquals(Rating(1_000, NEW_BEST), rateWorkout(9_000, listOf(1_000, 1_000, 1_000)))
    }

    @Test
    fun `a ninth workout is left out of the usual but counts for the best`() {
        val earlier = List(8) { 1_000L } + 5_000L

        assertEquals(Rating(1_000, FOUR), rateWorkout(4_000, earlier))
    }

    @Test
    fun `the usual is rounded to whole grams`() {
        assertEquals(1_001L, rateWorkout(900, listOf(1_000, 1_001, 1_001)).usualGrams)
    }

    @Test
    fun `a usual of zero`() {
        assertEquals(Rating(0, THREE), rateWorkout(0, listOf(0, 0, 0)))
        assertEquals(Rating(0, NEW_BEST), rateWorkout(1, listOf(0, 0, 0)))
    }
}
