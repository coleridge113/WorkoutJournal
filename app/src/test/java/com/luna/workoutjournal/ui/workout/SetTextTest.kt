package com.luna.workoutjournal.ui.workout

import com.luna.workoutjournal.domain.Weight
import com.luna.workoutjournal.domain.WeightUnit
import com.luna.workoutjournal.domain.WeightUnit.KG
import com.luna.workoutjournal.domain.WeightUnit.LBS
import com.luna.workoutjournal.ui.components.spokenWeight
import org.junit.Assert.assertEquals
import org.junit.Test

class SetTextTest {
    private fun text(grams: Long, reps: Int, share: Int?, unit: WeightUnit = WeightUnit.KG) =
        setText(Weight(grams), reps, share, null, unit, FakeSetWords)

    /** 20 kg and 45 lb. */
    private val both = Weight(40_412, 20_412)

    private fun text(weight: Weight, own: WeightUnit?, app: WeightUnit, share: Int = 0) =
        setText(weight, 8, share, own, app, FakeSetWords)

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

    @Test
    fun `a mixed set is one total with a mark`() {
        assertEquals("40.41* × 8", text(both, null, KG))
        assertEquals("89.1* × 8", text(both, null, LBS))
        assertEquals("Body + 40.41* × 8", text(both, null, KG, share = 100))
    }

    @Test
    fun `all lb is mixed only where kg is shown`() {
        val allLb = Weight(20_412, 20_412)

        assertEquals("20.41* × 8", text(allLb, null, KG))
        assertEquals("45 × 8", text(allLb, null, LBS))
    }

    @Test
    fun `an exercise's own unit is named where it differs from the app's`() {
        val plain = Weight(61_235)

        assertEquals("135 lb × 8", text(plain, LBS, KG))
        assertEquals("135 × 8", text(plain, LBS, LBS))
        assertEquals("135 × 8", text(plain, null, LBS))
        assertEquals("61.24 kg × 8", text(plain, KG, LBS))
        assertEquals("89.1* lb × 8", text(both, LBS, KG))
        assertEquals("Body + 135 lb × 8", text(plain, LBS, KG, share = 100))
        assertEquals("Body × 8", text(Weight(0), LBS, KG, share = 100))
    }

    @Test
    fun `the mark is read out in words, after the unit`() {
        fun spoken(text: String) = spokenWeight(text, "mixed weight")

        assertEquals("40.41 mixed weight × 8", spoken("40.41* × 8"))
        assertEquals("89.1 lb mixed weight × 8", spoken("89.1* lb × 8"))
        assertEquals("135 lb × 8", spoken("135 lb × 8"))
    }
}
