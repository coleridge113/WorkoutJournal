package com.luna.workoutjournal.ui.past

import com.luna.workoutjournal.domain.WeightUnit
import com.luna.workoutjournal.domain.WeightUnit.KG
import com.luna.workoutjournal.domain.WeightUnit.LBS
import org.junit.Assert.assertEquals
import org.junit.Test

class TileTextTest {
    private val words =
        object : TileWords {
            override fun weighted(weight: String, unit: WeightUnit) =
                "$weight ${if (unit == KG) "kg" else "lb"}"

            override fun body() = "Body"

            override fun bodyAdded(weight: String) = "Body + $weight"

            override fun blank() = "–"
        }

    private fun text(grams: Long?, share: Int?, unit: WeightUnit = KG) =
        tileWeight(grams, share, unit, words)

    @Test
    fun `a weight with its unit`() {
        assertEquals("72.5 kg", text(72_500, 0))
        assertEquals("165.5 lb", text(75_070, 0, LBS))
        assertEquals("20 kg", text(20_000, null))
    }

    @Test
    fun `a blank weight`() {
        assertEquals("– kg", text(null, 0))
        assertEquals("– lb", text(null, null, LBS))
    }

    @Test
    fun `a body-weight set reads Body, plus what is added`() {
        assertEquals("Body", text(0, 100))
        assertEquals("Body + 10", text(10_000, 65))
        assertEquals("Body + 22", text(10_000, 65, LBS))
    }
}
