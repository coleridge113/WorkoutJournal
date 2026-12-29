package com.luna.workoutjournal.domain

import com.luna.workoutjournal.domain.WeightUnit.KG
import com.luna.workoutjournal.domain.WeightUnit.LBS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
    fun `a box reads as a number or blank, and nothing else`() {
        listOf("", " ", "0", "62.5", "137,8", ".5", "70.").forEach {
            assertTrue(it, readableWeight(it))
        }
        listOf(".", ",", "-5", "1.2.3", "6 0", "7x").forEach {
            assertFalse(it, readableWeight(it))
        }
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

    private fun main(shown: WeightUnit) = WeightBox(shown, shown, null)

    private fun added(shown: WeightUnit) = WeightBox(shown.other, shown, null)

    @Test
    fun `a weight has a part in each box, one without parts all in the main one`() {
        listOf(KG, LBS).forEach { shown ->
            assertEquals(20_000L, both.part(WeightBox(KG, shown, null)))
            assertEquals(20_412L, both.part(WeightBox(LBS, shown, null)))
            assertEquals(60_000L, Weight(60_000).part(main(shown)))
            assertEquals(0L, Weight(60_000).part(added(shown)))
            assertTrue(both.isMixed(shown))
            assertFalse(Weight(60_000).isMixed(shown))
        }
        assertFalse(Weight(60_000, 0).isMixed(KG))
        assertTrue(Weight(60_000, 0).isMixed(LBS))
        assertTrue(Weight(20_412, 20_412).isMixed(KG))
        assertFalse(Weight(20_412, 20_412).isMixed(LBS))
    }

    @Test
    fun `a part outside the total is dropped and the total kept`() {
        assertEquals(both, weightOf(40_412, 20_412))
        assertEquals(Weight(40_412, 0), weightOf(40_412, 0))
        assertEquals(Weight(40_412, 40_412), weightOf(40_412, 40_412))
        assertEquals(Weight(40_412), weightOf(40_412, -1))
        assertEquals(Weight(40_412), weightOf(40_412, 40_413))
        assertEquals(Weight(40_412), weightOf(40_412, null))
    }

    @Test
    fun `45 pounds alone in kg and 20 kg alone in pounds keep their unit`() {
        assertEquals(Weight(20_412, 20_412), null.typed(added(KG), "45"))
        assertEquals(Weight(20_000, 0), null.typed(added(LBS), "20"))
    }

    @Test
    fun `adding the other unit keeps the grams of the first`() {
        assertEquals(both, Weight(20_000).typed(added(KG), "45"))
        assertEquals(both, Weight(20_412).typed(added(LBS), "20"))
        // Grams that no typed text gives.
        assertEquals(Weight(40_415, 20_412), Weight(20_003).typed(added(KG), "45"))
        assertEquals(Weight(40_413, 20_413), Weight(20_413).typed(added(LBS), "20"))
    }

    @Test
    fun `going back to one box leaves no part`() {
        assertEquals(Weight(20_000), both.typed(added(KG), "0"))
        assertEquals(Weight(20_000), both.typed(added(KG), ""))
        assertEquals(Weight(20_412), both.typed(added(LBS), "0"))
        assertEquals(Weight(20_000), Weight(22_268, 2_268).lighter(added(KG)))
        assertEquals(Weight(22_500), Weight(20_000, 0).heavier(main(KG)))
    }

    @Test
    fun `total is the two parts, and changing one leaves the other to the gram`() {
        val parts = listOf(0L, 1L, 999L, 2_268L, 20_003L, 20_412L, 62_505L, 100_000L)
        val texts = listOf("0", "0.01", "1.1", "2,5", "45", "62.5", "137.8")
        listOf(KG, LBS).forEach { shown ->
            parts.forEach { kg ->
                parts.forEach { lb ->
                    val weight = Weight(kg + lb, lb)
                    listOf(main(shown), added(shown)).forEach { box ->
                        val other = WeightBox(box.unit.other, shown, null)
                        val changed =
                            texts.map { weight.typed(box, it)!! } +
                                weight.heavier(box) + weight.lighter(box)!!
                        changed.forEach {
                            assertEquals(
                                "$weight $box $it",
                                it.grams,
                                it.part(box) + it.part(other)
                            )
                            assertEquals("$weight $box $it", weight.part(other), it.part(other))
                        }
                        val text = formatWeight(weight.part(box), box.unit)
                        assertEquals("$weight $box", weight, weight.typed(box, text))
                    }
                }
            }
        }
    }

    @Test
    fun `typing back what is shown keeps a weight without parts to the gram`() {
        // 60.003 kg shows as 60 kg or 132.3 lb, neither of which reads as those grams.
        val weight = Weight(60_003)

        assertEquals(weight, weight.typed(main(KG), "60"))
        assertEquals(weight, weight.typed(main(LBS), "132.3"))
        assertEquals(weight, weight.typed(added(KG), "0"))
        assertEquals(weight, weight.typed(added(LBS), "0"))
    }

    @Test
    fun `typed text gives back the exact part of a replaced weight`() {
        val logged = Weight(40_415, 20_412)

        assertEquals(logged, both.typed(main(KG), "20", logged))
        assertEquals(both, both.typed(main(KG), "20", logged.copy(grams = 45_000)))
        assertEquals(
            Weight(42_915, 20_412),
            Weight(42_912, 20_412).typed(
                main(KG),
                "22.5",
                Weight(42_915, 20_412)
            )
        )
        assertEquals(
            both,
            Weight(22_500).typed(main(KG), "20", null, Weight(20_000)).let {
                it.typed(added(KG), "45")
            }
        )
    }

    @Test
    fun `text that is no number changes nothing`() {
        listOf("abc", ".", "-5", "1e3").forEach {
            assertEquals(both, both.typed(main(KG), it))
            assertEquals(both, both.typed(added(KG), it, Weight(1_000)))
            assertNull(null.typed(main(KG), it))
        }
    }

    @Test
    fun `the limit is for the total, and the part being changed gives way`() {
        listOf(KG, LBS).forEach { shown ->
            listOf(main(shown), added(shown)).forEach { box ->
                val other = WeightBox(box.unit.other, shown, null)
                val typed = both.typed(box, "9".repeat(40))!!
                assertEquals(1_000_000L, typed.grams)
                assertEquals(both.part(other), typed.part(other))
                val full = Weight(1_000_000, 20_412)
                assertEquals(full, full.heavier(box))
            }
        }
        assertEquals(Weight(1_000_000, 900_000), Weight(999_000, 900_000).heavier(main(KG)))
        assertEquals(Weight(1_000_000, 99_100), Weight(999_900, 99_000).heavier(added(KG)))
    }

    @Test
    fun `an empty box is 0, and the whole weight is blank only with both empty`() {
        listOf(KG, LBS).forEach { shown ->
            val main = main(shown)
            val added = added(shown)
            val alone = null.withPart(added, 10_000)!!
            // The main box empty beside a part in the other one is 0.
            assertEquals(alone, alone.typed(main, ""))
            val mixed = alone.withPart(main, 5_000)!!
            assertEquals(alone, mixed.typed(main, " "))
            assertNull(Weight(5_000).typed(main, ""))
            assertNull(null.typed(main, ""))
            assertNull(null.typed(added, ""))
            assertNull(null.typed(added, "0"))
            assertNull(null.lighter(main))
            assertNull(null.lighter(added))
            assertEquals(Weight(0), Weight(0).typed(added, ""))
        }
        assertEquals(Weight(0), null.typed(main(KG), "0"))
    }

    @Test
    fun `each box steps on its own, by its own unit`() {
        assertEquals(Weight(42_912, 20_412), both.heavier(main(KG)))
        assertEquals("50", formatWeight(both.heavier(added(KG)).part(added(KG)), LBS))
        assertEquals("40", formatWeight(both.lighter(added(KG))!!.part(added(KG)), LBS))
        assertEquals(Weight(2_500), null.heavier(main(KG)))
        assertEquals(Weight(2_268, 2_268), null.heavier(added(KG)))
        assertEquals(Weight(2_500, 0), null.heavier(added(LBS)))
    }

    @Test
    fun `the hint steps the main part, or the other when the main one is 0`() {
        assertEquals(both.heavier(main(KG)), both.stepUp(main(KG)))
        assertEquals(both.heavier(main(LBS)), both.stepUp(main(LBS)))
        assertEquals(Weight(65_000), Weight(62_500).stepUp(main(KG)))
        val pounds = Weight(20_412, 20_412)
        assertEquals(pounds.heavier(added(KG)), pounds.stepUp(main(KG)))
    }

    @Test
    fun `two weights read the same only if both boxes do`() {
        listOf(KG, LBS).forEach { shown ->
            assertTrue(both.readsAs(Weight(40_414, 20_413), shown))
            assertFalse(both.readsAs(Weight(40_412), shown))
            assertFalse(both.readsAs(Weight(40_412, 15_412), shown))
        }
        assertTrue(Weight(60_000).readsAs(Weight(60_000, 0), KG))
        assertFalse(Weight(60_000).readsAs(Weight(60_000, 0), LBS))
    }

    private fun side(shown: WeightUnit, bar: Long = 20_000) = WeightBox(shown, shown, bar)

    private fun otherSide(shown: WeightUnit, bar: Long = 20_000) =
        WeightBox(shown.other, shown, bar)

    @Test
    fun `per side, a box shows one side of its part, without the bar`() {
        assertEquals(40_000L, Weight(100_000).inBox(side(KG)))
        assertEquals(100_000L, Weight(100_000).inBox(main(KG)))
        val mixed = Weight(109_072, 9_072)
        assertEquals(40_000L, mixed.inBox(side(KG)))
        assertEquals("10", formatWeight(mixed.inBox(otherSide(KG)), LBS))
        // The part stays whole.
        assertEquals(100_000L, mixed.part(side(KG)))
    }

    @Test
    fun `per side or as a total, a weight keeps its grams unless it is below the bar`() {
        val parts = listOf(0L, 1L, 999L, 2_268L, 20_003L, 20_412L, 62_505L, 100_001L)
        val bars = listOf(0L, 15_000L, 20_000L, 20_412L)
        listOf(KG, LBS).forEach { shown ->
            parts.forEach { kg ->
                parts.forEach { lb ->
                    listOf(Weight(kg + lb, lb), Weight(kg + lb)).forEach { weight ->
                        bars.filter { weight.part(main(shown)) >= it }.forEach { bar ->
                            assertEquals(weight, weight.holdingBar(bar, shown))
                            listOf(side(shown, bar), otherSide(shown, bar)).forEach { box ->
                                val text = formatWeight(weight.inBox(box), box.unit)
                                assertEquals("$weight $box", weight, weight.typed(box, text))
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    fun `45 pounds per side weighs what 90 pounds does`() {
        val total = readWeight("90", LBS)!!

        assertEquals(Weight(total), null.typed(side(LBS, 0), "45"))
        assertEquals(Weight(total, total), null.typed(otherSide(KG, 0), "45"))
        assertEquals(Weight(total + 20_000), null.typed(side(LBS), "45"))
    }

    @Test
    fun `a side steps by 1,25 kg or to the next multiple of 2,5 pounds, from any number`() {
        // 40.3 a side.
        val kilos = Weight(100_600)
        assertEquals("41.55", formatWeight(kilos.heavier(side(KG)).inBox(side(KG)), KG))
        assertEquals("39.05", formatWeight(kilos.lighter(side(KG))!!.inBox(side(KG)), KG))
        // 46 a side, on a 45 lb bar.
        val bar = readWeight("45", LBS)!!
        val pounds = null.typed(side(LBS, bar), "46")!!
        val up = pounds.heavier(side(LBS, bar))
        val down = pounds.lighter(side(LBS, bar))!!
        assertEquals("47.5", formatWeight(up.inBox(side(LBS, bar)), LBS))
        assertEquals("45", formatWeight(down.inBox(side(LBS, bar)), LBS))
        // Doubled before it is rounded.
        assertEquals(bar + readWeight("95", LBS)!!, up.grams)
        assertEquals(Weight(22_500), null.heavier(side(KG)))
    }

    @Test
    fun `a side doesn't go below the bar, and the other box and the bar stay`() {
        assertEquals(Weight(20_000), Weight(21_000).lighter(side(KG)))
        assertEquals(Weight(20_000), Weight(20_000).lighter(side(KG)))
        assertNull(null.lighter(side(KG)))
        val mixed = Weight(109_072, 9_072)
        assertEquals(Weight(111_572, 9_072), mixed.heavier(side(KG)))
        assertEquals(100_000L, mixed.heavier(otherSide(KG)).part(main(KG)))
    }

    @Test
    fun `per side, a blank box is blank, or the bar alone beside the other one`() {
        listOf(KG, LBS).forEach { shown ->
            assertNull(Weight(60_000).typed(side(shown), ""))
            assertNull(null.typed(side(shown), ""))
            assertNull(null.typed(otherSide(shown), ""))
            assertNull(null.typed(otherSide(shown), "0"))
            assertEquals(Weight(20_000), null.typed(side(shown), "0"))
            assertEquals(Weight(60_000), Weight(60_000).typed(otherSide(shown), ""))
            val alone = null.typed(otherSide(shown), "10")!!
            assertEquals(20_000L, alone.part(main(shown)))
            assertEquals(alone, alone.typed(side(shown), ""))
        }
    }

    @Test
    fun `per side, the limit is for the total, bar included`() {
        listOf(KG, LBS).forEach { shown ->
            assertEquals(Weight(1_000_000), null.typed(side(shown), "9".repeat(40)))
            val other = null.typed(otherSide(shown), "9".repeat(40))!!
            assertEquals(1_000_000L, other.grams)
            assertEquals(20_000L, other.part(main(shown)))
            assertEquals(Weight(1_000_000), Weight(999_900).heavier(side(shown)))
        }
        assertEquals(Weight(1_000_000), Weight(990_000).withBar(0, 20_000, KG))
    }

    @Test
    fun `a weight below the bar is raised to it, the other part giving way first`() {
        assertEquals(Weight(20_000), Weight(15_000).holdingBar(20_000, KG))
        // Total kept.
        assertEquals(Weight(40_412, 20_412), Weight(40_412, 30_412).holdingBar(20_000, KG))
        // Total raised, other part used up.
        assertEquals(Weight(20_000), Weight(14_536, 4_536).holdingBar(20_000, KG))
        // Pounds shown: the main part is the pounds.
        assertEquals(Weight(30_000, 20_412), Weight(30_000, 4_536).holdingBar(20_412, LBS))
        assertEquals(Weight(0), Weight(0).holdingBar(null, KG))
        assertEquals(Weight(0), Weight(0).holdingBar(0, KG))
    }

    @Test
    fun `another bar keeps the plates`() {
        assertEquals(Weight(95_000), Weight(100_000).withBar(20_000, 15_000, KG))
        assertEquals(Weight(104_072, 9_072), Weight(109_072, 9_072).withBar(20_000, 15_000, KG))
        assertEquals(Weight(115_000, 95_000), Weight(100_000, 80_000).withBar(0, 15_000, LBS))
        assertEquals(Weight(80_000), Weight(100_000).withBar(20_000, 0, KG))
    }

    @Test
    fun `no bar halves the weight`() {
        assertEquals(30_000L, Weight(60_000).inBox(side(KG, 0)))
        assertEquals(Weight(62_500), Weight(60_000).heavier(side(KG, 0)))
    }

    @Test
    fun `the per-side hint steps the other box where the main one holds no plates`() {
        assertEquals(Weight(102_500), Weight(100_000).stepUp(side(KG)))
        val alone = Weight(29_072, 9_072)
        assertEquals(alone.heavier(otherSide(KG)), alone.stepUp(side(KG)))
    }
}
