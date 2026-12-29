package com.luna.workoutjournal.ui.workout

import com.luna.workoutjournal.domain.Plan
import com.luna.workoutjournal.domain.PreFill
import com.luna.workoutjournal.domain.SetValues
import com.luna.workoutjournal.domain.Weight
import com.luna.workoutjournal.domain.WeightBox
import com.luna.workoutjournal.domain.WeightUnit.KG
import com.luna.workoutjournal.domain.WeightUnit.LBS
import com.luna.workoutjournal.domain.WorkoutSet
import com.luna.workoutjournal.domain.both
import com.luna.workoutjournal.domain.formatWeight
import com.luna.workoutjournal.ui.playlists.PlanField
import com.luna.workoutjournal.ui.workout.SetChange
import com.luna.workoutjournal.ui.workout.SetChange.TypedWeight
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The workout's weight in two boxes, a kg part and an lb part. */
@OptIn(ExperimentalCoroutinesApi::class)
class MixedWeightWorkoutTest : WorkoutViewModelFixture() {
    private fun mixed(share: Int = 0, logged: Int = share) = exercise(
        "bench",
        share = share,
        lastTime = listOf(SetValues(1, both, 10, logged))
    )

    private fun mixedSet() = WorkoutSet("set1", 1, both, 10, 0, 0, 0, 1)

    @Test
    fun `last time's two parts fill set 1 and are logged`() = test {
        show(mixed())
        val viewModel = opened()

        assertEquals(both, viewModel.shown.weight)
        viewModel.log()

        assertEquals(listOf("logSet workout bench 1 40412 lb 20412 10"), workouts.writes)
    }

    @Test
    fun `after a warm-up the boxes are back to both parts of the working set`() = test {
        show(mixed())
        val viewModel = opened()
        viewModel.setWarmUp(true)
        viewModel.lighter(KG.mainBox)

        viewModel.log()
        show(mixed().copy(warmUps = listOf(mixedSet().copy(isWarmUp = true))))

        assertEquals(
            listOf("logSet workout bench 1 37912 lb 20412 10 warm-up"),
            workouts.writes
        )
        assertEquals(both, viewModel.shown.weight)
    }

    @Test
    fun `a step changes the main part only, and is kept until logged`() = test {
        show(mixed(), fly)
        val viewModel = opened()

        viewModel.heavier(KG.mainBox)
        viewModel.select("fly")
        viewModel.select("bench")

        assertEquals(Weight(42_912, 20_412), viewModel.shown.weight)
    }

    @Test
    fun `a box being typed is committed to its own part on leaving, a step and log`() = test {
        show(mixed(), fly)
        val viewModel = opened()
        viewModel.startTyping(KG.mainBox)
        viewModel.typed("25")
        viewModel.select("fly")
        viewModel.select("bench")
        assertEquals(Weight(45_412, 20_412), viewModel.shown.weight)

        viewModel.startTyping(KG.mainBox)
        viewModel.typed("30")
        viewModel.heavier(KG.mainBox)
        assertEquals(Weight(52_912, 20_412), viewModel.shown.weight)

        viewModel.startTyping(KG.mainBox)
        viewModel.typed("35")
        viewModel.log()

        assertEquals(listOf("logSet workout bench 1 55412 lb 20412 10"), workouts.writes)
    }

    @Test
    fun `typing back what a box shows keeps both parts`() = test {
        show(mixed())
        val viewModel = opened()

        viewModel.type(PlanField.Weight, "20")

        assertEquals(both, viewModel.shown.weight)
    }

    @Test
    fun `neither part crosses kinds of body weight use`() = test {
        listOf(0 to 100, 100 to 0).forEach { (logged, now) ->
            show(mixed(share = now, logged = logged), bodyWeight = 70_000)
            assertNull(opened().shown.weight)
        }
    }

    @Test
    fun `two shares above 0 still carry both parts`() = test {
        show(mixed(share = 50, logged = 65), bodyWeight = 70_000)

        assertEquals(both, opened().shown.weight)
    }

    @Test
    fun `both parts of a changed weight go when body weight use changes`() = test {
        show(mixed())
        val viewModel = opened()
        viewModel.heavier(KG.mainBox)

        show(mixed().copy(sharePercent = 50), bodyWeight = 70_000)

        assertNull(viewModel.shown.weight)
    }

