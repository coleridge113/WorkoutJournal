package com.luna.workoutjournal.ui.components

import com.luna.workoutjournal.domain.Weight
import com.luna.workoutjournal.domain.WeightUnit.KG
import com.luna.workoutjournal.domain.WeightUnit.LBS
import com.luna.workoutjournal.domain.readWeight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PerSideTextTest {
    @Test
    fun `the sum is the bar and both sides, in the shown unit`() {
        assertEquals(LoadSum("20", "40", null), loadSum(Weight(100_000), 20_000, KG))
        val bar = readWeight("45", LBS)!!
        val total = readWeight("135", LBS)!!
        assertEquals(LoadSum("45", "45", null), loadSum(Weight(total), bar, LBS))
    }

    @Test
    fun `with no bar the sum is the two sides`() {
        assertEquals(LoadSum(null, "40", null), loadSum(Weight(80_000), 0, KG))
    }

    @Test
    fun `a mixed weight has both units in the sum, plates only in the other`() {
        assertEquals(LoadSum("20", "40", "10"), loadSum(Weight(109_072, 9_072), 20_000, KG))
    }

    @Test
    fun `the hint names one side, except for a mixed weight and in totals`() {
        assertEquals("41.25", hintSide(Weight(102_500), 20_000, KG))
        assertNull(hintSide(Weight(111_572, 9_072), 20_000, KG))
        assertNull(hintSide(Weight(102_500), null, KG))
    }
}
