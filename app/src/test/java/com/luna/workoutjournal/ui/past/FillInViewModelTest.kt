package com.luna.workoutjournal.ui.past

import androidx.lifecycle.SavedStateHandle
import com.luna.workoutjournal.data.FakePastWorkoutRepository
import com.luna.workoutjournal.data.FakeResultRepository
import com.luna.workoutjournal.domain.DayWorkout
import com.luna.workoutjournal.domain.DraftExercise
import com.luna.workoutjournal.domain.DraftSet
import com.luna.workoutjournal.domain.FillIn
import com.luna.workoutjournal.domain.HeatLevel
import com.luna.workoutjournal.domain.Loading
import com.luna.workoutjournal.domain.MissedExercise
import com.luna.workoutjournal.domain.MissedSet
import com.luna.workoutjournal.domain.PastWorkout
import com.luna.workoutjournal.domain.Plan
import com.luna.workoutjournal.domain.SaveState
import com.luna.workoutjournal.domain.Today
import com.luna.workoutjournal.domain.Weight
import com.luna.workoutjournal.domain.WeightBox
import com.luna.workoutjournal.domain.WeightUnit
import com.luna.workoutjournal.domain.WeightUnit.KG
import com.luna.workoutjournal.domain.WeightUnit.LBS
import com.luna.workoutjournal.domain.both
import com.luna.workoutjournal.ui.navigation.FillInKey
import com.luna.workoutjournal.ui.workout.SetChange
import com.luna.workoutjournal.ui.workout.SetChange.Heavier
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
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private val DAY = LocalDate.parse("2026-12-20")

private fun exercise(id: String, share: Int?, vararg sets: DraftSet) =
    DraftExercise(id, id, share, Plan(3, 8), sets.toList())

@OptIn(ExperimentalCoroutinesApi::class)
class FillInViewModelTest {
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
    private val results = FakeResultRepository()
    private val past = FakePastWorkoutRepository()
    private val queue = WorkoutQueue(CoroutineScope(dispatcher))
    private val picked = PickedExercises()
    private val saved = SavedStateHandle()
    private val key = FillInKey("pull", DAY.toEpochDay(), "added")

    // Two weights that neither unit shows exactly: 62.5 kg is 137.8 lb, and
    // 63,503 g is 140 lb and 63.5 kg.
    private val bench =
        exercise("bench", 0, DraftSet(Weight(62_500), 8), DraftSet(Weight(63_503), 6))
    private val pullUp = exercise("pullup", 100, DraftSet(Weight(0), 10))

    private fun filled(
        vararg exercises: DraftExercise = arrayOf(bench, pullUp),
        bodyWeightGrams: Long? = 70_000
    ) = FillIn("Pull day", DAY.minusDays(3), bodyWeightGrams, emptyList(), exercises.toList())

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        results.filledIn = filled()
        past.past.tryEmit(null)
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun test(body: suspend TestScope.() -> Unit) = runTest(dispatcher) { body() }

    private fun TestScope.opened(
        state: SavedStateHandle = saved,
        picks: PickedExercises = picked
    ): FillInViewModel {
        val today = Today { LocalDate.parse("2026-12-28") }
        val viewModel = FillInViewModel(key, results, past, queue, today, picks, state)
        backgroundScope.launch(dispatcher) { viewModel.uiState.collect {} }
        return viewModel
    }

    private val FillInViewModel.state get() = uiState.value

    private val FillInViewModel.draft get() = state.page!!.draft

    private fun FillInViewModel.exercise(id: String) = draft.exercises.first { it.exerciseId == id }

    private fun FillInViewModel.tickAll() = draft.exercises.forEach { tick(it.exerciseId) }

    private fun FillInViewModel.doneUnchanged(id: String, index: Int) {
        openSet(id, index)
        done()
    }

    @Test
    fun `it is filled in from what the day's read gives`() = test {
        val page = opened().state.page!!

        assertEquals("Pull day", page.playlistName)
        assertEquals(DAY, page.date)
        assertEquals(DAY.minusDays(3), page.lastDate)
        assertEquals(listOf(bench, pullUp), page.draft.exercises)
        assertEquals(70_000L, page.draft.bodyWeightGrams)
        assertEquals(HeatLevel.THREE, page.level)
        assertEquals(listOf(DAY), results.datesAsked)
    }

