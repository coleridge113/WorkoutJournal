package com.luna.workoutjournal.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HeavierHintTest {
    private val plan = Plan(sets = 3, reps = 5)

    private fun sets(vararg reps: Int, grams: Long = 60_000, share: Int = 0) =
        reps.mapIndexed { index, count -> SetValues(index + 1, Weight(grams), count, share) }

    private fun hint(lastTime: List<SetValues>, lastTimePlan: Plan? = plan, today: Plan = plan) =
        earnedWeight(lastTime, lastTimePlan, today, 0)

    @Test
    fun `doing exactly the plan earns it`() {
        assertEquals(Weight(60_000), hint(sets(5, 5, 5)))
    }

    @Test
    fun `more reps than planned earn it too`() {
        assertEquals(Weight(60_000), hint(sets(7, 6, 5)))
    }

    @Test
    fun `a rep short in the last set does not`() {
        assertNull(hint(sets(5, 5, 4)))
    }

    @Test
    fun `a set short does not`() {
        assertNull(hint(sets(5, 5)))
    }

    @Test
    fun `two weights do not`() {
        val lastTime = sets(5, 5) + SetValues(3, Weight(62_500), 5, 0)

        assertNull(hint(lastTime))
    }

    @Test
    fun `an extra lighter and shorter set after the planned ones is ignored`() {
        val lastTime = sets(5, 5, 5) + SetValues(4, Weight(40_000), 2, 0)

        assertEquals(Weight(60_000), hint(lastTime))
    }

    @Test
    fun `a gap in the numbers does not`() {
        val lastTime = sets(5, 5) + SetValues(4, Weight(60_000), 5, 0)

        assertNull(hint(lastTime))
    }

    @Test
    fun `no weight does not`() {
        assertNull(hint(sets(5, 5, 5, grams = 0)))
    }

    @Test
    fun `at the limit there is nothing heavier`() {
        assertNull(hint(sets(5, 5, 5, grams = 1_000_000)))
        assertEquals(Weight(999_999), hint(sets(5, 5, 5, grams = 999_999)))
    }

    @Test
    fun `without planned reps last time there is none`() {
        assertNull(hint(sets(5, 5, 5), lastTimePlan = plan.copy(reps = null)))
    }

    @Test
    fun `today's plan without reps asks for none`() {
        assertEquals(Weight(60_000), hint(sets(5, 5, 5), today = plan.copy(reps = null)))
    }

    @Test
    fun `today's plan asking more sets holds it back`() {
        assertNull(hint(sets(5, 5, 5), today = Plan(sets = 4, reps = 5)))
    }

    @Test
    fun `today's plan asking more reps holds it back`() {
        assertNull(hint(sets(5, 5, 5), today = Plan(sets = 3, reps = 12)))
    }

    @Test
    fun `today's plan asking less still needs all of last time's`() {
        val less = Plan(sets = 2, reps = 3)

        assertEquals(Weight(60_000), hint(sets(5, 5, 5), today = less))
        assertNull(hint(sets(5, 5, 4), today = less))
    }

    @Test
    fun `one set of a plan cut to one falls short of three planned today`() {
        assertNull(hint(sets(5), lastTimePlan = plan.copy(sets = 1)))
    }

    @Test
    fun `with no last time there is none`() {
        assertNull(hint(emptyList()))
        assertNull(hint(sets(5, 5, 5), lastTimePlan = null))
    }

    @Test
    fun `sets that used body weight otherwise earn nothing`() {
        assertNull(earnedWeight(sets(5, 5, 5), plan, plan, 50))
        assertNull(earnedWeight(sets(5, 5, 5, share = 100), plan, plan, 0))
        assertEquals(Weight(60_000), earnedWeight(sets(5, 5, 5, share = 100), plan, plan, 50))
    }

    @Test
    fun `sets loaded otherwise to one total earn it, and set 1's parts are the weight`() {
        val both = Weight(40_412, 20_412)
        val lastTime =
            listOf(
                SetValues(1, both, 5, 0),
                SetValues(2, Weight(40_412), 5, 0),
                SetValues(3, Weight(40_412, 40_412), 5, 0)
            )
        val plan = Plan(sets = 3, reps = 5)

        assertEquals(both, earnedWeight(lastTime, plan, plan, 0))
        assertNull(earnedWeight(lastTime, plan, plan, 100))
    }
}