    private fun earnedMixed(weight: Weight) = exercise(
        "bench",
        plan = Plan(sets = 3, reps = 5),
        lastTime = (1..3).map { SetValues(it, weight, 5, 0) }
    ).copy(lastTimePlan = Plan(sets = 3, reps = 5))

    @Test
    fun `the hint steps the main part of a mixed weight, and a step back restores it`() = test {
        show(earnedMixed(both))
        val viewModel = opened()
        assertEquals(both, viewModel.shown.heavierFrom)

        viewModel.goHeavier(KG.mainBox)
        assertEquals(Weight(42_912, 20_412), viewModel.shown.weight)
        assertNull(viewModel.shown.heavierFrom)

        viewModel.lighter(KG.mainBox)
        assertEquals(both, viewModel.shown.weight)
        assertEquals(both, viewModel.shown.heavierFrom)
    }

    @Test
    fun `the hint steps the lb part when there is no kg`() = test {
        show(earnedMixed(Weight(20_412, 20_412)))
        val viewModel = opened()

        viewModel.goHeavier(KG.mainBox)

        assertEquals("50", formatWeight(viewModel.shown.weight!!.lbPartGrams!!, LBS))
    }

    @Test
    fun `last time's weight is taken only where both boxes read the same`() {
        val near = PreFill(Weight(40_413, 20_413))
        val other = PreFill(Weight(40_412, 15_000))

        assertEquals(PreFill(both), near.readingAs(both, KG))
        assertEquals(other, other.readingAs(both, KG))
    }

    @Test
    fun `a correction starts with both parts and saves both`() = test {
        show(mixed().logged(mixedSet()))
        val viewModel = opened()
        viewModel.openCorrection("set1")
        assertEquals(both, viewModel.state.correction!!.weight)
        viewModel.saveCorrection()

        viewModel.openCorrection("set1")
        viewModel.adjust(TypedWeight("25", KG.mainBox))
        viewModel.saveCorrection()

        assertEquals(
            listOf("correctSet set1 40412 lb 20412 10", "correctSet set1 45412 lb 20412 10"),
            workouts.writes
        )
    }

    /** 20 and 45 typed into the two boxes, then each stepped once: 22.5 kg and 50 lb. */
    private fun WorkoutViewModel.enterBoth() {
        bothParts.forEach(::adjust)
        saveCorrection()
    }

    @Test
    fun `both parts are typed, stepped and saved in an open workout's set`() = test {
        show(bench.logged(set(1, 60_000, 10)))
        val viewModel = opened()
        viewModel.openCorrection("set1")

        viewModel.enterBoth()

        assertEquals("correctSet set1 45180 lb 22680 10", workouts.writes.single())
    }

    @Test
    fun `both parts are typed, stepped and saved in a warm-up`() = test {
        show(bench.logged(set(1, 60_000, 10, sequence = 2)).warmedUp(warmUp(1)))
        val viewModel = opened()
        viewModel.openCorrection("warm1")

        viewModel.enterBoth()

        assertEquals("correctSet warm1 45180 lb 22680 10", workouts.writes.single())
    }

    private fun WorkoutViewModel.correction() = state.correction!!

    @Test
    fun `the other box opens on a tap and stays while it is changed`() = test {
        show(bench.logged(set(1, 20_000, 10)))
        val viewModel = opened()
        viewModel.openCorrection("set1")
        assertFalse(viewModel.correction().showsOther(KG))

        viewModel.adjust(SetChange.Mix)

        assertTrue(viewModel.correction().showsOther(KG))
        assertEquals(Weight(20_000), viewModel.correction().weight)
        viewModel.adjust(SetChange.TypedWeight("0", lbBox))
        assertEquals(Weight(20_000), viewModel.correction().weight)
    }

    @Test
    fun `a mixed set shows both boxes, and the lb part to 0 leaves no parts`() = test {
        show(mixed().logged(mixedSet()))
        val viewModel = opened()
        viewModel.openCorrection("set1")
        assertTrue(viewModel.correction().showsOther(KG))

        viewModel.adjust(SetChange.TypedWeight("0", lbBox))

        assertEquals(Weight(20_000), viewModel.correction().weight)
        assertTrue(viewModel.correction().showsOther(KG))
        viewModel.saveCorrection()
        assertEquals("correctSet set1 20000 10", workouts.writes.single())
    }