    @Test
    fun `a draft's tiles and added sets start as it was filled in`() = test {
        val loaded = Loading(perSide = true, isBarbell = true)
        results.filledIn = filled(
            exercise("heavy", 0, DraftSet(Weight(100_000), 8)).copy(loading = loaded),
            exercise("light", 0, DraftSet(Weight(15_000), 8)).copy(loading = loaded),
            exercise("blank", 0, DraftSet(null, 8)).copy(loading = loaded)
        )
        val viewModel = opened()
        fun bar() = viewModel.state.panel!!.correction.barFor(WeightUnit.KG)

        listOf("heavy" to 20_000L, "light" to null, "blank" to 20_000L).forEach {
            viewModel.openSet(it.first, 0)
            assertEquals(it.first, it.second, bar())
            viewModel.done()
            viewModel.addSet(it.first)
            assertEquals(it.first, it.second, bar())
            viewModel.closePanel()
        }
        assertEquals(
            listOf(100_000L, 15_000L, null),
            viewModel.draft.exercises.map { it.sets.first().weight?.grams }
        )
    }

    @Test
    fun `a total of 0 has no level`() = test {
        results.filledIn = filled(exercise("row", 0, DraftSet(null, 8)))

        assertNull(opened().state.page!!.level)
    }

    // R9

    @Test
    fun `weights seen and left alone are saved to the gram`() = test {
        val viewModel = opened()

        viewModel.openSet("bench", 0)
        // What the box shows in pounds, and typed again as it is.
        viewModel.adjust(TypedWeight("137.8", LBS.mainBox))
        viewModel.done()
        viewModel.openSet("bench", 1)
        viewModel.adjust(TypedWeight("63.5", KG.mainBox))
        viewModel.done()
        viewModel.doneUnchanged("bench", 0)
        viewModel.tickAll()
        viewModel.save()

        assertEquals(
            listOf(MissedSet(Weight(62_500), 8), MissedSet(Weight(63_503), 6)),
            past.added.single().exercises.first().sets
        )
    }

    @Test
    fun `what is saved is what the page holds`() = test {
        results.filledIn =
            filled(
                exercise("bench", 0, DraftSet(Weight(40_000), 8)),
                exercise("row", null, DraftSet(Weight(0), 5))
            )
        val viewModel = opened()
        viewModel.tick("row")
        assertEquals("row", viewModel.state.askingShareFor)
        viewModel.answerShare(60)
        viewModel.tickAll()

        viewModel.save()

        val workout = past.added.single()
        assertEquals("added", workout.id)
        assertEquals("pull", workout.playlistId)
        assertEquals(DAY, workout.date)
        assertEquals(70_000L, workout.bodyWeightGrams)
        assertEquals(mapOf("row" to 60), workout.shares)
        assertEquals(
            MissedExercise("bench", Plan(3, 8), listOf(MissedSet(Weight(40_000), 8)), 0),
            workout.exercises.first()
        )
        assertTrue(viewModel.state.goHome)
        viewModel.wentHome()
        assertFalse(viewModel.state.goHome)
    }

    // R11

    @Test
    fun `save does nothing until the bar says Save`() = test {
        results.filledIn =
            filled(exercise("row", 0, DraftSet(null, 8)), pullUp, bodyWeightGrams = null)
        val viewModel = opened()
        fun assertNotSaved(left: SaveState) {
            assertEquals(left, viewModel.draft.left)
            viewModel.save()
            assertTrue(past.added.isEmpty())
            assertFalse(viewModel.state.saving)
        }

        assertNotSaved(SaveState.BlankWeights(1))
        viewModel.openSet("row", 0)
        viewModel.adjust(TypedWeight("20", KG.mainBox))
        viewModel.done()
        assertNotSaved(SaveState.BodyWeightNeeded)
        viewModel.openBodyWeight()
        viewModel.heavierBodyWeight(KG)
        viewModel.doneBodyWeight()
        assertNotSaved(SaveState.TickAll(2))
        viewModel.tick("row")
        assertNotSaved(SaveState.TickMore(1))
        viewModel.removeExercise("row")
        viewModel.removeExercise("pullup")
        assertNotSaved(SaveState.NoExercises)
    }

