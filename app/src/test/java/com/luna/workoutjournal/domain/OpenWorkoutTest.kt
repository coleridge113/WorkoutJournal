package com.luna.workoutjournal.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenWorkoutTest {
    private val twelveHours = 12 * 60 * 60 * 1000L

    private fun exercise(id: String, logged: Int, planned: Int = 3) =
        ExerciseProgress(id, plannedSets = planned, loggedSets = logged)

    @Test
    fun `a workout is stale after more than 12 hours`() {
        assertFalse(isStale(lastActivity = 1_000, now = 1_000 + twelveHours))
        assertTrue(isStale(lastActivity = 1_000, now = 1_001 + twelveHours))
    }

    @Test
    fun `a clock moved back doesn't make it stale`() {
        assertFalse(isStale(lastActivity = twelveHours * 3, now = 0))
    }

    @Test
    fun `the next unfinished exercise comes after the current one`() {
        val list = listOf(exercise("a", 0), exercise("b", 3), exercise("c", 3), exercise("d", 1))

        assertEquals("d", nextUnfinished(list, "b"))
    }

    @Test
    fun `the search wraps round`() {
        val list = listOf(exercise("a", 3), exercise("b", 1), exercise("c", 3))

        assertEquals("b", nextUnfinished(list, "c"))
    }

    @Test
    fun `the current one is next only when nothing else is left`() {
        val list = listOf(exercise("a", 3), exercise("b", 1))

        assertEquals("b", nextUnfinished(list, "b"))
    }

    @Test
    fun `there is no next one when all are done`() {
        assertNull(nextUnfinished(listOf(exercise("a", 3), exercise("b", 4)), "a"))
        assertNull(nextUnfinished(emptyList(), "a"))
    }

    @Test
    fun `an unknown current exercise starts from the top`() {
        assertEquals("a", nextUnfinished(listOf(exercise("a", 0), exercise("b", 0)), "gone"))
    }

    @Test
    fun `extra sets don't count against sets left`() {
        val list = listOf(exercise("a", 5), exercise("b", 1), exercise("c", 0, planned = 4))

        assertEquals(6, setsLeft(list))
        assertEquals(0, setsLeft(listOf(exercise("a", 4))))
    }

    @Test
    fun `a swap before any set hands every set over`() {
        assertEquals(SwapSplit(kept = 0, given = 3), swapSplit(plannedSets = 3, loggedSets = 0))
    }

    @Test
    fun `a swap part way hands over what is left`() {
        assertEquals(SwapSplit(kept = 1, given = 2), swapSplit(plannedSets = 3, loggedSets = 1))
    }

    @Test
    fun `with the planned sets done there is nothing to hand over`() {
        assertEquals(SwapSplit(kept = 3, given = 0), swapSplit(plannedSets = 3, loggedSets = 3))
        assertEquals(SwapSplit(kept = 3, given = 0), swapSplit(plannedSets = 3, loggedSets = 4))
    }
}
