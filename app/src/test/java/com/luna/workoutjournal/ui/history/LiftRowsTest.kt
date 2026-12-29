package com.luna.workoutjournal.ui.history

import com.luna.workoutjournal.domain.LiftTrend
import com.luna.workoutjournal.domain.WeightUnit
import com.luna.workoutjournal.domain.WeightUnit.KG
import com.luna.workoutjournal.domain.WeightUnit.LBS
import org.junit.Assert.assertEquals
import org.junit.Test

class LiftRowsTest {
    private fun lift(unit: WeightUnit?) = LiftTrend(
        "bench",
        "Bench",
        countsReps = false,
        values = listOf(62_500, 63_503),
        addedToBodyWeight = false,
        unit = unit
    )

    @Test
    fun `a row is in the exercise's own unit`() {
        assertEquals(listOf(1_378L, 1_400L), lift(LBS).asRow(appUnit = KG).values)
        assertEquals(listOf(6_250L, 6_350L), lift(KG).asRow(appUnit = LBS).values)
    }

    @Test
    fun `a row with no unit of its own is in the app's`() {
        assertEquals(listOf(1_378L, 1_400L), lift(null).asRow(appUnit = LBS).values)
        assertEquals(listOf(6_250L, 6_350L), lift(null).asRow(appUnit = KG).values)
    }
}
