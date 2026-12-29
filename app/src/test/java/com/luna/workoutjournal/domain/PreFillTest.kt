package com.luna.workoutjournal.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PreFillTest {
    private val lastTime =
        listOf(SetValues(1, Weight(60_000), 10, 0), SetValues(2, Weight(62_500), 9, 0))
    private val planned = PreFill(weight = Weight(40_000), reps = 12)

    @Test
    fun `no share counts body weight no more than a share of 0`() {
        assertFalse(countsBodyWeight(null))
        assertFalse(countsBodyWeight(0))
        assertTrue(countsBodyWeight(65))
        assertTrue(sameWeightMeaning(null, 0))
        assertFalse(sameWeightMeaning(null, 65))
    }

    @Test
    fun `set one repeats set one last time`() {
        assertEquals(PreFill(Weight(60_000), 10), preFill(1, lastTime, emptyList(), planned, 0))
    }

    @Test
    fun `a later set takes today's weight and last time's reps`() {
        val today = listOf(SetValues(1, Weight(65_000), 8, 0))

        assertEquals(PreFill(Weight(65_000), 9), preFill(2, lastTime, today, planned, 0))
    }

    @Test
    fun `the previous set is the one with the number before`() {
        val today = listOf(SetValues(2, Weight(70_000), 8, 0), SetValues(1, Weight(65_000), 8, 0))

        assertEquals(PreFill(Weight(70_000), null), preFill(3, lastTime, today, planned, 0))
    }

    @Test
    fun `reps are blank when last time didn't reach the set`() {
        val today = listOf(SetValues(1, Weight(65_000), 8, 0), SetValues(2, Weight(65_000), 8, 0))

        assertEquals(PreFill(Weight(65_000), null), preFill(3, lastTime, today, planned, 0))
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
        val today = listOf(SetValues(1, Weight(45_000), 11, 0))

        assertEquals(PreFill(Weight(45_000), 12), preFill(2, emptyList(), today, planned, 0))
        assertEquals(PreFill(Weight(45_000), null), preFill(2, emptyList(), today, PreFill(), 0))
    }

    @Test
    fun `no weight is carried from a set that used body weight otherwise, reps are`() {
        val onBody = lastTime.map { it.copy(sharePercent = 100) }

        assertEquals(PreFill(null, 10), preFill(1, lastTime, emptyList(), planned, 50))
        assertEquals(PreFill(null, 10), preFill(1, onBody, emptyList(), planned, 0))
        assertEquals(PreFill(Weight(60_000), 10), preFill(1, onBody, emptyList(), planned, 50))
    }

    @Test
    fun `nor from today's previous set, and the plan doesn't take its place`() {
        val today = listOf(SetValues(1, Weight(65_000), 8, 0))

        assertEquals(PreFill(null, 9), preFill(2, lastTime, today, planned, 50))
        assertEquals(PreFill(null, 12), preFill(2, emptyList(), today, planned, 50))
    }

    @Test
    fun `both parts follow last time's set 1, then today's previous set`() {
        val last = listOf(SetValues(1, both, 10, 0))
        val today = listOf(SetValues(1, Weight(45_000, 20_412), 8, 0))

        assertEquals(both, preFill(1, last, emptyList(), planned, 0).weight)
        assertEquals(Weight(45_000, 20_412), preFill(2, last, today, planned, 0).weight)
    }

    @Test
    fun `a plan has no parts`() {
        assertEquals(Weight(40_000), preFill(1, emptyList(), emptyList(), planned, 0).weight)
    }

    @Test
    fun `no part crosses kinds of body weight use, and two shares above 0 carry both`() {
        listOf(0 to 100, 100 to 0).forEach { (logged, now) ->
            val sets = listOf(SetValues(1, both, 10, logged))
            assertNull(preFill(1, sets, emptyList(), planned, now).weight)
            assertNull(preFill(2, sets, sets, planned, now).weight)
        }
        val onBody = listOf(SetValues(1, both, 10, 65))
        assertEquals(both, preFill(1, onBody, emptyList(), planned, 50).weight)
        assertEquals(both, preFill(2, onBody, onBody, planned, 50).weight)
    }
}
