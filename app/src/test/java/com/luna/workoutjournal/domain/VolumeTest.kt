package com.luna.workoutjournal.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class VolumeTest {
    private val bodyWeight = 70_000L

    private fun volume(weightGrams: Long, sharePercent: Int, vararg reps: Int) =
        reps.sumOf { setVolumeGrams(weightGrams, it, bodyWeight, sharePercent) }

    @Test
    fun `a full pull day`() {
        val pullUp = volume(0, 100, 8, 8, 8)
        val row = volume(62_500, 0, 10, 10, 8)
        val pulldown = volume(50_000, 0, 12, 12, 10)
        val facePull = volume(20_000, 0, 15, 15, 15)
        val curl = volume(25_000, 0, 12, 10, 10)

        assertEquals(1_680_000L, pullUp)
        assertEquals(1_750_000L, row)
        assertEquals(1_700_000L, pulldown)
        assertEquals(900_000L, facePull)
        assertEquals(800_000L, curl)
        assertEquals(6_830_000L, pullUp + row + pulldown + facePull + curl)
    }

    @Test
    fun `a push-up counts 65 percent of body weight`() {
        assertEquals(455_000L, volume(0, 65, 10))
    }

    @Test
    fun `added weight goes on top of the body weight share`() {
        assertEquals(400_000L, volume(10_000, 100, 5))
    }

    @Test
    fun `rounds to whole grams`() {
        assertEquals(46L, setVolumeGrams(0, 1, 70, 65))
    }
}
