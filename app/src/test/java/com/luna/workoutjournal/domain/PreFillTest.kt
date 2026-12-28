package com.luna.workoutjournal.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class PreFillTest {
    private val lastTime =
        listOf(SetValues(1, 60_000, 10, 0), SetValues(2, 62_500, 9, 0))
    private val planned = PreFill(weightGrams = 40_000, reps = 12)

    @Test
    fun `set one repeats set one last time`() {
        assertEquals(PreFill(60_000, 10), preFill(1, lastTime, emptyList(), planned, 0))
    }

    @Test
    fun `a later set takes today's weight and last time's reps`() {
        val today = listOf(SetValues(1, 65_000, 8, 0))

        assertEquals(PreFill(65_000, 9), preFill(2, lastTime, today, planned, 0))
    }

    @Test
    fun `the previous set is the one with the number before`() {
        val today = listOf(SetValues(2, 70_000, 8, 0), SetValues(1, 65_000, 8, 0))

        assertEquals(PreFill(70_000, null), preFill(3, lastTime, today, planned, 0))
    }

    @Test
    fun `reps are blank when last time didn't reach the set`() {
        val today = listOf(SetValues(1, 65_000, 8, 0), SetValues(2, 65_000, 8, 0))

        assertEquals(PreFill(65_000, null), preFill(3, lastTime, today, planned, 0))
    }

    @Test
    fun `never logged uses the plan`() {
        assertEquals(planned, preFill(1, emptyList(), emptyList(), planned, 0))
    }

    @Test
    fun `never logged and nothing planned is blank`() {
        assertEquals(PreFill(), preFill(1, emptyList(), emptyList(), PreFill(), 0))
    }

    @Test
    fun `never logged later sets take today's weight and the planned reps`() {
        val today = listOf(SetValues(1, 45_000, 11, 0))

        assertEquals(PreFill(45_000, 12), preFill(2, emptyList(), today, planned, 0))
        assertEquals(PreFill(45_000, null), preFill(2, emptyList(), today, PreFill(), 0))
    }

    @Test
    fun `no weight is carried from a set that used body weight otherwise, reps are`() {
        val onBody = lastTime.map { it.copy(sharePercent = 100) }

        assertEquals(PreFill(null, 10), preFill(1, lastTime, emptyList(), planned, 50))
        assertEquals(PreFill(null, 10), preFill(1, onBody, emptyList(), planned, 0))
        assertEquals(PreFill(60_000, 10), preFill(1, onBody, emptyList(), planned, 50))
    }

    @Test
    fun `nor from today's previous set, and the plan doesn't take its place`() {
        val today = listOf(SetValues(1, 65_000, 8, 0))

        assertEquals(PreFill(null, 9), preFill(2, lastTime, today, planned, 50))
        assertEquals(PreFill(null, 12), preFill(2, emptyList(), today, planned, 50))
    }
}
