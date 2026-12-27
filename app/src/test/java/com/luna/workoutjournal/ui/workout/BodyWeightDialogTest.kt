package com.luna.workoutjournal.ui.workout

import com.luna.workoutjournal.domain.WeightUnit.KG
import com.luna.workoutjournal.domain.WeightUnit.LBS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BodyWeightDialogTest {
    @Test
    fun `an untouched body weight keeps its exact grams`() {
        assertEquals(70_000L, typedBodyWeight("154.3", LBS, currentGrams = 70_000))
        assertEquals(63_503L, typedBodyWeight("63.5", KG, currentGrams = 63_503))
    }

    @Test
    fun `a body weight is read in the unit, within 20 to 300 kg`() {
        assertEquals(20_412L, typedBodyWeight("45", LBS, currentGrams = null))
        assertEquals(299_371L, typedBodyWeight("660", LBS, currentGrams = null))
        assertNull(typedBodyWeight("44", LBS, currentGrams = null))
        assertNull(typedBodyWeight("662", LBS, currentGrams = null))
        assertEquals(70_000L, typedBodyWeight("70", KG, currentGrams = null))
        assertNull(typedBodyWeight("19", KG, currentGrams = null))
        assertNull(typedBodyWeight("", KG, currentGrams = 70_000))
    }
}
