package com.luna.workoutjournal.ui.workout

import com.luna.workoutjournal.domain.Loading
import com.luna.workoutjournal.domain.Weight
import com.luna.workoutjournal.domain.WeightBox
import com.luna.workoutjournal.domain.WeightUnit.KG
import com.luna.workoutjournal.domain.WeightUnit.LBS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The set panel typed per side: what it starts as, and what its own toggle and bar do. */
class SetPanelPerSideTest {
    private val perSide = Loading(perSide = true, isBarbell = true)

    private fun correction(weight: Weight?, loading: Loading = perSide, share: Int = 0) =
        Correction(
            setId = "s",
            setNumber = 1,
            sharePercent = share,
            weight = weight,
            reps = 8,
            loggedWeight = weight,
            loading = loading
        )

    private fun Correction.typed(text: String) =
        changed(SetChange.TypedWeight(text, WeightBox(KG, KG, barFor(KG))))

    @Test
    fun `a set below the bar opens as a total, and saving it changes nothing`() {
        val opened = correction(Weight(15_000))

        assertNull(opened.barFor(KG))
        assertEquals(Weight(15_000), opened.savedWeight)
    }

    @Test
    fun `a set at or above the bar, mixed or blank opens per side`() {
        assertEquals(20_000L, correction(Weight(20_000)).barFor(KG))
        assertEquals(20_000L, correction(Weight(100_000)).barFor(KG))
        assertEquals(20_000L, correction(Weight(40_412, 20_412)).barFor(KG))
        assertEquals(20_000L, correction(null).barFor(KG))
        assertEquals(Weight(100_000), correction(Weight(100_000)).savedWeight)
        // 40 kg in all with 30 of them in pounds: the main part is below the bar.
        assertNull(correction(Weight(40_000, 30_000)).barFor(KG))
        // The same in pounds is mostly the main part.
        assertEquals(20_412L, correction(Weight(40_000, 30_000)).barFor(LBS))
    }

    @Test
    fun `an exercise kept as totals, or using body weight, opens as totals`() {
        assertNull(correction(Weight(100_000), Loading(isBarbell = true)).barFor(KG))
        assertNull(correction(Weight(100_000), share = 65).barFor(KG))
    }

    @Test
    fun `a side typed in the panel is doubled, on the bar`() {
        assertEquals(Weight(110_000), correction(Weight(100_000)).typed("45").weight)
        assertEquals(Weight(20_000), correction(null).typed("0").weight)
    }

    @Test
    fun `turning it on keeps the total, and raises one below the bar`() {
        val off = Loading(isBarbell = true)

        val on = correction(Weight(100_000), off).changed(SetChange.PerSide(true, KG))
        val raised = correction(Weight(15_000)).changed(SetChange.PerSide(true, KG))

        assertEquals(20_000L, on.barFor(KG))
        assertEquals(Weight(100_000), on.weight)
        assertEquals(20_000L, raised.barFor(KG))
        assertEquals(Weight(20_000), raised.weight)
    }

    @Test
    fun `turning it off keeps the weight, and stays off`() {
        val off = correction(Weight(100_000)).changed(SetChange.PerSide(false, KG))

        assertNull(off.barFor(KG))
        assertEquals(Weight(100_000), off.weight)
    }

    @Test
    fun `another bar keeps the plates, for this set`() {
        val changed = correction(Weight(100_000)).changed(SetChange.Bar(15_000, KG))

        assertEquals(15_000L, changed.barFor(KG))
        assertEquals(Weight(95_000), changed.weight)
        assertEquals(Weight(95_000), changed.savedWeight)
        // Back below what the set started with, it stays per side: the user chose.
        val none = changed.changed(SetChange.Bar(0, KG))
        assertEquals(Weight(80_000), none.weight)
        assertEquals(0L, none.barFor(KG))
    }
}
