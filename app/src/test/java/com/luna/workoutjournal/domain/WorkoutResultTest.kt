package com.luna.workoutjournal.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WorkoutResultTest {
    /** Earlier volumes that average to [usual] and peak at [best]. */
    private fun history(usual: Long, best: Long) = listOf(usual, best, 2 * usual - best)

    private fun line(volume: Long, earlier: List<Long>) =
        resultLine(volume, rateWorkout(volume, earlier), earlier)

    @Test
    fun `the lines agree with the color examples`() {
        data class Example(
            val volume: Long,
            val usual: Long,
            val best: Long,
            val level: HeatLevel,
            val line: ResultLine
        )
        listOf(
            Example(9_900, 10_500, 11_300, HeatLevel.ONE, ResultLine.BelowUsual(6)),
            Example(6_120, 6_400, 6_700, HeatLevel.TWO, ResultLine.BelowUsual(4)),
            Example(5_610, 5_600, 6_000, HeatLevel.THREE, ResultLine.SameAsUsual),
            Example(11_250, 10_500, 11_300, HeatLevel.FOUR, ResultLine.AboveUsual(7)),
            Example(6_050, 5_600, 6_000, HeatLevel.NEW_BEST, ResultLine.NewBest)
        ).forEach {
            val earlier = history(it.usual, it.best)
            assertEquals(it.level, rateWorkout(it.volume, earlier).level)
            assertEquals(it.line, line(it.volume, earlier))
        }
    }

    @Test
    fun `the first, second and third workout`() {
        assertEquals(ResultLine.NeedsMore(1), line(5_000, emptyList()))
        assertEquals(ResultLine.NeedsMore(2), line(5_000, listOf(4_000)))
        assertEquals(ResultLine.NextTime, line(5_000, listOf(4_000, 4_000)))
    }

    @Test
    fun `equal to the best`() {
        assertEquals(ResultLine.MatchesBest, line(6_700, history(6_400, 6_700)))
    }

    @Test
    fun `a usual of zero`() {
        assertEquals(ResultLine.MatchesBest, line(0, listOf(0, 0, 0)))
        // A ninth workout counts for the best and not the usual.
        assertEquals(ResultLine.SameAsUsual, line(5, List(8) { 0L } + 10L))
    }

    private fun set(weightGrams: Long, reps: Int, number: Int = 1, share: Int = 0) =
        SetValues(number, Weight(weightGrams), reps, share)

    private fun change(today: List<SetValues>, lastTime: List<SetValues>) =
        exerciseChange(today, lastTime, WeightUnit.KG)

    @Test
    fun `heavier with fewer reps shows the weight only`() {
        // In the 10 g that kg shows: 2.5 kg.
        assertEquals(
            ExerciseChange.Weight(250),
            change(listOf(set(42_500, 6)), listOf(set(40_000, 10)))
        )
    }

    @Test
    fun `the same weight with an extra set shows the reps`() {
        assertEquals(
            ExerciseChange.Reps(8),
            change(listOf(set(40_000, 8), set(40_000, 8, 2)), listOf(set(40_000, 8)))
        )
    }

    @Test
    fun `drops show too`() {
        assertEquals(
            ExerciseChange.Weight(-250),
            change(listOf(set(37_500, 8)), listOf(set(40_000, 8)))
        )
        assertEquals(
            ExerciseChange.Reps(-2),
            change(listOf(set(40_000, 6)), listOf(set(40_000, 8)))
        )
    }

    @Test
    fun `no change when equal or missing on one side`() {
        assertNull(change(listOf(set(40_000, 8)), listOf(set(40_000, 8))))
        assertNull(change(listOf(set(40_000, 8)), emptyList()))
        assertNull(change(emptyList(), listOf(set(40_000, 8))))
    }

    @Test
    fun `a change too small to show is none, and the reps are looked at`() {
        listOf(
            Triple(WeightUnit.LBS, 62_505L, 62_500L),
            Triple(WeightUnit.KG, 63_503L, 63_500L)
        ).forEach { (unit, today, lastTime) ->
            val last = listOf(set(lastTime, 8))

            assertNull(exerciseChange(listOf(set(today, 8)), last, unit))
            assertEquals(
                ExerciseChange.Reps(2),
                exerciseChange(listOf(set(today, 10)), last, unit)
            )
        }
    }

    @Test
    fun `a change in pounds is between the numbers shown`() {
        // 140 lb against 137.8 lb, in tenths.
        assertEquals(
            ExerciseChange.Weight(22),
            exerciseChange(listOf(set(63_503, 8)), listOf(set(62_500, 8)), WeightUnit.LBS)
        )
    }

    @Test
    fun `weights that used body weight otherwise aren't compared, reps are`() {
        val onBody = listOf(set(10_000, 8, share = 100))

        assertNull(change(listOf(set(40_000, 8)), onBody))
        assertEquals(ExerciseChange.Reps(2), change(listOf(set(40_000, 10)), onBody))
        assertEquals(
            ExerciseChange.Weight(250),
            change(listOf(set(12_500, 8, share = 50)), onBody)
        )
    }
}