    @Test
    fun `a box stepped down to 0 stays`() = test {
        show(bench.logged(set(1, 20_000, 10)))
        val viewModel = opened()
        viewModel.openCorrection("set1")
        viewModel.adjust(SetChange.Heavier(lbBox))

        viewModel.adjust(SetChange.Lighter(lbBox))

        assertEquals(Weight(20_000), viewModel.correction().weight)
        assertTrue(viewModel.correction().showsOther(KG))
    }

    @Test
    fun `typing back what both boxes show keeps the exact grams`() = test {
        show(mixed().logged(mixedSet()))
        val viewModel = opened()
        viewModel.openCorrection("set1")

        viewModel.adjust(SetChange.TypedWeight("30", kgBox))
        viewModel.adjust(SetChange.TypedWeight("20", kgBox))
        viewModel.adjust(SetChange.TypedWeight("50", lbBox))
        viewModel.adjust(SetChange.TypedWeight("45", lbBox))

        assertEquals(both, viewModel.correction().weight)
    }

    @Test
    fun `a blank box is nothing in it, and both blank is no weight`() = test {
        show(mixed().logged(mixedSet()))
        val viewModel = opened()
        viewModel.openCorrection("set1")

        viewModel.adjust(SetChange.TypedWeight("", kgBox))
        assertEquals(Weight(20_412, 20_412), viewModel.correction().weight)
        viewModel.adjust(SetChange.TypedWeight("20", kgBox))
        viewModel.adjust(SetChange.TypedWeight("", lbBox))
        assertEquals(Weight(20_000), viewModel.correction().weight)
        viewModel.adjust(SetChange.TypedWeight("", kgBox))
        assertNull(viewModel.correction().weight)
        assertFalse(viewModel.correction().canSave)
    }

    private fun WorkoutViewModel.typeIn(box: WeightBox, text: String) {
        startTyping(box)
        typed(text)
    }

    @Test
    fun `both boxes are typed and logged in one tap`() = test {
        show(bench)
        val viewModel = opened()

        viewModel.typeIn(kgBox, "20")
        viewModel.mix()
        viewModel.typeIn(lbBox, "45")
        viewModel.log()

        assertEquals(listOf("logSet workout bench 1 40412 lb 20412 10"), workouts.writes)
    }

    @Test
    fun `a warm-up with parts is logged whole, and the boxes go back`() = test {
        show(bench)
        val viewModel = opened()
        viewModel.setWarmUp(true)
        viewModel.typeIn(kgBox, "20")
        viewModel.mix()
        viewModel.typeIn(lbBox, "45")

        viewModel.log()

        assertEquals(
            listOf("logSet workout bench 1 40412 lb 20412 10 warm-up"),
            workouts.writes
        )
        assertEquals(Weight(60_000), viewModel.shown.weight)
    }

    @Test
    fun `the other box opens on a tap for that exercise, and closes after a log`() = test {
        show(bench, fly)
        val viewModel = opened()
        assertFalse(viewModel.shown.showsOther(KG))

        viewModel.mix()
        assertTrue(viewModel.shown.showsOther(KG))
        viewModel.select("fly")
        assertFalse(viewModel.shown.showsOther(KG))
        viewModel.select("bench")
        assertTrue(viewModel.shown.showsOther(KG))

        viewModel.log()
        show(bench.logged(set(1, 60_000, 10)), fly)

        assertFalse(viewModel.shown.showsOther(KG))
    }

    @Test
    fun `the other box closes after a warm-up too`() = test {
        show(bench)
        val viewModel = opened()
        viewModel.setWarmUp(true)
        viewModel.mix()

        viewModel.log()
        show(bench.copy(warmUps = listOf(set(1, 60_000, 10).copy(isWarmUp = true))))

        assertFalse(viewModel.shown.showsOther(KG))
    }

    @Test
    fun `a mixed weight shows both boxes, and stays open while its part is changed`() = test {
        show(mixed())
        val viewModel = opened()
        assertTrue(viewModel.shown.showsOther(KG))

        viewModel.typeIn(lbBox, "0")
        assertTrue(viewModel.shown.showsOther(KG))
        viewModel.commitTyped()

        assertEquals(Weight(20_000), viewModel.shown.weight)
        assertTrue(viewModel.shown.showsOther(KG))
    }

