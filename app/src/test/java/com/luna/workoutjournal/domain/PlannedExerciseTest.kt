package com.luna.workoutjournal.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlannedExerciseTest {
    private val plan = Plan()

    @Test
    fun `a new plan is 3 sets of 10 with no weight`() {
        assertEquals(Plan(sets = 3, reps = 10, weightGrams = null), plan)
    }

    @Test
    fun `sets stay from 1 to 20`() {
        assertEquals(1, plan.withSets(0).sets)
        assertEquals(1, plan.withSets(1).sets)
        assertEquals(20, plan.withSets(20).sets)
        assertEquals(20, plan.withSets(21).sets)
    }

    @Test
    fun `reps stay from 1 to 100`() {
        assertEquals(1, plan.withReps(0).reps)
        assertEquals(1, plan.withReps(1).reps)
        assertEquals(100, plan.withReps(100).reps)
        assertEquals(100, plan.withReps(101).reps)
    }

    @Test
    fun `weight stays from 0 to 1000 kg or blank`() {
        assertEquals(0L, plan.withWeight(-1).weightGrams)
        assertEquals(1_000_000L, plan.withWeight(1_000_000).weightGrams)
        assertEquals(1_000_000L, plan.withWeight(1_000_001).weightGrams)
        assertNull(plan.withWeight(2_500).withWeight(null).weightGrams)
    }

    @Test
    fun `adding to a blank weight gives 2,5 kg`() {
        assertEquals(2_500L, plan.heavier().weightGrams)
    }

    @Test
    fun `weight moves in steps of 2,5 kg`() {
        assertEquals(65_000L, plan.withWeight(62_500).heavier().weightGrams)
        assertEquals(60_000L, plan.withWeight(62_500).lighter().weightGrams)
        assertEquals(1_000_000L, plan.withWeight(999_000).heavier().weightGrams)
    }

    @Test
    fun `taking weight off never goes below 0`() {
        assertEquals(0L, plan.withWeight(2_500).lighter().weightGrams)
        assertEquals(0L, plan.withWeight(1_000).lighter().weightGrams)
        assertEquals(0L, plan.withWeight(0).lighter().weightGrams)
        assertNull(plan.lighter().weightGrams)
    }

    @Test
    fun `kilograms are read with a point or a comma`() {
        assertEquals(62_500L, parseKg("62.5"))
        assertEquals(62_500L, parseKg("62,5"))
        assertEquals(60_000L, parseKg(" 60 "))
        assertEquals(60_000L, parseKg("60."))
        assertEquals(500L, parseKg(",5"))
    }

    @Test
    fun `anything else is not a weight`() {
        listOf("abc", "", ".", "-5", "1e3", "1.2.3", "1,000.5").forEach {
            assertNull(it, parseKg(it))
        }
    }

    @Test
    fun `a huge number is still a number, for the limit to catch`() {
        assertEquals(1_000_000L, plan.withWeight(parseKg("9".repeat(40))).weightGrams)
    }
}
