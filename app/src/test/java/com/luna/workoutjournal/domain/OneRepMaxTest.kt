package com.luna.workoutjournal.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class OneRepMaxTest {
    private fun bar(weightGrams: Long, reps: Int) = oneRepMaxGrams(weightGrams, reps, 70_000, 0)

    @Test
    fun `the handover's examples`() {
        assertEquals(87_500L, bar(75_000, 5))
        assertEquals(87_000L, bar(72_500, 6))
        assertEquals(83_250L, bar(67_500, 7))
        assertEquals(53_333L, bar(40_000, 10))
        assertEquals(100_000L, bar(100_000, 1))
        assertEquals(84_000L, bar(60_000, 20))
    }

    @Test
    fun `more than 12 reps count as 12`() {
        assertEquals(bar(60_000, 12), bar(60_000, 13))
    }

    @Test
    fun `the share of body weight is added, and taken off again`() {
        assertEquals(31_333L, oneRepMaxGrams(10_000, 8, 70_000, 100))
        // 45.5 kg of body and 10 kg added.
        assertEquals(24_800L, oneRepMaxGrams(10_000, 8, 70_000, 65))
        assertEquals(28_000L, oneRepMaxGrams(0, 12, 70_000, 100))
        assertEquals(0L, oneRepMaxGrams(0, 1, 70_000, 100))
    }

    @Test
    fun `no body weight counts as 0`() {
        assertEquals(12_667L, oneRepMaxGrams(10_000, 8, 0, 100))
        assertEquals(0L, oneRepMaxGrams(0, 8, 0, 65))
    }
}