    @Test
    fun `a box stepped down to 0 stays open in a workout`() = test {
        show(exercise("bench", lastTime = listOf(SetValues(1, Weight(2_268, 2_268), 10, 0))))
        val viewModel = opened()

        viewModel.lighter(lbBox)

        assertEquals(Weight(0), viewModel.shown.weight)
        assertTrue(viewModel.shown.showsOther(KG))
    }

    @Test
    fun `the lb box steps by 5 and leaves the kg part`() = test {
        show(mixed())
        val viewModel = opened()

        viewModel.heavier(lbBox)

        assertEquals(Weight(42_680, 22_680), viewModel.shown.weight)
    }

    @Test
    fun `text in a box is read as it was started, after a merge changes the unit`() = test {
        // Each box ends up as the other one, or as the main one, after the merge.
        listOf(
            Triple(WeightBox(KG, KG, null), "25", Weight(45_412, 20_412)),
            Triple(WeightBox(LBS, LBS, null), "50", Weight(42_680, 22_680))
        ).forEach { (box, text, expected) ->
            val merged = if (box.shown == KG) LBS else KG
            show(mixed().copy(unit = box.shown))
            val viewModel = opened()
            viewModel.typeIn(box, text)

            show(mixed().copy(unit = merged))
            viewModel.log()

            assertEquals(expected, viewModel.shown.weight)
        }
        assertEquals(
            listOf(
                "logSet workout bench 1 45412 lb 20412 10",
                "logSet workout bench 1 42680 lb 22680 10"
            ),
            workouts.writes
        )
    }

    @Test
    fun `text in the other box keeps its unit, after a merge makes it the main one`() = test {
        // The weight has no parts, so it belongs to the box that was the main one.
        listOf(
            Triple(WeightBox(LBS, KG, null), "45", Weight(20_000)),
            Triple(WeightBox(KG, LBS, null), "20", Weight(20_412))
        ).forEach { (box, text, lifted) ->
            val bench = exercise("bench", lastTime = listOf(SetValues(1, lifted, 10, 0)))
            show(bench.copy(unit = box.shown))
            val viewModel = opened()
            viewModel.typeIn(box, text)

            show(bench.copy(unit = box.unit))
            viewModel.log()

            assertEquals(Weight(40_412, 20_412), viewModel.shown.weight)
        }
        assertEquals(List(2) { "logSet workout bench 1 40412 lb 20412 10" }, workouts.writes)
    }

    @Test
    fun `a weight dropped when body weight use changes logs nothing in that tap`() = test {
        listOf(kgBox, lbBox).forEach { box ->
            show(bench)
            val viewModel = opened()
            viewModel.typeIn(box, "62.5")

            show(bench.copy(sharePercent = 50), bodyWeight = 70_000)
            viewModel.log()

            assertEquals(emptyList<String>(), workouts.writes)
        }
    }

    @Test
    fun `the next tap after a dropped weight logs what is shown`() = test {
        show(bench)
        val viewModel = opened()
        viewModel.typeIn(kgBox, "62.5")
        show(bench.copy(sharePercent = 50), bodyWeight = 70_000)
        viewModel.log()

        advanceTimeBy(501)
        viewModel.log()

        assertEquals(listOf("logSet workout bench 1 0 10 share 50"), workouts.writes)
    }

    @Test
    fun `a double tap on a dropped weight logs nothing`() = test {
        show(bench)
        val viewModel = opened()
        viewModel.typeIn(kgBox, "62.5")
        show(bench.copy(sharePercent = 50), bodyWeight = 70_000)

        viewModel.log()
        viewModel.log()
        advanceTimeBy(499)
        viewModel.log()
        assertEquals(emptyList<String>(), workouts.writes)

        advanceTimeBy(2)
        viewModel.log()
        assertEquals(listOf("logSet workout bench 1 0 10 share 50"), workouts.writes)
    }

    @Test
    fun `a box that lost focus first drops the weight and the tap logs nothing`() = test {
        show(bench)
        val viewModel = opened()
        viewModel.typeIn(kgBox, "62.5")
        show(bench.copy(sharePercent = 50), bodyWeight = 70_000)

        viewModel.commitTyped()
        viewModel.log()

        assertEquals(emptyList<String>(), workouts.writes)
    }