    // R2

    @Test
    fun `a double tap on Save writes once`() = test {
        val viewModel = opened()
        viewModel.tickAll()
        past.gate = CompletableDeferred()

        viewModel.save()
        viewModel.save()
        past.gate?.complete(Unit)
        viewModel.save()

        assertEquals(1, past.added.size)
    }

    @Test
    fun `opened again after it was saved, it leaves`() = test {
        past.past.tryEmit(
            PastWorkout(DayWorkout("added", DAY, "Pull day", 1, HeatLevel.THREE), emptyList())
        )

        val viewModel = opened()

        assertTrue(viewModel.state.goHome)
        assertNull(viewModel.state.page)
        assertTrue(past.added.isEmpty())
    }

    @Test
    fun `while it saves, nothing changes and back does nothing`() = test {
        val viewModel = opened()
        viewModel.tickAll()
        past.gate = CompletableDeferred()
        viewModel.save()
        val draft = viewModel.draft

        viewModel.tick("bench")
        viewModel.removeExercise("bench")
        viewModel.openSet("bench", 0)
        viewModel.openBodyWeight()
        assertTrue("back is taken and does nothing", viewModel.back())
        viewModel.leave()

        assertTrue(viewModel.state.saving)
        assertEquals(draft, viewModel.draft)
        assertNull(viewModel.state.panel)
        assertNull(viewModel.state.bodyWeightPanel)
        assertFalse(viewModel.state.askingLeave)
        assertFalse(viewModel.state.goHome)
    }

    @Test
    fun `a failed save keeps everything and works again`() = test {
        val viewModel = opened()
        viewModel.tickAll()
        val draft = viewModel.draft
        past.failing = true

        viewModel.save()

        assertTrue(viewModel.state.saveFailed)
        assertFalse(viewModel.state.saving)
        assertFalse(viewModel.state.goHome)
        assertEquals(draft, viewModel.draft)

        past.failing = false
        viewModel.save()

        assertFalse(viewModel.state.saveFailed)
        assertTrue(viewModel.state.goHome)
    }

    @Test
    fun `a failed load says so and can be tried again`() = test {
        results.failing = true
        val viewModel = opened()

        assertTrue(viewModel.state.failed)
        assertNull(viewModel.state.page)

        results.failing = false
        viewModel.retry()

        assertFalse(viewModel.state.failed)
        assertEquals("Pull day", viewModel.state.page?.playlistName)
    }

    @Test
    fun `the message of a failed save goes with the next change`() = test {
        val viewModel = opened()
        viewModel.tickAll()
        past.failing = true
        viewModel.save()

        viewModel.doneUnchanged("bench", 0)
        assertTrue("nothing changed", viewModel.state.saveFailed)
        viewModel.tick("bench")

        assertFalse(viewModel.state.saveFailed)
    }

    @Test
    fun `a failed check for a saved workout says so and can be tried again`() = test {
        past.readFailing = true
        val viewModel = opened()

        assertTrue(viewModel.state.failed)
        assertNull(viewModel.state.page)
        assertFalse(viewModel.state.goHome)

        past.readFailing = false
        viewModel.retry()

        assertFalse(viewModel.state.failed)
        assertEquals("Pull day", viewModel.state.page?.playlistName)
    }

    @Test
    fun `entries outlast a failed load and come back on the next try`() = test {
        val first = opened()
        first.tick("bench")
        results.failing = true
        val again = opened(saved.restored())
        assertTrue(again.state.failed)

        results.failing = false
        again.retry()

        assertEquals(first.draft, again.draft)
    }

