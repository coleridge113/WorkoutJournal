package com.luna.workoutjournal.ui.past

import com.luna.workoutjournal.data.FakePastWorkoutRepository
import com.luna.workoutjournal.domain.DayWorkout
import com.luna.workoutjournal.domain.HeatLevel
import com.luna.workoutjournal.domain.Loading
import com.luna.workoutjournal.domain.PastExercise
import com.luna.workoutjournal.domain.PastWorkout
import com.luna.workoutjournal.domain.Plan
import com.luna.workoutjournal.domain.SetBasis
import com.luna.workoutjournal.domain.Today
import com.luna.workoutjournal.domain.WORKOUT_NOTE_LENGTH
import com.luna.workoutjournal.domain.Weight
import com.luna.workoutjournal.domain.WeightBox
import com.luna.workoutjournal.domain.WeightUnit
import com.luna.workoutjournal.domain.WeightUnit.KG
import com.luna.workoutjournal.domain.WeightUnit.LBS
import com.luna.workoutjournal.domain.WorkoutSet
import com.luna.workoutjournal.domain.both
import com.luna.workoutjournal.ui.workout.SetChange
import com.luna.workoutjournal.ui.workout.SetChange.FewerReps
import com.luna.workoutjournal.ui.workout.SetChange.Heavier
import com.luna.workoutjournal.ui.workout.SetChange.Lighter
import com.luna.workoutjournal.ui.workout.SetChange.MoreReps
import com.luna.workoutjournal.ui.workout.SetChange.TypedReps
import com.luna.workoutjournal.ui.workout.SetChange.TypedWeight
import com.luna.workoutjournal.ui.workout.WorkoutQueue
import com.luna.workoutjournal.ui.workout.mainBox
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PastWorkoutViewModelTest {
    private val kgBox = WeightBox(WeightUnit.KG, WeightUnit.KG, null)
    private val lbBox = WeightBox(WeightUnit.LBS, WeightUnit.KG, null)
    private val bothParts = listOf(
        SetChange.TypedWeight("20", kgBox),
        SetChange.Mix,
        SetChange.TypedWeight("45", lbBox),
        SetChange.Heavier(lbBox),
        SetChange.Heavier(kgBox)
    )

    private val dispatcher = UnconfinedTestDispatcher()
    private val past = FakePastWorkoutRepository()
    private val queue = WorkoutQueue(CoroutineScope(dispatcher))
    private val date = LocalDate.parse("2026-12-27")

    private fun set(id: String, number: Int, grams: Long, reps: Int) =
        WorkoutSet(id, number, Weight(grams), reps, 70_000, 0, 0, number)

    private fun exercise(
        id: String,
        vararg sets: WorkoutSet,
        share: Int? = 0,
        plan: Plan = Plan(3, 10, null),
        basis: SetBasis? = SetBasis(70_000, share ?: 0)
    ) = PastExercise(id, id, share, plan, sets.toList(), basis)

    // Two weights that neither unit shows exactly: 62.5 kg is 137.8 lb, and
    // 63,503 g is 140 lb and 63.5 kg.
    private val bench =
        exercise("bench", set("b1", 1, 62_500, 8), set("b2", 2, 63_503, 6))
    private val squat = exercise("squat", set("s1", 1, 62_500, 5))
    private val pullUp = exercise("pullup", share = 100)
    private val fly = exercise("fly", plan = Plan(3, 12, 20_000))
    private val curl = exercise("curl", plan = Plan(3, 12, null))
    private val row = exercise("row", share = null, basis = null)

    private val workout = workout(bench, squat, pullUp, fly, curl, row)

    private fun workout(vararg exercises: PastExercise) = PastWorkout(
        DayWorkout("w", date, "Pull day", 1_000_000, HeatLevel.THREE),
        exercises.toList()
    )

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun test(body: suspend TestScope.() -> Unit) = runTest(dispatcher) { body() }

    private fun viewModel() = PastWorkoutViewModel("w", past, queue, Today { date })

    private fun TestScope.watched(): PastWorkoutViewModel {
        val viewModel = viewModel()
        backgroundScope.launch(dispatcher) { viewModel.uiState.collect {} }
        return viewModel
    }

    private suspend fun TestScope.opened(shown: PastWorkout = workout): PastWorkoutViewModel {
        past.past.emit(shown)
        return watched()
    }

    private val PastWorkoutViewModel.state get() = uiState.value

    private val PastWorkoutViewModel.panel get() = state.panel!!

    @Test
    fun `nothing shows and nothing closes while loading`() = test {
        val viewModel = viewModel()
        val seen = mutableListOf<PastWorkoutUiState>()
        backgroundScope.launch(dispatcher) { viewModel.uiState.toList(seen) }

        assertNull(viewModel.state.workout)
        assertFalse(seen.any { it.goBack || it.failed })
    }

    @Test
    fun `the page shows the workout and today's date`() = test {
        val viewModel = opened()

        assertEquals(workout, viewModel.state.workout)
        assertEquals(date, viewModel.state.today)
        assertNull(viewModel.state.panel)
    }

    @Test
    fun `a saved set and a missed one start as the exercise is loaded`() = test {
        val loaded = Loading(perSide = true, isBarbell = true)
        val heavy = exercise("heavy", set("h1", 1, 100_000, 8)).copy(loading = loaded)
        val light = exercise("light", set("l1", 1, 15_000, 8)).copy(loading = loaded)
        val viewModel = opened(workout(heavy, light))

        viewModel.openSet("h1")
        assertEquals(20_000L, viewModel.panel.barFor(WeightUnit.KG))
        assertEquals(Weight(100_000), viewModel.panel.savedWeight)
        viewModel.closePanel()

        viewModel.openSet("l1")
        assertNull(viewModel.panel.barFor(WeightUnit.KG))
        assertEquals(Weight(15_000), viewModel.panel.savedWeight)
        viewModel.closePanel()

        viewModel.addSet("heavy")
        assertEquals(20_000L, viewModel.panel.barFor(WeightUnit.KG))
        viewModel.closePanel()

        viewModel.addSet("light")
        assertNull(viewModel.panel.barFor(WeightUnit.KG))
        assertEquals(Weight(15_000), viewModel.panel.savedWeight)
    }

    @Test
    fun `a workout that is already gone closes the page, once`() = test {
        past.past.emit(null)
        val viewModel = watched()

        assertTrue(viewModel.state.goBack)
        viewModel.wentBack()
        assertFalse(viewModel.state.goBack)
        past.past.emit(null)
        assertFalse(viewModel.state.goBack)
    }

    @Test
    fun `a workout deleted elsewhere closes the page, which keeps what it showed`() = test {
        val viewModel = opened()
        viewModel.openSet("b1")

        past.past.emit(null)

        assertTrue(viewModel.state.goBack)
        assertEquals(workout, viewModel.state.workout)
        assertNull(viewModel.state.panel)
        viewModel.wentBack()
        assertFalse(viewModel.state.goBack)
    }

    @Test
    fun `a read that fails, then works`() = test {
        past.readFailing = true
        val viewModel = opened()
        assertTrue(viewModel.state.failed)

        past.readFailing = false
        viewModel.retry()

        assertFalse(viewModel.state.failed)
        assertEquals(workout, viewModel.state.workout)
    }

    @Test
    fun `a set opens with its numbers`() = test {
        val viewModel = opened()

        viewModel.openSet("b2")

        val panel = viewModel.panel
        assertEquals("b2", panel.setId)
        assertEquals(2, panel.setNumber)
        assertEquals(63_503L, panel.weight?.grams)
        assertEquals(6, panel.reps)
        viewModel.closePanel()
        assertNull(viewModel.state.panel)
    }

    @Test
    fun `a set focused and saved in pounds keeps the exact grams`() = test {
        val viewModel = opened()
        viewModel.openSet("b1")

        viewModel.adjust(TypedWeight("137.8", LBS.mainBox))
        viewModel.save()

        assertEquals(listOf("correct b1 62500 8"), past.changes)
    }

    @Test
    fun `a set focused and saved in kg keeps the exact grams`() = test {
        val viewModel = opened()
        viewModel.openSet("b2")

        viewModel.adjust(TypedWeight("63.5", KG.mainBox))
        viewModel.save()

        assertEquals(listOf("correct b2 63503 6"), past.changes)
    }

    @Test
    fun `typing a set's weight back gives its exact grams, in both units`() = test {
        val viewModel = opened()

        viewModel.openSet("b2")
        viewModel.adjust(TypedWeight("70", KG.mainBox))
        viewModel.adjust(TypedWeight("63.5", KG.mainBox))
        viewModel.save()
        viewModel.openSet("b1")
        viewModel.adjust(TypedWeight("150", LBS.mainBox))
        viewModel.adjust(TypedWeight("137.8", LBS.mainBox))
        viewModel.save()

        assertEquals(listOf("correct b2 63503 6", "correct b1 62500 8"), past.changes)
    }

    @Test
    fun `typed and stepped numbers are saved`() = test {
        val viewModel = opened()
        viewModel.openSet("b1")

        viewModel.adjust(TypedWeight("70", KG.mainBox))
        viewModel.adjust(TypedReps("12"))
        viewModel.adjust(Heavier(KG.mainBox))
        viewModel.adjust(Heavier(KG.mainBox))
        viewModel.adjust(Lighter(KG.mainBox))
        viewModel.adjust(MoreReps)
        viewModel.adjust(MoreReps)
        viewModel.adjust(FewerReps)
        viewModel.save()

        assertEquals(listOf("correct b1 72500 13"), past.changes)
        assertNull(viewModel.state.panel)
    }

    @Test
    fun `a missed set starts from the exercise's previous one`() = test {
        val viewModel = opened()

        viewModel.addSet("bench")

        val panel = viewModel.panel
        assertNull(panel.setId)
        assertEquals(3, panel.setNumber)
        assertEquals(63_503L, panel.weight?.grams)
        assertEquals(6, panel.reps)
    }

    @Test
    fun `a missed set focused and saved keeps the exact grams, in both units`() = test {
        val viewModel = opened()

        viewModel.addSet("bench")
        viewModel.adjust(TypedWeight("63.5", KG.mainBox))
        viewModel.save()
        viewModel.addSet("squat")
        viewModel.adjust(TypedWeight("137.8", LBS.mainBox))
        viewModel.save()

        assertEquals(listOf("add w bench 3 63503 6", "add w squat 2 62500 5"), past.changes)
    }

    @Test
    fun `typing a missed set's weight back gives its exact grams, in both units`() = test {
        val viewModel = opened()

        viewModel.addSet("bench")
        viewModel.adjust(TypedWeight("70", KG.mainBox))
        viewModel.adjust(TypedWeight("63.5", KG.mainBox))
        viewModel.save()
        viewModel.addSet("squat")
        viewModel.adjust(TypedWeight("150", LBS.mainBox))
        viewModel.adjust(TypedWeight("137.8", LBS.mainBox))
        viewModel.save()

        assertEquals(listOf("add w bench 3 63503 6", "add w squat 2 62500 5"), past.changes)
    }

    @Test
    fun `with no set of it, a missed one starts from the plan`() = test {
        val viewModel = opened()

        viewModel.addSet("fly")

        assertEquals(1, viewModel.panel.setNumber)
        viewModel.save()
        assertEquals(listOf("add w fly 1 20000 12"), past.changes)
    }

    @Test
    fun `a blank weight is nothing added to the body's`() = test {
        val viewModel = opened()
        viewModel.addSet("pullup")
        assertNull(viewModel.panel.weight?.grams)
        assertEquals(100, viewModel.panel.sharePercent)

        viewModel.save()

        assertEquals(listOf("add w pullup 1 0 10"), past.changes)
    }

    @Test
    fun `a set can't be saved while a weight box holds no number`() = test {
        val viewModel = opened()
        viewModel.addSet("curl")
        viewModel.adjust(TypedWeight("20", KG.mainBox))
        viewModel.adjust(TypedReps("8"))

        viewModel.adjust(TypedWeight("2..5", KG.mainBox))
        assertFalse(viewModel.panel.canSave)
        viewModel.save()
        assertEquals(emptyList<String>(), past.changes)

        viewModel.adjust(SetChange.LeftBox)
        assertTrue(viewModel.panel.canSave)
    }

    @Test
    fun `a blank weight can't be saved without body weight`() = test {
        val viewModel = opened()
        viewModel.addSet("curl")
        assertFalse(viewModel.panel.canSave)

        viewModel.save()

        assertEquals(emptyList<String>(), past.changes)
        assertFalse(viewModel.panel.saving)
    }

    @Test
    fun `a set that can't be counted has no panel`() = test {
        val viewModel = opened()

        viewModel.addSet("row")

        assertNull(viewModel.state.panel)
    }

    @Test
    fun `while a write runs, nothing else is written`() = test {
        val viewModel = opened()
        viewModel.addSet("bench")
        past.gate = CompletableDeferred()

        viewModel.save()
        viewModel.save()
        viewModel.askDelete()
        viewModel.delete()
        viewModel.closePanel()
        viewModel.openSet("b1")
        viewModel.save()
        viewModel.askRemove()
        viewModel.remove()
        past.gate!!.complete(Unit)

        assertEquals(listOf("add w bench 3 63503 6"), past.changes)
    }

    @Test
    fun `a failed save keeps the panel and its numbers, and can be tried again`() = test {
        val viewModel = opened()
        viewModel.openSet("b1")
        viewModel.adjust(MoreReps)
        past.failing = true

        viewModel.save()

        assertTrue(viewModel.panel.failed)
        assertFalse(viewModel.panel.saving)
        assertEquals(9, viewModel.panel.reps)
        assertFalse(viewModel.state.saveFailed)

        past.failing = false
        viewModel.save()

        assertEquals(listOf("correct b1 62500 9"), past.changes)
        assertNull(viewModel.state.panel)
    }

    @Test
    fun `a save that fails after the panel closed is shown on the page`() = test {
        val viewModel = opened()
        viewModel.openSet("b1")
        past.gate = CompletableDeferred()
        past.failing = true

        viewModel.save()
        viewModel.closePanel()
        past.gate!!.complete(Unit)

        assertTrue(viewModel.state.saveFailed)
        assertNull(viewModel.state.panel)
    }

    @Test
    fun `a set refused for its number takes the next one, to be tried again`() = test {
        val viewModel = opened()
        viewModel.addSet("bench")
        past.accepted = false
        past.gate = CompletableDeferred()
        viewModel.save()
        past.past.emit(
            workout(
                exercise(
                    "bench",
                    set("b1", 1, 62_500, 8),
                    set("b2", 2, 63_503, 6),
                    set("b3", 3, 60_000, 5)
                )
            )
        )

        past.gate!!.complete(Unit)

        assertTrue(viewModel.panel.failed)
        assertEquals(4, viewModel.panel.setNumber)
        past.accepted = true
        viewModel.save()

        assertEquals(
            listOf("add w bench 3 63503 6", "add w bench 4 63503 6"),
            past.changes
        )
        assertNull(viewModel.state.panel)
    }

    @Test
    fun `a failed add keeps the panel, and can be tried again`() = test {
        val viewModel = opened()
        viewModel.addSet("bench")
        past.failing = true

        viewModel.save()

        assertTrue(viewModel.panel.failed)
        assertFalse(viewModel.panel.saving)
        assertEquals(3, viewModel.panel.setNumber)

        past.failing = false
        viewModel.save()

        assertEquals(listOf("add w bench 3 63503 6"), past.changes)
        assertNull(viewModel.state.panel)
    }

    @Test
    fun `a question open over a running save can't be answered`() = test {
        val viewModel = opened()
        viewModel.openSet("b2")
        viewModel.askRemove()
        past.gate = CompletableDeferred()
        viewModel.save()

        viewModel.remove()
        past.gate!!.complete(Unit)

        past.gate = CompletableDeferred()
        viewModel.openSet("b1")
        viewModel.closeQuestion()
        viewModel.askDelete()
        viewModel.save()
        viewModel.delete()
        past.gate!!.complete(Unit)

        assertEquals(listOf("correct b2 63503 6", "correct b1 62500 8"), past.changes)
    }

    @Test
    fun `there is nothing to delete while loading`() = test {
        val viewModel = watched()

        viewModel.askDelete()
        viewModel.delete()

        assertNull(viewModel.state.question)
        assertEquals(emptyList<String>(), past.changes)
    }

    @Test
    fun `there is nothing to delete after a failed read`() = test {
        past.readFailing = true
        val viewModel = opened()

        viewModel.askDelete()
        viewModel.delete()

        assertNull(viewModel.state.question)
        assertEquals(emptyList<String>(), past.changes)
    }

    /** The bench press with its first set corrected to 9 reps. */
    private val corrected =
        workout(exercise("bench", set("b1", 1, 62_500, 9), set("b2", 2, 63_503, 6)))

    private fun PastWorkoutViewModel.correctFirstSet() {
        openSet("b1")
        adjust(MoreReps)
        save()
    }

    @Test
    fun `nothing is taken until the saved workout has been read back`() = test {
        val viewModel = opened()
        val read = CompletableDeferred<PastWorkout>()
        past.laterReads = flow { emit(read.await()) }

        viewModel.correctFirstSet()

        assertTrue(viewModel.panel.saving)
        viewModel.closePanel()
        viewModel.openSet("b1")
        viewModel.addSet("bench")
        viewModel.askDelete()
        assertNull(viewModel.state.panel)
        assertNull(viewModel.state.question)

        read.complete(corrected)
        viewModel.openSet("b1")

        assertEquals(9, viewModel.panel.reps)
    }

    @Test
    fun `a set reopened at once has its new numbers`() = test {
        val viewModel = opened()
        // The page's own read still has the old ones.
        past.laterReads = flowOf(corrected)

        viewModel.correctFirstSet()
        viewModel.openSet("b1")

        assertEquals(9, viewModel.panel.reps)
    }

    @Test
    fun `a save that changed nothing doesn't hold up the next`() = test {
        val viewModel = opened()

        viewModel.openSet("b1")
        viewModel.save()
        viewModel.openSet("b2")

        assertEquals("b2", viewModel.panel.setId)
    }

    @Test
    fun `a failed read back says so, and takes actions again once read`() = test {
        val viewModel = opened()
        past.readFailing = true

        viewModel.correctFirstSet()

        assertTrue(viewModel.state.failed)
        assertNull(viewModel.state.panel)
        viewModel.openSet("b1")
        assertNull(viewModel.state.panel)

        past.readFailing = false
        viewModel.retry()
        viewModel.openSet("b1")

        assertEquals("b1", viewModel.panel.setId)
    }

    @Test
    fun `a workout gone by the read back closes the page`() = test {
        val viewModel = opened()
        past.gate = CompletableDeferred()
        viewModel.correctFirstSet()

        past.past.emit(null)
        past.gate!!.complete(Unit)

        assertTrue(viewModel.state.goBack)
        past.past.emit(workout)
        viewModel.openSet("b2")
        assertEquals("b2", viewModel.panel.setId)
    }

    @Test
    fun `the panel can't save while its set is being removed`() = test {
        val viewModel = opened()
        viewModel.openSet("b2")
        viewModel.askRemove()
        past.gate = CompletableDeferred()

        viewModel.remove()

        assertTrue(viewModel.panel.saving)
        assertFalse(viewModel.panel.canSave)
        past.accepted = false
        past.gate!!.complete(Unit)
        assertFalse(viewModel.panel.saving)
    }

    @Test
    fun `the panel can't save while its workout is being deleted`() = test {
        val viewModel = opened(workout(squat, pullUp))
        viewModel.openSet("s1")
        viewModel.askRemove()
        past.gate = CompletableDeferred()

        viewModel.delete()

        assertFalse(viewModel.panel.canSave)
        past.gate!!.complete(Unit)
        assertNull(viewModel.state.panel)
    }

    @Test
    fun `removing a set asks first`() = test {
        val viewModel = opened()
        viewModel.openSet("b2")

        viewModel.askRemove()
        assertEquals(PastQuestion.RemoveSet("b2", 2), viewModel.state.question)
        assertEquals(emptyList<String>(), past.changes)

        viewModel.remove()

        assertEquals(listOf("remove b2"), past.changes)
        assertNull(viewModel.state.question)
        assertNull(viewModel.state.panel)
    }

    @Test
    fun `cancelling a removal keeps the panel`() = test {
        val viewModel = opened()
        viewModel.openSet("b2")
        viewModel.askRemove()

        viewModel.closeQuestion()
        viewModel.remove()

        assertNull(viewModel.state.question)
        assertEquals("b2", viewModel.panel.setId)
        assertEquals(emptyList<String>(), past.changes)
    }

    @Test
    fun `a set not saved yet can't be removed`() = test {
        val viewModel = opened()
        viewModel.addSet("bench")

        viewModel.askRemove()

        assertNull(viewModel.state.question)
    }

    @Test
    fun `removing the only set asks about the workout`() = test {
        val viewModel = opened(workout(squat, pullUp))
        viewModel.openSet("s1")

        viewModel.askRemove()
        assertEquals(PastQuestion.OnlySet(), viewModel.state.question)

        viewModel.delete()

        assertEquals(listOf("delete w"), past.changes)
        assertNull(viewModel.state.panel)
    }

    @Test
    fun `a refused removal asks about the workout`() = test {
        val viewModel = opened()
        viewModel.openSet("b2")
        viewModel.askRemove()
        past.accepted = false

        viewModel.remove()

        assertEquals(PastQuestion.OnlySet(), viewModel.state.question)
        assertFalse(viewModel.state.saveFailed)
    }

    @Test
    fun `deleting asks with the number of sets, then closes the page`() = test {
        val viewModel = opened()

        viewModel.askDelete()
        assertEquals(PastQuestion.DeleteWorkout(3), viewModel.state.question)
        assertEquals(emptyList<String>(), past.changes)

        viewModel.delete()
        past.past.emit(null)

        assertEquals(listOf("delete w"), past.changes)
        assertNull(viewModel.state.question)
        assertTrue(viewModel.state.goBack)
        viewModel.wentBack()
        assertFalse(viewModel.state.goBack)
    }

    @Test
    fun `nothing is deleted without the question`() = test {
        val viewModel = opened()

        viewModel.delete()
        viewModel.askDelete()
        viewModel.closeQuestion()
        viewModel.delete()

        assertEquals(emptyList<String>(), past.changes)
    }

    @Test
    fun `a failed removal is shown in the panel, and can be tried again`() = test {
        val viewModel = opened()
        past.failing = true
        viewModel.openSet("b2")
        viewModel.askRemove()

        viewModel.remove()

        assertTrue(viewModel.panel.failed)
        assertFalse(viewModel.panel.saving)
        assertFalse(viewModel.state.saveFailed)
        assertNull(viewModel.state.question)

        past.failing = false
        viewModel.askRemove()
        viewModel.remove()

        assertEquals(listOf("remove b2"), past.changes)
        assertNull(viewModel.state.panel)
    }

    @Test
    fun `a failed removal then a failed re-read keeps the panel for after`() = test {
        val viewModel = opened()
        viewModel.openSet("b2")
        viewModel.askRemove()
        past.failing = true
        past.readFailing = true

        viewModel.remove()

        assertTrue(viewModel.state.failed)
        assertFalse(viewModel.state.saveFailed)

        past.readFailing = false
        viewModel.retry()

        assertFalse(viewModel.state.failed)
        assertEquals("b2", viewModel.panel.setId)
        assertTrue(viewModel.panel.failed)
        assertFalse(viewModel.panel.saving)
        assertEquals(emptyList<String>(), past.changes)
    }

    @Test
    fun `deleting from the panel clears its old failure`() = test {
        val viewModel = opened(workout(squat, pullUp))
        viewModel.openSet("s1")
        past.failing = true
        viewModel.save()
        assertTrue(viewModel.panel.failed)

        past.failing = false
        past.gate = CompletableDeferred()
        viewModel.askRemove()
        viewModel.delete()

        assertFalse(viewModel.panel.failed)
        past.gate!!.complete(Unit)
    }

    @Test
    fun `a removal that fails after the panel closed is shown on the page`() = test {
        val viewModel = opened()
        viewModel.openSet("b2")
        viewModel.askRemove()
        past.gate = CompletableDeferred()
        past.failing = true

        viewModel.remove()
        viewModel.closePanel()
        past.gate!!.complete(Unit)

        assertTrue(viewModel.state.saveFailed)
        assertNull(viewModel.state.panel)
    }

    @Test
    fun `a failed delete is shown on the page, and can be tried again`() = test {
        val viewModel = opened()
        past.failing = true

        viewModel.askDelete()
        assertFalse(viewModel.state.saveFailed)
        viewModel.delete()
        assertTrue(viewModel.state.saveFailed)
        assertFalse(viewModel.state.goBack)

        past.failing = false
        viewModel.askDelete()
        viewModel.delete()
        assertEquals(listOf("delete w"), past.changes)
        assertFalse(viewModel.state.saveFailed)
    }

    private val warm = set("w1", 1, 20_000, 10).copy(isWarmUp = true)

    /** A bench press with a warm-up and two sets, or one working set with [single]. */
    private fun warmedUp(single: Boolean = false) =
        workout(bench.copy(sets = bench.sets.take(if (single) 1 else 2), warmUps = listOf(warm)))

    @Test
    fun `a set is marked as a warm-up, keeping its title until saved`() = test {
        val viewModel = opened(warmedUp())
        viewModel.openSet("b1")
        assertFalse(viewModel.panel.warmUp)

        viewModel.setWarmUp(true)

        assertTrue(viewModel.panel.warmUp)
        assertFalse(viewModel.panel.savedAsWarmUp)
        viewModel.save()
        assertEquals(listOf("correct b1 62500 8 warm-up"), past.changes)
        assertNull(viewModel.state.panel)
    }

    @Test
    fun `a warm-up opens as one and can be unmarked`() = test {
        val viewModel = opened(warmedUp())

        viewModel.openSet("w1")

        assertTrue(viewModel.panel.warmUp)
        assertTrue(viewModel.panel.savedAsWarmUp)
        viewModel.setWarmUp(false)
        viewModel.save()
        assertEquals(listOf("correct w1 20000 10"), past.changes)
    }

    @Test
    fun `a set is marked and given new numbers at once`() = test {
        val viewModel = opened(warmedUp())
        viewModel.openSet("b2")

        viewModel.adjust(TypedWeight("30", KG.mainBox))
        viewModel.setWarmUp(true)
        viewModel.save()

        assertEquals(listOf("correct b2 30000 6 warm-up"), past.changes)
    }

    @Test
    fun `saving a set unchanged asks for it as it is`() = test {
        val viewModel = opened(warmedUp())
        viewModel.openSet("w1")

        viewModel.save()

        assertEquals(listOf("correct w1 20000 10 warm-up"), past.changes)
    }

    @Test
    fun `the only working set can't be marked, and a warm-up beside it can change`() = test {
        val viewModel = opened(warmedUp(single = true))
        viewModel.openSet("b1")
        assertTrue(viewModel.state.onlyWorkingSet)

        viewModel.openSet("w1")

        assertFalse(viewModel.state.onlyWorkingSet)
    }

    @Test
    fun `a set that became the only one meanwhile is refused and keeps its number`() = test {
        val viewModel = opened(warmedUp())
        viewModel.openSet("b2")
        viewModel.setWarmUp(true)
        past.accepted = false

        viewModel.save()

        assertTrue(viewModel.panel.failed)
        assertTrue(viewModel.panel.warmUp)
        assertEquals(2, viewModel.panel.setNumber)
    }

    @Test
    fun `a failed save keeps the switch as set`() = test {
        val viewModel = opened(warmedUp())
        viewModel.openSet("b1")
        viewModel.setWarmUp(true)
        past.failing = true

        viewModel.save()

        assertTrue(viewModel.panel.failed)
        assertTrue(viewModel.panel.warmUp)
    }

    @Test
    fun `a double save writes once, and the switch waits for it`() = test {
        val viewModel = opened(warmedUp())
        viewModel.openSet("b1")
        viewModel.setWarmUp(true)
        past.gate = CompletableDeferred()

        viewModel.save()
        viewModel.save()
        viewModel.setWarmUp(false)
        assertTrue(viewModel.panel.warmUp)
        past.gate?.complete(Unit)

        assertEquals(listOf("correct b1 62500 8 warm-up"), past.changes)
    }

    @Test
    fun `removing a warm-up asks about that warm-up`() = test {
        val viewModel = opened(warmedUp(single = true))
        viewModel.openSet("w1")

        viewModel.askRemove()

        assertEquals(
            PastQuestion.RemoveSet("w1", 1, warmUp = true),
            viewModel.state.question
        )
        viewModel.remove()
        assertEquals(listOf("remove w1"), past.changes)
    }

    @Test
    fun `removing the only working set asks about the workout and its warm-ups`() = test {
        val viewModel = opened(warmedUp(single = true))
        viewModel.openSet("b1")

        viewModel.askRemove()

        assertEquals(PastQuestion.OnlySet(warmUpsLeft = true), viewModel.state.question)
        assertTrue(past.changes.isEmpty())
    }

    @Test
    fun `deleting counts the warm-ups too`() = test {
        val viewModel = opened(warmedUp())

        viewModel.askDelete()

        assertEquals(PastQuestion.DeleteWorkout(3), viewModel.state.question)
    }

    @Test
    fun `an added set is never a warm-up`() = test {
        val viewModel = opened(workout(bench.copy(sets = emptyList(), warmUps = listOf(warm))))

        viewModel.addSet("bench")
        viewModel.setWarmUp(true)

        assertFalse(viewModel.panel.warmUp)
        assertEquals(1, viewModel.panel.setNumber)
        viewModel.adjust(TypedWeight("40", KG.mainBox))
        viewModel.adjust(TypedReps("5"))
        viewModel.save()
        assertEquals(listOf("add w bench 1 40000 5"), past.changes)
    }

    @Test
    fun `no note is offered until the workout is read`() = test {
        val viewModel = watched()

        viewModel.editNote()

        assertNull(viewModel.state.note)
    }

    @Test
    fun `the dialog starts with the saved note and the save goes to this workout`() = test {
        val viewModel = opened(workout.copy(note = "Slept badly"))

        viewModel.editNote()
        assertEquals("Slept badly", viewModel.state.note?.text)
        assertEquals(WORKOUT_NOTE_LENGTH, viewModel.state.note?.limit)
        assertNull(viewModel.state.note?.name)
        viewModel.notes.typed("Slept well")
        viewModel.notes.save()

        assertEquals(listOf("note w Slept well"), past.changes)
        assertNull(viewModel.state.note)
    }

    @Test
    fun `a set saved while the note is open leaves the typed text`() = test {
        val viewModel = opened()
        viewModel.editNote()
        viewModel.notes.typed("Slept badly")

        viewModel.openSet("b1")
        viewModel.adjust(MoreReps)
        viewModel.save()
        assertEquals("Slept badly", viewModel.state.note?.text)
        viewModel.notes.save()

        assertEquals(listOf("correct b1 62500 9", "note w Slept badly"), past.changes)
    }

    @Test
    fun `a deleted workout closes the note dialog`() = test {
        val viewModel = opened()
        viewModel.editNote()

        past.past.emit(null)

        assertNull(viewModel.state.note)
        assertTrue(viewModel.state.goBack)
    }

    private val dip = exercise("dip", set("d1", 1, 0, 8), share = 100, basis = null)

    @Test
    fun `the panel names its exercise, adding or correcting`() = test {
        val viewModel = opened()

        viewModel.addSet("squat")
        assertEquals("squat", viewModel.state.panelExercise)

        viewModel.closePanel()
        viewModel.openSet("b1")
        assertEquals("bench", viewModel.state.panelExercise)

        viewModel.closePanel()
        assertNull(viewModel.state.panelExercise)
    }

    @Test
    fun `a set that needs a body weight says so once asked for, and can be closed`() = test {
        val viewModel = opened(workout(bench, dip))
        assertNull(viewModel.state.needsBodyWeight)

        viewModel.addSet("dip")

        assertNull(viewModel.state.panel)
        assertEquals(MissedSet("dip", 2), viewModel.state.needsBodyWeight)

        viewModel.closePanel()
        assertNull(viewModel.state.needsBodyWeight)
    }

    @Test
    fun `an exercise with an unknown share asks for nothing`() = test {
        val viewModel = opened()

        viewModel.addSet("row")

        assertNull(viewModel.state.panel)
        assertNull(viewModel.state.needsBodyWeight)
    }

    @Test
    fun `a missed set takes no weight from one that used body weight otherwise`() = test {
        // The last one logged, a warm-up, counted body weight; the working set didn't.
        val dip = exercise("dip", set("d1", 1, 40_000, 8), basis = SetBasis(70_000, 100))
        val viewModel = opened(workout(dip))

        viewModel.addSet("dip")

        assertNull(viewModel.panel.weight?.grams)
        assertEquals(8, viewModel.panel.reps)
    }

    @Test
    fun `a missed set is saved with the share its panel showed`() = test {
        val viewModel = opened(workout(exercise("fly", plan = Plan(3, 12, 20_000))))
        viewModel.addSet("fly")
        past.past.emit(workout(exercise("fly", share = 50, plan = Plan(3, 12, 20_000))))

        viewModel.save()

        assertEquals(listOf(0), past.addShares)
    }

    @Test
    fun `a missed set takes no weight from body weight to none, and carries between shares`() =
        test {
            fun counted(share: Int) =
                WorkoutSet("d$share", 1, Weight(10_000), 8, 70_000, share, 0, 1)

            val off = exercise("dip", counted(100), share = 0, basis = SetBasis(70_000, 0))
            val viewModel = opened(workout(off))
            viewModel.addSet("dip")
            assertNull(viewModel.panel.weight?.grams)

            viewModel.closePanel()
            past.past.emit(
                workout(exercise("dip", counted(65), share = 100, basis = SetBasis(70_000, 100)))
            )
            viewModel.addSet("dip")

            assertEquals(10_000L, viewModel.panel.weight?.grams)
        }

    private fun mixedBench(share: Int = 0) = exercise(
        "bench",
        WorkoutSet("m1", 1, both, 8, 70_000, share, 0, 1),
        share = share
    )

    @Test
    fun `a past set starts with both parts and saves both, its warm-up switch too`() = test {
        val viewModel = opened(workout(mixedBench(), squat))
        viewModel.openSet("m1")
        assertEquals(both, viewModel.panel.weight)

        viewModel.setWarmUp(true)
        viewModel.save()

        assertEquals(listOf("correct m1 40412 lb 20412 8 warm-up"), past.changes)
    }

    @Test
    fun `a missed set starts with both parts of the previous one`() = test {
        val viewModel = opened(workout(mixedBench()))

        viewModel.addSet("bench")
        assertEquals(both, viewModel.panel.weight)
        viewModel.save()

        assertEquals(listOf("add w bench 2 40412 lb 20412 8"), past.changes)
    }

    @Test
    fun `a missed set takes neither part across kinds of body weight use`() = test {
        listOf(0 to 100, 100 to 0).forEach { (logged, now) ->
            val previous = WorkoutSet("m1", 1, both, 8, 70_000, logged, 0, 1)
            val viewModel =
                opened(
                    workout(
                        exercise(
                            "bench",
                            previous,
                            share = now,
                            basis = SetBasis(70_000, now)
                        )
                    )
                )

            viewModel.addSet("bench")

            assertNull(viewModel.panel.weight)
        }
    }

    @Test
    fun `an exercise's own unit goes to the panel of a set and of a missed one`() = test {
        val viewModel = opened(workout(bench.copy(unit = WeightUnit.LBS)))

        viewModel.openSet("b1")
        assertEquals(WeightUnit.LBS, viewModel.uiState.value.panel!!.unit)
        viewModel.closePanel()
        viewModel.addSet("bench")
        assertEquals(WeightUnit.LBS, viewModel.uiState.value.panel!!.unit)
    }

    @Test
    fun `both parts are typed, stepped and saved in a past set`() = test {
        val viewModel = opened()
        viewModel.openSet("b1")

        bothParts.forEach(viewModel::adjust)
        viewModel.save()

        assertEquals(listOf("correct b1 45180 lb 22680 8"), past.changes)
    }

    @Test
    fun `both parts are typed, stepped and saved in a missed set`() = test {
        val viewModel = opened()
        viewModel.addSet("bench")

        bothParts.forEach(viewModel::adjust)
        viewModel.save()

        assertEquals(listOf("add w bench 3 45180 lb 22680 6"), past.changes)
    }
}
