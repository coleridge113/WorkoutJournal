package com.luna.workoutjournal.domain

import com.luna.workoutjournal.domain.WeightUnit.KG
import com.luna.workoutjournal.domain.WeightUnit.LBS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WeightTest {
    @Test
    fun `a weight shows one decimal in pounds, none when it is 0`() {
        assertEquals("137.8", formatWeight(62_500, LBS))
        assertEquals("140", formatWeight(63_503, LBS))
        assertEquals("140", formatWeight(63_500, LBS))
        assertEquals("0", formatWeight(0, LBS))
        assertEquals("2204.6", formatWeight(1_000_000, LBS))
        assertEquals(1_378L, shownAmount(62_500, LBS))
        assertEquals("137.8", amountText(1_378, LBS))
    }

    @Test
    fun `kilograms show at most two decimals, none they don't need`() {
        assertEquals("62.5", formatWeight(62_500, KG))
        assertEquals("63.5", formatWeight(63_503, KG))
        assertEquals("60", formatWeight(60_000, KG))
        assertEquals("1000", formatWeight(1_000_000, KG))
        assertEquals("0", formatWeight(0, KG))
        assertEquals("1.25", formatWeight(1_250, KG))
        assertEquals("1.01", formatWeight(1_005, KG))
        assertEquals("1", formatWeight(1_004, KG))
        assertEquals(6_250L, shownAmount(62_500, KG))
        assertEquals("63.5", amountText(6_350, KG))
    }

    @Test
    fun `typing the kilograms already shown changes nothing`() {
        listOf("63.5", "63,5", "63.50").forEach {
            assertEquals(it, 63_503L, readWeight(it, KG, 63_503))
        }
        assertEquals(63_500L, readWeight("63.5", KG))
        assertEquals(63_503L, readWeight("63.503", KG))
        assertEquals(63_510L, readWeight("63.51", KG, 63_503))
    }

    @Test
    fun `kilograms step from the number shown`() {
        assertEquals(66_000L, heavier(63_503, KG))
        assertEquals(61_000L, lighter(63_503, KG))
    }

    @Test
    fun `an unrounded weight keeps every gram, in either unit`() {
        assertEquals(63.503, unroundedWeight(63_503, KG), 1e-9)
        assertEquals(140.0, unroundedWeight(63_503, LBS), 0.001)
        assertEquals(1.0 / 453.59237, unroundedWeight(1, LBS), 1e-12)
    }

    @Test
    fun `an estimate is to the nearest half kilogram or pound, a half going up`() {
        assertEquals("83.5", amountText(estimateAmount(83_250, KG), KG))
        assertEquals("83", amountText(estimateAmount(83_249, KG), KG))
        assertEquals("53.5", amountText(estimateAmount(53_333, KG), KG))
        assertEquals("184", amountText(estimateAmount(83_250, LBS), LBS))
        assertEquals("0", amountText(estimateAmount(226, LBS), LBS))
        assertEquals("1", amountText(estimateAmount(227, LBS), LBS))
    }

    @Test
    fun `a drop rounds its size, then takes its direction`() {
        assertEquals(-250L, estimateAmount(-2_250, KG))
        assertEquals(-200L, estimateAmount(-2_249, KG))
        assertEquals(0L, estimateAmount(-249, KG))
    }

    @Test
    fun `a volume is whole, to the nearest one`() {
        assertEquals("15,058", volumeText(6_830_000, LBS))
        assertEquals("0", volumeText(499, KG))
        assertEquals("1", volumeText(500, KG))
        assertEquals("6,830", volumeText(6_830_000, KG))
        assertEquals("6,830", volumeText(6_830_499, KG))
    }

    @Test
    fun `a distance still to lift is rounded up, so it never reads 0`() {
        assertEquals("1", distanceText(50, LBS))
        assertEquals("1", distanceText(453, LBS))
        assertEquals("2", distanceText(454, LBS))
        assertEquals("1", distanceText(1, KG))
        assertEquals("1", distanceText(1_000, KG))
        assertEquals("2", distanceText(1_001, KG))
        assertEquals("4,095", distanceText(4_095_000, KG))
    }

    @Test
    fun `a difference is between the totals as shown`() {
        assertEquals(0L, volumeDifference(6_000_400, 5_999_600, KG))
        assertEquals(1L, volumeDifference(6_000_500, 6_000_400, KG))
        assertEquals(-90L, volumeDifference(6_000_000, 6_090_000, KG))
        // 13,779 lb against 13,780 lb.
        assertEquals(-1L, volumeDifference(6_250_000, 6_250_500, LBS))
        assertEquals("-1,234", wholeText(-1_234))
    }

    @Test
    fun `typed pounds are kept to the nearest gram, with a point or a comma`() {
        assertEquals(63_503L, readWeight("140", LBS))
        assertEquals(62_505L, readWeight("137.8", LBS))
        assertEquals(62_505L, readWeight(" 137,8 ", LBS))
    }

    @Test
    fun `typing what is already shown changes nothing`() {
        listOf("137.8", "137,8", "137.80").forEach {
            assertEquals(it, 62_500L, readWeight(it, LBS, 62_500))
        }
        assertEquals(62_505L, readWeight("137.8", LBS, null))
        assertEquals(62_500L, readWeight("137.8", LBS, 70_000, 62_500))
        assertEquals(63_503L, readWeight("140", LBS, 62_500))
        assertEquals(62_500L, readWeight("62.50", KG, 62_500))
    }

    @Test
    fun `kilograms are read with a point or a comma`() {
        assertEquals(62_500L, readWeight("62.5", KG))
        assertEquals(62_500L, readWeight("62,5", KG))
        assertEquals(60_000L, readWeight(" 60 ", KG))
        assertEquals(60_000L, readWeight("60.", KG))
        assertEquals(500L, readWeight(",5", KG))
    }

    @Test
    fun `anything else is not a weight`() {
        listOf("abc", "", ".", "-5", "1e3", "1.2.3", "1,000.5").forEach {
            assertNull(it, readWeight(it, KG))
            assertNull(it, readWeight(it, LBS, 62_500))
        }
    }

    @Test
    fun `a huge number is still a number, for the limit to catch`() {
        assertEquals(Long.MAX_VALUE, readWeight("9".repeat(40), KG))
        assertEquals(Long.MAX_VALUE, readWeight("9".repeat(40), LBS, 62_500))
    }

    @Test
    fun `kilograms step by 2,5`() {
        assertEquals(65_000L, heavier(62_500, KG))
        assertEquals(60_000L, lighter(62_500, KG))
        assertEquals(2_500L, heavier(null, KG))
        assertEquals(0L, lighter(1_000, KG))
    }

    @Test
    fun `pounds step to the next multiple of 5`() {
        assertEquals("140", formatWeight(heavier(62_500, LBS), LBS))
        assertEquals("135", formatWeight(lighter(62_500, LBS)!!, LBS))
        listOf(63_503L, 63_500L).forEach {
            assertEquals("145", formatWeight(heavier(it, LBS), LBS))
            assertEquals("135", formatWeight(lighter(it, LBS)!!, LBS))
        }
    }

    @Test
    fun `pounds don't step below 0, and a blank weight stays blank going down`() {
        assertEquals(0L, lighter(0, LBS))
        assertEquals(0L, lighter(1_000, LBS))
        assertNull(lighter(null, LBS))
        assertNull(lighter(null, KG))
        assertEquals("5", formatWeight(heavier(null, LBS), LBS))
    }

    @Test
    fun `stepping up leaves the limit to the caller`() {
        val grams = readWeight("2200", LBS)!!

        assertEquals("2205", formatWeight(heavier(grams, LBS), LBS))
    }

    @Test
    fun `every multiple of 5 pounds shows as itself once saved`() {
        for (pounds in 0..2_200 step 5) {
            val grams = readWeight("$pounds", LBS)!!

            assertEquals("$pounds", formatWeight(grams, LBS))
        }
    }

    @Test
    fun `body weight steps by half a kilogram and by a pound`() {
        assertEquals(70_500L, heavierBody(70_000, KG))
        assertEquals(69_500L, lighterBody(70_000, KG))
        // 154.3 lb, between two steps.
        assertEquals("155", formatWeight(heavierBody(70_000, LBS), LBS))
        assertEquals("154", formatWeight(lighterBody(70_000, LBS)!!, LBS))
        assertEquals("156", formatWeight(heavierBody(heavierBody(70_000, LBS), LBS), LBS))
    }

    @Test
    fun `body weight keeps to 20 to 300 kg, and up from blank gives the lowest`() {
        listOf(KG, LBS).forEach { unit ->
            assertEquals(20_000L, heavierBody(null, unit))
            assertNull(lighterBody(null, unit))
            assertEquals(20_000L, lighterBody(20_000, unit))
            assertEquals(300_000L, heavierBody(300_000, unit))
        }
    }
}