    @Test
    fun `a failed save keeps both parts and logs them on the next try`() = test {
        show(mixed())
        val viewModel = opened()
        viewModel.heavier(lbBox)
        workouts.failing = true

        viewModel.log()

        assertTrue(viewModel.state.saveFailed)
        assertEquals(Weight(42_680, 22_680), viewModel.shown.weight)

        workouts.failing = false
        advanceTimeBy(501)
        viewModel.log()
        assertEquals("logSet workout bench 1 42680 lb 22680 10", workouts.writes.last())
        assertFalse(viewModel.state.saveFailed)
    }

    @Test
    fun `set 2 logs both parts of today's set 1`() = test {
        show(bench.logged(WorkoutSet("set1", 1, both, 10, 0, 0, 0, 1)))
        val viewModel = opened()

        viewModel.log()

        assertEquals(listOf("logSet workout bench 2 40412 lb 20412 8"), workouts.writes)
    }

    @Test
    fun `a last time with parts and other body weight use logs neither part`() = test {
        show(mixed(share = 0, logged = 100))
        opened().log()
        assertEquals(emptyList<String>(), workouts.writes)

        show(mixed(share = 100, logged = 0), bodyWeight = 70_000)
        opened().log()

        assertEquals(listOf("logSet workout bench 1 0 10 share 100"), workouts.writes)
    }

    @Test
    fun `changed parts are not logged once body weight use changes`() = test {
        show(mixed())
        val viewModel = opened()
        viewModel.heavier(lbBox)

        show(mixed().copy(sharePercent = 50), bodyWeight = 70_000)
        viewModel.log()

        assertEquals(listOf("logSet workout bench 1 0 10 share 50"), workouts.writes)
    }

    @Test
    fun `45 lb alone has the hint, which offers 50`() = test {
        val alone = Weight(20_412, 20_412)
        show(earnedMixed(alone))
        val viewModel = opened()

        assertEquals(alone, viewModel.shown.heavierFrom)
        assertEquals(Weight(22_680, 22_680), weightAbove(alone, KG.mainBox))
    }

    @Test
    fun `the hint goes once a part changes, the same total in other parts too`() = test {
        show(earnedMixed(Weight(45_359)))
        val viewModel = opened()
        assertEquals(Weight(45_359), viewModel.shown.heavierFrom)

        viewModel.typeIn(kgBox, "0")
        viewModel.mix()
        viewModel.typeIn(lbBox, "100")
        viewModel.commitTyped()

        assertEquals(Weight(45_359, 45_359), viewModel.shown.weight)
        assertNull(viewModel.shown.heavierFrom)
    }

    @Test
    fun `closing the other box drops its part, and the log has the main one only`() = test {
        show(mixed())
        val viewModel = opened()

        viewModel.closeOtherBox(KG)

        assertEquals(Weight(20_000), viewModel.shown.weight)
        assertFalse(viewModel.shown.showsOther(KG))
        viewModel.log()
        assertEquals(listOf("logSet workout bench 1 20000 10"), workouts.writes)
    }

    @Test
    fun `an opened box that was never filled closes and changes nothing`() = test {
        show(fly)
        val viewModel = opened()
        val before = viewModel.shown.weight
        viewModel.mix()

        viewModel.closeOtherBox(KG)

        assertEquals(before, viewModel.shown.weight)
        assertFalse(viewModel.shown.showsOther(KG))
    }

    @Test
    fun `closing the only filled box leaves the weight blank, not 0`() = test {
        show(exercise("fly"))
        val viewModel = opened()
        assertNull(viewModel.shown.weight)
        viewModel.mix()
        viewModel.startTyping(WeightBox(LBS, KG, null))
        viewModel.typed("45")

        viewModel.closeOtherBox(KG)

        assertNull(viewModel.shown.weight)
    }

    @Test
    fun `a correction with nothing in the main box closes to blank`() {
        val lbOnly = Weight(20_412, 20_412)
        val open = Correction("set1", 1, 0, lbOnly, 10, loggedWeight = lbOnly)

        val closed = open.changed(SetChange.CloseOther(KG))

        assertNull(closed.weight)
        assertFalse(closed.canSave)
    }

    @Test
    fun `a correction's other box closes without its part`() {
        val open = Correction("set1", 1, 0, both, 10, loggedWeight = both)

        val closed = open.changed(SetChange.CloseOther(KG))

        assertEquals(Weight(20_000), closed.weight)
        assertFalse(closed.showsOther(KG))
        assertTrue(closed.canSave)
    }
}
