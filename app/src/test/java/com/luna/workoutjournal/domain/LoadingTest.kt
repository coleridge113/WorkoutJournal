package com.luna.workoutjournal.domain

import com.luna.workoutjournal.domain.WeightUnit.KG
import com.luna.workoutjournal.domain.WeightUnit.LBS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LoadingTest {
    private val barbell = Loading(perSide = true, isBarbell = true)

    @Test
    fun `a bar never picked follows the unit on a barbell, and is none elsewhere`() {
        assertEquals(20_000L, barbell.barGrams(KG))
        assertEquals("45", formatWeight(barbell.barGrams(LBS), LBS))
        assertEquals(0L, Loading(perSide = true).barGrams(KG))
        assertEquals(0L, Loading(perSide = true).barGrams(LBS))
    }

    @Test
    fun `a picked bar keeps its grams in either unit, no bar included`() {
        listOf(KG, LBS).forEach { unit ->
            assertEquals(15_000L, barbell.copy(pickedBarGrams = 15_000).barGrams(unit))
            assertEquals(0L, barbell.copy(pickedBarGrams = 0).barGrams(unit))
        }
    }

    @Test
    fun `totals with the toggle off or a body weight share`() {
        assertEquals(20_000L, barbell.barFor(KG, 0))
        assertEquals(0L, Loading(perSide = true).barFor(KG, 0))
        assertNull(barbell.copy(perSide = false).barFor(KG, 0))
        assertNull(barbell.barFor(KG, 65))
    }

    @Test
    fun `each unit has its own bars`() {
        assertEquals(listOf(20_000L, 15_000L, 10_000L, 0L), barChoices(KG))
        assertEquals(
            listOf("45", "35", "25", "0"),
            barChoices(LBS).map { formatWeight(it, LBS) }
        )
        assertEquals(barbell.barGrams(LBS), barChoices(LBS).first())
    }

    @Test
    fun `a bar steps by half a kilogram or a pound, within its limits`() {
        assertEquals(20_500L, heavierBar(20_000, KG))
        assertEquals(19_500L, lighterBar(20_000, KG))
        assertEquals("46", formatWeight(heavierBar(barbell.barGrams(LBS), LBS), LBS))
        assertEquals("44", formatWeight(lighterBar(barbell.barGrams(LBS), LBS), LBS))
        assertEquals(0L, lighterBar(0, KG))
        assertEquals(0L, lighterBar(0, LBS))
        assertEquals(100_000L, heavierBar(100_000, KG))
        assertEquals(100_000L, heavierBar(100_000, LBS))
    }
}
