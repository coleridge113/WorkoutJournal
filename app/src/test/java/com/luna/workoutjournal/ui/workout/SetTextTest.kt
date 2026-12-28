package com.luna.workoutjournal.ui.workout

import com.luna.workoutjournal.domain.WeightUnit
import org.junit.Assert.assertEquals
import org.junit.Test

class SetTextTest {
    private val words = object : SetWords {
        override fun weighted(weight: String, reps: Int) = "$weight × $reps"

        override fun body(reps: Int) = "Body × $reps"

        override fun bodyAdded(weight: String, reps: Int) = "Body + $weight × $reps"
    }

    private fun text(grams: Long, reps: Int, share: Int?, unit: WeightUnit = WeightUnit.KG) =
        setText(grams, reps, share, unit, words)

    @Test
    fun `a set in pounds`() {
        assertEquals("137.8 × 8", text(62_500, 8, 0, WeightUnit.LBS))
        assertEquals("Body + 22 × 8", text(10_000, 8, 65, WeightUnit.LBS))
    }

    @Test
    fun `kilograms show at most two decimals`() {
        assertEquals("63.5 × 8", text(63_503, 8, 0))
    }

    @Test
    fun `a weighted set reads weight by reps`() {
        assertEquals("60 × 10", text(60_000, 10, 0))
        assertEquals("62.5 × 8", text(62_500, 8, 0))
        assertEquals("0 × 12", text(0, 12, 0))
    }

    @Test
    fun `a body-weight set with nothing added reads Body`() {
        assertEquals("Body × 8", text(0, 8, 100))
    }

    @Test
    fun `a body-weight set with weight added reads Body plus it`() {
        assertEquals("Body + 10 × 8", text(10_000, 8, 65))
    }

    @Test
    fun `an unknown share reads as a weighted set`() {
        assertEquals("20 × 5", text(20_000, 5, null))
    }
}