    @Test
    fun `back asks only once the page was changed`() = test {
        val viewModel = opened()
        viewModel.doneUnchanged("bench", 0)

        assertFalse("the page can go", viewModel.back())
        assertFalse(viewModel.state.askingLeave)

        viewModel.tick("bench")

        assertTrue(viewModel.back())
        assertTrue(viewModel.state.askingLeave)
        viewModel.keepEditing()
        assertFalse(viewModel.state.askingLeave)
        assertFalse(viewModel.state.goHome)

        viewModel.back()
        viewModel.leave()

        assertTrue(viewModel.state.goHome)
        assertTrue(past.changes.isEmpty())
    }

    @Test
    fun `back asks about entries the page hasn't shown again yet`() = test {
        opened().tick("bench")

        // Still reading, after Android closed the app.
        past.laterReads = flow { awaitCancellation() }
        val loading = opened(saved.restored())
        assertNull(loading.state.page)
        assertTrue(loading.back())
        assertTrue(loading.state.askingLeave)

        past.laterReads = null
        results.failing = true
        val failed = opened(saved.restored())
        assertTrue(failed.state.failed)
        assertTrue(failed.back())
        assertTrue(failed.state.askingLeave)
        failed.leave()

        assertTrue(failed.state.goHome)
    }

    @Test
    fun `the question goes when the workout turns out to be saved`() = test {
        opened().tick("bench")
        val read = MutableSharedFlow<PastWorkout?>(replay = 1)
        past.laterReads = read
        val viewModel = opened(saved.restored())
        viewModel.back()

        read.tryEmit(
            PastWorkout(DayWorkout("added", DAY, "Pull day", 1, HeatLevel.THREE), emptyList())
        )

        assertTrue(viewModel.state.goHome)
        assertFalse(viewModel.state.askingLeave)
    }

    @Test
    fun `once it is leaving, the page takes nothing more`() = test {
        val viewModel = opened()
        viewModel.tick("bench")
        viewModel.back()
        viewModel.leave()
        viewModel.wentHome()
        val draft = viewModel.draft

        viewModel.tick("bench")
        viewModel.removeExercise("bench")
        viewModel.openSet("bench", 0)
        viewModel.openBodyWeight()

        assertTrue("back does nothing", viewModel.back())
        assertFalse(viewModel.state.askingLeave)
        assertTrue(viewModel.state.saving)
        assertEquals(draft, viewModel.draft)
        assertNull(viewModel.state.panel)
        assertNull(viewModel.state.bodyWeightPanel)
    }

    @Test
    fun `a page that couldn't load lets back through`() = test {
        results.failing = true

        assertFalse(opened().back())
    }

    @Test
    fun `each edit reaches the state`() = test {
        val viewModel = opened()

        viewModel.tick("bench")
        assertTrue(viewModel.exercise("bench").ticked)
        viewModel.openSet("bench", 0)
        viewModel.adjust(MoreReps)
        assertEquals("the panel is a copy", 8, viewModel.exercise("bench").sets[0].reps)
        viewModel.done()
        assertEquals(9, viewModel.exercise("bench").sets[0].reps)
        assertFalse(viewModel.exercise("bench").ticked)
        assertNull(viewModel.state.panel)

        viewModel.addSet("bench")
        assertEquals(3, viewModel.state.panel?.correction?.setNumber)
        viewModel.adjust(TypedReps("4"))
        viewModel.done()
        assertEquals(DraftSet(Weight(63_503), 4), viewModel.exercise("bench").sets[2])

        viewModel.openSet("bench", 2)
        viewModel.removeSet()
        assertEquals(2, viewModel.exercise("bench").sets.size)
        assertNull(viewModel.state.panel)

        viewModel.openSet("bench", 0)
        viewModel.adjust(Heavier(KG.mainBox))
        viewModel.closePanel()
        assertEquals(62_500L, viewModel.exercise("bench").sets[0].weight?.grams)

        viewModel.openBodyWeight()
        viewModel.typedBodyWeight("70.5", KG)
        viewModel.doneBodyWeight()
        assertEquals(70_500L, viewModel.draft.bodyWeightGrams)
        assertNull(viewModel.state.bodyWeightPanel)

        viewModel.removeExercise("bench")
        assertEquals(listOf("pullup"), viewModel.draft.exercises.map { it.exerciseId })
    }

