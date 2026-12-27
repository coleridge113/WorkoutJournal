package com.luna.workoutjournal.domain

import com.luna.workoutjournal.domain.WeightUnit.KG
import com.luna.workoutjournal.domain.WeightUnit.LBS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlanTest {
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
        assertEquals(2_500L, plan.heavier(KG).weightGrams)
    }

    @Test
    fun `weight moves in steps of 2,5 kg`() {
        assertEquals(65_000L, plan.withWeight(62_500).heavier(KG).weightGrams)
        assertEquals(60_000L, plan.withWeight(62_500).lighter(KG).weightGrams)
        assertEquals(1_000_000L, plan.withWeight(999_000).heavier(KG).weightGrams)
    }

    @Test
    fun `taking weight off never goes below 0`() {
        assertEquals(0L, plan.withWeight(2_500).lighter(KG).weightGrams)
        assertEquals(0L, plan.withWeight(1_000).lighter(KG).weightGrams)
        assertEquals(0L, plan.withWeight(0).lighter(KG).weightGrams)
        assertNull(plan.lighter(KG).weightGrams)
    }

    @Test
    fun `a huge number is still a number, for the limit to catch`() {
        assertEquals(1_000_000L, plan.withWeight(readWeight("9".repeat(40), KG)).weightGrams)
    }

    @Test
    fun `weight stays in the limits when stepped in pounds`() {
        // 2204.6 lb as shown; the next step would be 2205 lb.
        val heaviest = plan.withWeight(1_000_000)

        assertEquals(heaviest, heaviest.heavier(LBS))
        assertEquals("2200", formatWeight(heaviest.lighter(LBS).weightGrams!!, LBS))
        assertNull(plan.lighter(LBS).weightGrams)
    }

    @Test
    fun `a new plan has the default rest`() {
        assertNull(plan.restSeconds)
    }

    @Test
    fun `rest stays from 0 to 600 seconds or the default`() {
        assertEquals(0, plan.withRest(-1).restSeconds)
        assertEquals(600, plan.withRest(601).restSeconds)
        assertNull(plan.withRest(120).withRest(null).restSeconds)
    }

    @Test
    fun `rest moves in steps of 15 seconds`() {
        assertEquals(135, plan.withRest(120).longerRest(90).restSeconds)
        assertEquals(105, plan.withRest(120).shorterRest(90).restSeconds)
    }

    @Test
    fun `rest stops at both ends`() {
        assertEquals(600, plan.withRest(600).longerRest(90).restSeconds)
        assertEquals(0, plan.withRest(15).shorterRest(90).restSeconds)
        assertEquals(0, plan.withRest(0).shorterRest(90).restSeconds)
    }

    @Test
    fun `the first step starts from the default rest`() {
        assertEquals(105, plan.longerRest(90).restSeconds)
        assertEquals(75, plan.shorterRest(90).restSeconds)
        assertEquals(135, plan.longerRest(120).restSeconds)
        assertEquals(105, plan.shorterRest(120).restSeconds)
    }
}
