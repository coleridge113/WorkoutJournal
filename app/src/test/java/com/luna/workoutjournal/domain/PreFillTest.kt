package com.luna.workoutjournal.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class PreFillTest {
    private val lastTime =
        listOf(SetValues(1, 60_000, 10), SetValues(2, 62_500, 9))
    private val planned = PreFill(weightGrams = 40_000, reps = 12)

    @Test
    fun `set one repeats set one last time`() {
        assertEquals(PreFill(60_000, 10), preFill(1, lastTime, emptyList(), planned))
    }

    @Test
    fun `a later set takes today's weight and last time's reps`() {
        val today = listOf(SetValues(1, 65_000, 8))

        assertEquals(PreFill(65_000, 9), preFill(2, lastTime, today, planned))
    }

    @Test
    fun `the previous set is the one with the number before`() {
        val today = listOf(SetValues(2, 70_000, 8), SetValues(1, 65_000, 8))

        assertEquals(PreFill(70_000, null), preFill(3, lastTime, today, planned))
    }

    @Test
    fun `reps are blank when last time didn't reach the set`() {
        val today = listOf(SetValues(1, 65_000, 8), SetValues(2, 65_000, 8))

        assertEquals(PreFill(65_000, null), preFill(3, lastTime, today, planned))
    }

    @Test
    fun `never logged uses the plan`() {
        assertEquals(planned, preFill(1, emptyList(), emptyList(), planned))
    }

    @Test
    fun `never logged and nothing planned is blank`() {
        assertEquals(PreFill(), preFill(1, emptyList(), emptyList(), PreFill()))
    }

    @Test
    fun `never logged later sets take today's weight and the planned reps`() {
        val today = listOf(SetValues(1, 45_000, 11))

        assertEquals(PreFill(45_000, 12), preFill(2, emptyList(), today, planned))
        assertEquals(PreFill(45_000, null), preFill(2, emptyList(), today, PreFill()))
    }
}