    @Test
    fun `tapping a tick opens what keeps it from being ticked`() = test {
        results.filledIn =
            filled(
                exercise("row", 0, DraftSet(Weight(20_000), 8), DraftSet(null, 8)),
                pullUp,
                exercise("new", null, DraftSet(null, 8)),
                bodyWeightGrams = null
            )
        val viewModel = opened()

        viewModel.tick("row")
        assertEquals(1, viewModel.state.panel?.index)
        viewModel.closePanel()
        viewModel.tick("pullup")
        assertNull(viewModel.state.bodyWeightPanel!!.grams)
        viewModel.closeBodyWeight()
        viewModel.tick("new")
        assertEquals("new", viewModel.state.askingShareFor)
        viewModel.cancelShare()

        assertNull(viewModel.state.askingShareFor)
        assertTrue(viewModel.draft.exercises.none { it.ticked })
    }

    @Test
    fun `Done is off once a weight that was there is cleared`() = test {
        results.filledIn =
            filled(exercise("row", 0, DraftSet(Weight(20_000), 8), DraftSet(null, 8)))
        val viewModel = opened()

        viewModel.openSet("row", 1)
        assertTrue(viewModel.state.panel!!.canDone)
        viewModel.closePanel()
        viewModel.openSet("row", 0)
        viewModel.adjust(TypedWeight("", KG.mainBox))

        assertFalse(viewModel.state.panel!!.canDone)
        viewModel.done()
        assertEquals(20_000L, viewModel.exercise("row").sets[0].weight?.grams)
    }

    @Test
    fun `Done is off while a weight box holds no number`() = test {
        results.filledIn = filled(exercise("row", 0, DraftSet(Weight(20_000), 8)))
        val viewModel = opened()
        viewModel.openSet("row", 0)

        viewModel.adjust(TypedWeight("2..5", KG.mainBox))
        assertFalse(viewModel.state.panel!!.canDone)
        viewModel.done()
        assertNotNull(viewModel.state.panel)

        viewModel.adjust(SetChange.LeftBox)
        assertTrue(viewModel.state.panel!!.canDone)
    }

    @Test
    fun `a body weight outside the limits can't be taken`() = test {
        val viewModel = opened()
        viewModel.openBodyWeight()

        viewModel.typedBodyWeight("7", KG)
        assertFalse(viewModel.state.bodyWeightPanel!!.canDone)
        viewModel.typedBodyWeight("", KG)
        assertFalse(viewModel.state.bodyWeightPanel!!.canDone)
        viewModel.doneBodyWeight()

        assertEquals(70_000L, viewModel.draft.bodyWeightGrams)
    }

    @Test
    fun `picked exercises join the page once, with their shares`() = test {
        val viewModel = opened()

        picked.put(
            "added",
            Picks(listOf(exercise("new", null, DraftSet(null, 10))), mapOf("new" to 40))
        )

        val new = viewModel.exercise("new")
        assertEquals(40, new.sharePercent)
        assertTrue(new.shareAnswered)
        assertEquals(listOf(DraftSet(Weight(0), 10)), new.sets)
        assertTrue(viewModel.draft.changed)
        assertTrue(picked.waiting.value.isEmpty())
    }

    // R12

    /** As after Android closed the app: the saved state is all that is left. */
    private fun SavedStateHandle.restored() =
        SavedStateHandle(keys().associateWith { get<Any>(it) })

    @Test
    fun `a page built again from saved state is the same, ticks included`() = test {
        val first = opened()
        first.tick("bench")
        first.openBodyWeight()
        first.heavierBodyWeight(KG)
        first.doneBodyWeight()
        first.tick("pullup")
        first.openSet("bench", 0)
        first.adjust(MoreReps)
        first.done()
        first.tick("bench")
        // What is read now differs, and the entries win.
        results.filledIn = filled(bench, bodyWeightGrams = 90_000)

        val again = opened(saved.restored())

        assertEquals(first.draft, again.draft)
        assertTrue(again.exercise("bench").ticked)
        assertTrue(again.draft.changed)
        assertTrue(past.changes.isEmpty())
    }

