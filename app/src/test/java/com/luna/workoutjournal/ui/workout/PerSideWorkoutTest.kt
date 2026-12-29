package com.luna.workoutjournal.ui.workout

import com.luna.workoutjournal.data.FakeExerciseRepository
import com.luna.workoutjournal.data.FakeWorkoutRepository
import com.luna.workoutjournal.domain.Loading
import com.luna.workoutjournal.domain.Plan
import com.luna.workoutjournal.domain.SetValues
import com.luna.workoutjournal.domain.Weight
import com.luna.workoutjournal.domain.WeightBox
import com.luna.workoutjournal.domain.WeightUnit.KG
import com.luna.workoutjournal.domain.WeightUnit.LBS
import com.luna.workoutjournal.domain.WorkoutDetail
import com.luna.workoutjournal.domain.WorkoutExercise
import com.luna.workoutjournal.domain.WorkoutSet
import com.luna.workoutjournal.domain.inBox
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The workout's boxes typed per side, on a bar. */
class PerSideWorkoutTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val workouts = FakeWorkoutRepository()
    private val exercises = FakeExerciseRepository()
    private val queue = WorkoutQueue(CoroutineScope(dispatcher))
    private val rest = RestTimer(FakeRestAlarm(), FakeRestMemory(), { 0L }) {
        dispatcher.scheduler.currentTime
    }

    private val perSide = Loading(perSide = true, isBarbell = true)

    /** A barbell lift on a 20 kg bar, last done at [grams]. */
    private fun bench(
        grams: Long = 100_000,
        loading: Loading = perSide,
        share: Int = 0,
        lbPartGrams: Long? = null,
        sets: List<WorkoutSet> = emptyList()
    ) = WorkoutExercise(
        "bench",
        "Bench",
        share,
        Plan(sets = 3, reps = 10),
        90,
        sets,
        listOf(SetValues(1, Weight(grams, lbPartGrams), 10, share)),
        loading = loading
    )

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun test(body: suspend TestScope.() -> Unit) = runTest(dispatcher) { body() }

    private suspend fun show(exercise: WorkoutExercise) = workouts.detail.emit(
        WorkoutDetail(
            "workout",
            "Push day",
            LocalDate.of(2026, 12, 26),
            lastActivity = 0,
            bodyWeightGrams = 80_000,
            emptyList(),
            listOf(exercise)
        )
    )

    private suspend fun TestScope.opened(exercise: WorkoutExercise): WorkoutViewModel {
        show(exercise)
        val viewModel =
            WorkoutViewModel("workout", workouts, exercises, queue, rest) { 0L }
        backgroundScope.launch(dispatcher) { viewModel.uiState.collect {} }
        return viewModel
    }

    private val WorkoutViewModel.shown get() = uiState.value.page!!.exercise

    private val WorkoutViewModel.main get() = WeightBox(KG, KG, shown.barGrams)

    private val WorkoutViewModel.other get() = WeightBox(LBS, KG, shown.barGrams)

    private fun WorkoutViewModel.type(box: WeightBox, text: String) {
        startTyping(box)
        typed(text)
    }

    private fun logged(grams: String) = listOf("logSet workout bench 1 $grams 10")

    @Test
    fun `the boxes take the exercise's bar and offer the toggle`() = test {
        val viewModel = opened(bench())

        assertEquals(20_000L, viewModel.shown.barGrams)
        assertTrue(viewModel.shown.offersPerSide)
        assertEquals(Weight(100_000), viewModel.shown.weight)
    }

    @Test
    fun `a weight raised to the bar is what is logged`() = test {
        val viewModel = opened(bench(grams = 15_000))

        assertEquals(Weight(20_000), viewModel.shown.weight)
        viewModel.log()

        assertEquals(logged("20000"), workouts.writes)
    }

    @Test
    fun `a side typed and logged in one tap is doubled, on the bar`() = test {
        val viewModel = opened(bench())

        viewModel.type(viewModel.main, "45")
        viewModel.log()

        assertEquals(logged("110000"), workouts.writes)
    }

    @Test
    fun `a warm-up is raised and logged per side too`() = test {
        val viewModel = opened(bench(grams = 15_000))

        viewModel.setWarmUp(true)
        viewModel.type(viewModel.main, "10")
        viewModel.log()

        assertEquals(listOf("logSet workout bench 1 40000 10 warm-up"), workouts.writes)
    }

    @Test
    fun `a mixed weight's plates go on the bar`() = test {
        // 20 kg of bar and 45 lb of plates.
        val viewModel = opened(bench(grams = 40_412, lbPartGrams = 20_412))

        viewModel.type(viewModel.main, "10")
        viewModel.log()

        assertEquals(logged("60412 lb 20412"), workouts.writes)
    }

    @Test
    fun `a mixed weight below the bar is logged as shown while a box is typed in`() = test {
        // 40 kg in all, 30 of them typed in pounds, so the main part is below the bar.
        val below = bench(grams = 40_000, lbPartGrams = 30_000)
        listOf(true to "5", true to "", false to "7").forEach { (inMain, text) ->
            workouts.writes.clear()
            val viewModel = opened(below)

            viewModel.type(if (inMain) viewModel.main else viewModel.other, text)
            val shown = viewModel.shown.weight!!
            viewModel.log()

            val written = "${shown.grams} lb ${shown.lbPartGrams}"
            assertEquals("$inMain '$text'", logged(written), workouts.writes)
        }
    }

    @Test
    fun `leaving or finishing with the bar sheet open still saves the bar`() = test {
        listOf<WorkoutViewModel.() -> Unit>({ leave() }, { finish() }).forEach { close ->
            exercises.loadings.clear()
            val viewModel = opened(bench())
            viewModel.openBar()
            viewModel.changeBar(15_000)

            viewModel.close()

            assertEquals(listOf(Triple("bench", true, 15_000L)), exercises.loadings)
        }
    }

    @Test
    fun `another bar is logged with the same plates`() = test {
        val viewModel = opened(bench())

        viewModel.openBar()
        viewModel.changeBar(15_000)
        viewModel.closeBar()
        viewModel.log()

        assertEquals(logged("95000"), workouts.writes)
    }

    @Test
    fun `a step right after a bar change keeps the plates, before anything is read`() = test {
        exercises.gate = CompletableDeferred()
        val viewModel = opened(bench())

        viewModel.openBar()
        viewModel.changeBar(15_000)
        viewModel.closeBar()
        viewModel.heavier(viewModel.main)

        assertEquals(Weight(97_500), viewModel.shown.weight)
    }

    @Test
    fun `text is read as its box was when tapped, though the loading changes`() = test {
        val viewModel = opened(bench())

        // Per side when tapped, totals by the time it is read.
        viewModel.type(viewModel.main, "45")
        show(bench(loading = Loading(isBarbell = true)))
        viewModel.commitTyped()

        assertEquals(Weight(110_000), viewModel.shown.weight)

        // And the other way round.
        viewModel.type(viewModel.main, "70")
        show(bench())
        viewModel.commitTyped()

        assertEquals(Weight(70_000), viewModel.shown.weight)
    }

    @Test
    fun `the toggle and the bar button read the box first`() = test {
        val viewModel = opened(bench(loading = Loading(isBarbell = true)))

        viewModel.type(viewModel.main, "90")
        viewModel.setPerSide(true)
        assertEquals(Weight(90_000), viewModel.shown.weight)

        viewModel.type(viewModel.main, "40")
        viewModel.openBar()
        viewModel.changeBar(15_000)

        assertEquals(Weight(95_000), viewModel.shown.weight)
    }

    @Test
    fun `the toggle keeps the total, and remembers without picking a bar`() = test {
        val viewModel = opened(bench(loading = Loading(isBarbell = true)))

        viewModel.setPerSide(true)

        assertEquals(20_000L, viewModel.shown.barGrams)
        assertEquals(Weight(100_000), viewModel.shown.weight)
        assertEquals(listOf(Triple("bench", true, null)), exercises.loadings)

        viewModel.setPerSide(false)

        assertNull(viewModel.shown.barGrams)
        assertEquals(Weight(100_000), viewModel.shown.weight)
    }

    @Test
    fun `turning it off keeps a weight that was raised`() = test {
        val viewModel = opened(bench(grams = 15_000))

        viewModel.setPerSide(false)

        assertEquals(Weight(20_000), viewModel.shown.weight)
        viewModel.log()
        assertEquals(logged("20000"), workouts.writes)
    }

    @Test
    fun `a blank weight stays blank`() = test {
        val blank = bench().copy(lastTimeSets = emptyList())
        val viewModel = opened(blank)

        viewModel.openBar()
        viewModel.changeBar(15_000)
        viewModel.closeBar()
        viewModel.setPerSide(false)
        viewModel.setPerSide(true)

        assertNull(viewModel.shown.weight)
    }

    @Test
    fun `the next set is filled in from the one logged, per side`() = test {
        val viewModel = opened(bench())

        show(bench(sets = listOf(WorkoutSet("a", 1, Weight(110_000), 10, 0, 0, 0, 1))))

        assertEquals(Weight(110_000), viewModel.shown.weight)
        assertEquals(45_000L, viewModel.shown.weight!!.inBox(viewModel.main))
    }

    @Test
    fun `two taps on the toggle end as the last one, saved in turn`() = test {
        val gate = CompletableDeferred<Unit>()
        exercises.slowLoading = gate
        val viewModel = opened(bench())

        viewModel.setPerSide(false)
        viewModel.setPerSide(true)
        gate.complete(Unit)

        assertEquals(20_000L, viewModel.shown.barGrams)
        assertEquals(
            listOf(Triple("bench", false, null), Triple("bench", true, null)),
            exercises.loadings
        )
    }

    @Test
    fun `a choice that can't be saved stays on screen and says so`() = test {
        exercises.failing = true
        val viewModel = opened(bench(loading = Loading(isBarbell = true)))

        viewModel.setPerSide(true)

        assertEquals(20_000L, viewModel.shown.barGrams)
        assertTrue(viewModel.uiState.value.saveFailed)

        viewModel.openBar()
        viewModel.changeBar(10_000)
        viewModel.closeBar()

        assertEquals(10_000L, viewModel.shown.barGrams)
        assertTrue(viewModel.uiState.value.saveFailed)
    }

    @Test
    fun `the bar sheet shows the bar, and saves only a change when it closes`() = test {
        val viewModel = opened(bench())

        viewModel.openBar()
        assertEquals(BarSheetState("Bench", 20_000, KG), viewModel.uiState.value.bar)
        viewModel.closeBar()
        assertNull(viewModel.uiState.value.bar)
        assertEquals(emptyList<Any>(), exercises.loadings)

        viewModel.openBar()
        viewModel.changeBar(10_000)
        viewModel.changeBar(15_000)
        assertEquals(15_000L, viewModel.uiState.value.bar?.barGrams)
        assertEquals(emptyList<Any>(), exercises.loadings)
        viewModel.closeBar()

        assertEquals(listOf(Triple("bench", true, 15_000L)), exercises.loadings)
    }

    @Test
    fun `closing the sheet again saves a bar that failed to save`() = test {
        exercises.failing = true
        val viewModel = opened(bench())
        viewModel.openBar()
        viewModel.changeBar(15_000)
        viewModel.closeBar()
        exercises.failing = false

        viewModel.openBar()
        viewModel.closeBar()

        assertEquals(listOf(Triple("bench", true, 15_000L)), exercises.loadings)

        // Saved now, so the next close sends nothing.
        viewModel.openBar()
        viewModel.closeBar()

        assertEquals(1, exercises.loadings.size)
    }

    @Test
    fun `an exercise that uses body weight is typed as totals, with no toggle`() = test {
        val viewModel = opened(bench(grams = 15_000, share = 65))

        assertNull(viewModel.shown.barGrams)
        assertTrue(!viewModel.shown.offersPerSide)
        assertEquals(Weight(15_000), viewModel.shown.weight)

        show(bench(grams = 100_000))

        assertEquals(20_000L, viewModel.shown.barGrams)
    }

    @Test
    fun `a logged set and a warm-up open per side and remember nothing`() = test {
        val set = WorkoutSet("a", 1, Weight(100_000), 10, 0, 0, 0, 1)
        val warm = WorkoutSet("w", 1, Weight(15_000), 10, 0, 0, 0, 2, isWarmUp = true)
        val viewModel = opened(bench(sets = listOf(set)).copy(warmUps = listOf(warm)))

        viewModel.openCorrection("a")
        val panel = viewModel.uiState.value.correction!!
        assertEquals(20_000L, panel.barFor(KG))
        viewModel.adjust(SetChange.Bar(15_000, KG))
        viewModel.saveCorrection()

        // Below the bar, it opens as a total, and is saved as it was.
        viewModel.openCorrection("w")
        assertNull(viewModel.uiState.value.correction!!.barFor(KG))
        viewModel.saveCorrection()

        assertEquals(
            listOf("correctSet a 95000 10", "correctSet w 15000 10"),
            workouts.writes
        )
        assertEquals(emptyList<Any>(), exercises.loadings)
    }

    @Test
    fun `the panel starts from the bar chosen on the screen`() = test {
        exercises.failing = true
        val set = WorkoutSet("a", 1, Weight(100_000), 10, 0, 0, 0, 1)
        val viewModel = opened(bench(sets = listOf(set)))
        viewModel.openBar()
        viewModel.changeBar(15_000)
        viewModel.closeBar()

        viewModel.openCorrection("a")

        assertEquals(15_000L, viewModel.uiState.value.correction!!.barFor(KG))
    }

    private fun earning(grams: Long) = bench(grams = grams).let { exercise ->
        exercise.copy(
            plan = Plan(sets = 1, reps = 10),
            lastTimePlan = Plan(sets = 1, reps = 10)
        )
    }

    @Test
    fun `the hint goes one step up as plus does`() = test {
        val viewModel = opened(earning(100_000))
        assertEquals(Weight(100_000), viewModel.shown.heavierFrom)
        val step = weightAbove(Weight(100_000), viewModel.main)

        viewModel.heavier(viewModel.main)
        assertEquals(step, viewModel.shown.weight)

        viewModel.lighter(viewModel.main)
        viewModel.goHeavier(viewModel.main)
        assertEquals(step, viewModel.shown.weight)
    }

    @Test
    fun `the hint is hidden after a raise`() = test {
        val viewModel = opened(earning(15_000))

        assertNull(viewModel.shown.heavierFrom)
    }

    @Test
    fun `the unit of the exercise picks the bar`() = test {
        val viewModel = opened(bench().copy(unit = LBS))

        assertEquals(20_412L, viewModel.shown.barGrams)
    }
}