    @Test
    fun `a saved draft that can't be read is filled in afresh`() = test {
        val viewModel = opened(SavedStateHandle(mapOf("draft" to "{")))

        assertFalse(viewModel.state.failed)
        assertEquals(listOf(bench, pullUp), viewModel.draft.exercises)
        assertFalse(viewModel.draft.changed)
    }

    @Test
    fun `exercises picked before the page was built again join what was typed`() = test {
        // What an earlier page had saved, with the ticks.
        val before = SavedStateHandle()
        val first = opened(before)
        first.tick("bench")
        val state = before.restored()
        first.leave()
        results.filledIn = filled(bench)
        val gone = PickedExercises()
        gone.put("added", Picks(listOf(exercise("row", 0, DraftSet(Weight(1), 1))), emptyMap()))

        val again = opened(state, gone)

        assertTrue(again.exercise("bench").ticked)
        assertEquals(
            listOf("bench", "pullup", "row"),
            again.draft.exercises.map { it.exerciseId }
        )
    }

    @Test
    fun `each exercise is saved with the share its page shows`() = test {
        results.filledIn = filled()
        val viewModel = opened()
        viewModel.tickAll()

        viewModel.save()

        assertEquals(listOf(0, 100), past.added.single().exercises.map { it.sharePercent })
    }

    @Test
    fun `a filled-in set is changed, added to and saved with both parts`() = test {
        results.filledIn = filled(exercise("row", 0, DraftSet(both, 8)))
        val viewModel = opened()
        viewModel.doneUnchanged("row", 0)
        assertFalse(viewModel.draft.changed)

        viewModel.addSet("row")
        assertEquals(both, viewModel.state.panel!!.correction.weight)
        viewModel.done()
        viewModel.openSet("row", 0)
        viewModel.adjust(TypedWeight("25", KG.mainBox))
        viewModel.done()
        viewModel.tickAll()
        viewModel.save()

        assertEquals(
            listOf(MissedSet(Weight(45_412, 20_412), 8), MissedSet(both, 8)),
            past.added.single().exercises.single().sets
        )
    }

    @Test
    fun `a page built again from saved state keeps both parts`() = test {
        results.filledIn = filled(exercise("row", 0, DraftSet(both, 8)))
        val first = opened()
        first.tick("row")

        val again = opened(saved.restored())

        assertEquals(listOf(DraftSet(both, 8)), again.exercise("row").sets)
    }

    @Test
    fun `an exercise's own unit goes to the panel of a tile`() = test {
        results.filledIn = filled(bench.copy(unit = WeightUnit.LBS))
        val viewModel = opened()

        viewModel.openSet("bench", 0)

        assertEquals(WeightUnit.LBS, viewModel.state.panel!!.correction.unit)
    }

    @Test
    fun `both parts are typed, stepped and put in a draft tile`() = test {
        val viewModel = opened()
        viewModel.openSet("bench", 0)

        bothParts.forEach(viewModel::adjust)
        viewModel.done()

        assertEquals(Weight(45_180, 22_680), viewModel.exercise("bench").sets[0].weight)
    }

    @Test
    fun `both parts are typed, stepped and added to a draft`() = test {
        val viewModel = opened()
        viewModel.addSet("bench")

        bothParts.forEach(viewModel::adjust)
        viewModel.done()

        assertEquals(Weight(45_180, 22_680), viewModel.exercise("bench").sets.last().weight)
        assertEquals(3, viewModel.exercise("bench").sets.size)
    }

    @Test
    fun `typing back what both boxes of a tile show changes nothing`() = test {
        results.filledIn = filled(exercise("bench", 0, DraftSet(both, 8)))
        val viewModel = opened()
        viewModel.openSet("bench", 0)

        viewModel.adjust(SetChange.TypedWeight("20", kgBox))
        viewModel.adjust(SetChange.TypedWeight("45", lbBox))
        viewModel.done()

        assertEquals(both, viewModel.exercise("bench").sets.single().weight)
        assertFalse(viewModel.draft.changed)
    }
}
