package com.luna.workoutjournal.ui.workout

import androidx.lifecycle.ViewModelStore
import com.luna.workoutjournal.data.FakeExerciseRepository
import com.luna.workoutjournal.data.FakeWorkoutRepository
import com.luna.workoutjournal.data.WorkoutRepository
import com.luna.workoutjournal.domain.EXERCISE_NOTE_LENGTH
import com.luna.workoutjournal.domain.FinishResult
import com.luna.workoutjournal.domain.Goal
import com.luna.workoutjournal.domain.Plan
import com.luna.workoutjournal.domain.PreFill
import com.luna.workoutjournal.domain.SetValues
import com.luna.workoutjournal.domain.Weight
import com.luna.workoutjournal.domain.WeightBox
import com.luna.workoutjournal.domain.WeightUnit
import com.luna.workoutjournal.domain.WeightUnit.KG
import com.luna.workoutjournal.domain.WeightUnit.LBS
import com.luna.workoutjournal.domain.WorkoutDetail
import com.luna.workoutjournal.domain.WorkoutExercise
import com.luna.workoutjournal.domain.WorkoutSet
import com.luna.workoutjournal.domain.formatWeight
import com.luna.workoutjournal.ui.playlists.PlanField
import com.luna.workoutjournal.ui.workout.SetChange
import com.luna.workoutjournal.ui.workout.SetChange.FewerReps
import com.luna.workoutjournal.ui.workout.SetChange.Heavier
import com.luna.workoutjournal.ui.workout.SetChange.Lighter
import com.luna.workoutjournal.ui.workout.SetChange.MoreReps
import com.luna.workoutjournal.ui.workout.SetChange.TypedReps
import com.luna.workoutjournal.ui.workout.SetChange.TypedWeight
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private const val HOUR = 60 * 60 * 1_000L

@OptIn(ExperimentalCoroutinesApi::class)
class WorkoutViewModelTest {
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
    private var clock = 0L
    private val workouts = FakeWorkoutRepository()
    private val exercises = FakeExerciseRepository()
    private val queue = WorkoutQueue(CoroutineScope(dispatcher))
    private val alarm = FakeRestAlarm()

    /** Added to the test's time to make the time since the phone started. */
    private var away = 0L
    private val memory = FakeRestMemory()
    private val rest = newRest()

    private fun newRest() = RestTimer(alarm, memory, { clock }) {
        dispatcher.scheduler.currentTime + away
    }

    private val bench = exercise(
        "bench",
        lastTime = listOf(SetValues(1, Weight(60_000), 10, 0), SetValues(2, Weight(60_000), 8, 0))
    )
    private val fly = exercise("fly", plan = Plan(sets = 2, reps = 12, weightGrams = 15_000))
    private val dip = exercise("dip", share = 100, plan = Plan(sets = 2, reps = 8))

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun test(body: suspend TestScope.() -> Unit) = runTest(dispatcher) { body() }

    private fun exercise(
        id: String,
        share: Int? = 0,
        plan: Plan = Plan(),
        lastTime: List<SetValues> = emptyList(),
        sets: List<WorkoutSet> = emptyList()
    ) = WorkoutExercise(id, id, share, plan, 90, sets, lastTime)

    private fun set(number: Int, grams: Long, reps: Int, sequence: Int = number) =
        WorkoutSet("set$sequence", number, Weight(grams), reps, 0, 0, 0, sequence)

    private fun WorkoutExercise.logged(vararg sets: WorkoutSet) = copy(sets = sets.toList())

    private fun detail(vararg exercises: WorkoutExercise, bodyWeight: Long? = null) = WorkoutDetail(
        "workout",
        "Push day",
        LocalDate.of(2026, 12, 26),
        lastActivity = 0,
        bodyWeight,
        emptyList(),
        exercises.toList()
    )

    private suspend fun show(vararg exercises: WorkoutExercise, bodyWeight: Long? = null) =
        workouts.detail.emit(detail(*exercises, bodyWeight = bodyWeight))

    private fun TestScope.opened(from: WorkoutRepository = workouts): WorkoutViewModel {
        val viewModel = WorkoutViewModel("workout", from, exercises, queue, rest) { clock }
        backgroundScope.launch(dispatcher) { viewModel.uiState.collect {} }
        return viewModel
    }

    private val WorkoutViewModel.state get() = uiState.value

    private val WorkoutViewModel.page get() = state.page!!

    private val WorkoutViewModel.shown get() = page.exercise

    private val WorkoutViewModel.numbers get() = shown.weight?.grams to shown.reps

    private val logButton = MainButton.Log(1, enabled = true)

    private fun WorkoutViewModel.type(field: PlanField, text: String) {
        if (field == PlanField.Weight) startTyping(KG.mainBox) else startTypingReps()
        typed(text)
        commitTyped()
    }

    @Test
    fun `nothing shows and nothing closes before the workout has loaded`() = test {
        val viewModel = opened()

        assertNull(viewModel.state.page)
        assertFalse(viewModel.state.close)
    }

    /** Fails to read the workout while [broken]. */
    private class FlakyWorkouts(private val real: FakeWorkoutRepository) :
        WorkoutRepository by real {
        var broken = true

        override fun workout(id: String) = flow {
            check(!broken) { "The disk is broken" }
            emitAll(real.detail)
        }
    }

    @Test
    fun `a workout that can't be read says so and can be tried again`() = test {
        show(bench)
        val flaky = FlakyWorkouts(workouts)
        val viewModel = opened(flaky)

        assertTrue(viewModel.state.loadFailed)
        assertNull(viewModel.state.page)
        assertFalse(viewModel.state.close)

        flaky.broken = false
        viewModel.retry()

        assertFalse(viewModel.state.loadFailed)
        assertEquals("bench", viewModel.shown.id)
    }

    @Test
    fun `a workout that can't be read can still be left`() = test {
        val viewModel = opened(FlakyWorkouts(workouts))

        viewModel.leave()

        assertTrue(viewModel.state.close)
    }

    @Test
    fun `it opens on the first exercise, pre-filled from last time`() = test {
        show(bench, fly)
        val viewModel = opened()

        assertEquals("bench", viewModel.shown.id)
        assertEquals(60_000L to 10, viewModel.numbers)
        assertEquals(logButton, viewModel.shown.button)
        assertEquals(Goal.NeedsMore(0), viewModel.page.volume.goal)
        assertFalse(viewModel.page.canUndo)
    }

    @Test
    fun `after logging, weight follows today and reps follow last time`() = test {
        show(bench, fly)
        val viewModel = opened()
        viewModel.heavier(KG.mainBox)

        viewModel.log()
        show(bench.logged(set(1, 62_500, 10)), fly)

        assertEquals(listOf("logSet workout bench 1 62500 10"), workouts.writes)
        assertEquals(62_500L to 8, viewModel.numbers)
        assertEquals(MainButton.Log(2, enabled = true), viewModel.shown.button)
        assertTrue(viewModel.page.canUndo)
    }

    @Test
    fun `switching exercise pre-fills it and keeps what was changed`() = test {
        show(bench, fly)
        val viewModel = opened()
        viewModel.moreReps()

        viewModel.select("fly")
        assertEquals(15_000L to 12, viewModel.numbers)

        viewModel.select("bench")
        assertEquals(60_000L to 11, viewModel.numbers)
    }

    @Test
    fun `typed numbers are kept to the limits`() = test {
        show(bench)
        val viewModel = opened()

        viewModel.type(PlanField.Weight, "5000")
        viewModel.type(PlanField.Reps, "500")
        assertEquals(1_000_000L to 100, viewModel.numbers)

        viewModel.heavier(KG.mainBox)
        viewModel.moreReps()
        assertEquals(1_000_000L to 100, viewModel.numbers)

        viewModel.type(PlanField.Weight, "0")
        viewModel.type(PlanField.Reps, "0")
        viewModel.lighter(KG.mainBox)
        viewModel.fewerReps()
        assertEquals(0L to 1, viewModel.numbers)
    }

    @Test
    fun `a number still being typed is what gets logged`() = test {
        show(bench)
        val viewModel = opened()
        viewModel.startTyping(KG.mainBox)
        viewModel.typed("70")

        viewModel.log()

        assertEquals(listOf("logSet workout bench 1 70000 10"), workouts.writes)
    }

    @Test
    fun `typing into a blank box enables the log button before Done`() = test {
        show(fly.copy(plan = Plan()))
        val viewModel = opened()

        viewModel.startTyping(KG.mainBox)
        viewModel.typed("60")

        assertEquals(logButton, viewModel.shown.button)
    }

    @Test
    fun `blank weight or reps cannot be logged`() = test {
        show(exercise("row", plan = Plan(reps = null)))
        val viewModel = opened()
        assertEquals(null to null, viewModel.numbers)
        assertEquals(MainButton.Log(1, enabled = false), viewModel.shown.button)

        viewModel.heavier(KG.mainBox)
        assertEquals(MainButton.Log(1, enabled = false), viewModel.shown.button)
        viewModel.log()
        assertTrue(workouts.writes.isEmpty())

        viewModel.moreReps()
        assertEquals(2_500L to 1, viewModel.numbers)
        assertEquals(logButton, viewModel.shown.button)
    }

    @Test
    fun `blank reps start from today's previous set`() = test {
        val row = exercise("row", plan = Plan(reps = null))
        show(row.logged(set(1, 40_000, 7)))
        val viewModel = opened()

        viewModel.fewerReps()

        assertEquals(40_000L to 7, viewModel.numbers)
    }

    @Test
    fun `a blank weight counts as 0 on a body-weight exercise`() = test {
        show(dip, bodyWeight = 70_000)
        val viewModel = opened()
        assertEquals(null to 8, viewModel.numbers)
        assertEquals(70_000L, viewModel.shown.bodyWeightGrams)

        viewModel.log()

        assertEquals(listOf("logSet workout dip 1 0 8"), workouts.writes)
    }

    @Test
    fun `a body-weight exercise waits for a body weight`() = test {
        show(dip)
        val viewModel = opened()

        viewModel.log()

        assertEquals(MainButton.AddBodyWeight, viewModel.shown.button)
        assertTrue(workouts.writes.isEmpty())
    }

    @Test
    fun `a double tap on a slow save logs one set`() = test {
        show(bench)
        val viewModel = opened()
        workouts.gate = CompletableDeferred()

        viewModel.log()
        viewModel.log()
        workouts.gate?.complete(Unit)
        viewModel.log()
        advanceTimeBy(499)
        viewModel.log()
        assertEquals(1, workouts.writes.size)

        advanceTimeBy(2)
        show(bench.logged(set(1, 60_000, 10)))
        viewModel.log()
        assertEquals("logSet workout bench 2 60000 8", workouts.writes.last())
    }

    @Test
    fun `a double tap on the last set does not finish the workout`() = test {
        show(fly.logged(set(1, 1, 1)))
        val viewModel = opened()

        viewModel.log()
        show(fly.logged(set(1, 1, 1), set(2, 1, 1)))
        viewModel.finishTapped()
        assertEquals(1, workouts.writes.size)

        advanceTimeBy(501)
        viewModel.finishTapped()
        assertEquals("finish workout", workouts.writes.last())
    }

    @Test
    fun `a double tap on an exercise's last set stays on it`() = test {
        show(fly.logged(set(1, 1, 1)), bench)
        val viewModel = opened()

        viewModel.log()
        show(fly.logged(set(1, 1, 1), set(2, 1, 1)), bench)
        viewModel.nextTapped("bench")
        assertEquals("fly", viewModel.shown.id)

        advanceTimeBy(501)
        viewModel.nextTapped("bench")
        assertEquals("bench", viewModel.shown.id)
    }

    @Test
    fun `a failed save keeps the numbers and says so`() = test {
        show(bench)
        val viewModel = opened()
        viewModel.moreReps()
        workouts.failing = true

        viewModel.log()

        assertTrue(viewModel.state.saveFailed)
        assertEquals(60_000L to 11, viewModel.numbers)

        workouts.failing = false
        advanceTimeBy(501)
        viewModel.log()
        assertFalse(viewModel.state.saveFailed)
    }

    @Test
    fun `a set already saved changes nothing`() = test {
        show(bench)
        val viewModel = opened()
        viewModel.moreReps()
        workouts.refusing = true

        viewModel.log()

        assertFalse(viewModel.state.saveFailed)
        assertEquals(60_000L to 11, viewModel.numbers)
    }

    @Test
    fun `after the planned sets the button leads to the next unfinished exercise`() = test {
        val doneBench = bench.logged(set(1, 1, 1), set(2, 1, 1), set(3, 1, 1))
        val doneFly = fly.logged(set(1, 1, 1, 4), set(2, 1, 1, 5))
        show(exercise("row"), doneBench, doneFly)
        val viewModel = opened()
        viewModel.select("bench")

        // Wraps round past the finished one.
        assertEquals(MainButton.Next("row", "row"), viewModel.shown.button)
    }

    @Test
    fun `logging the last planned set stays on the exercise`() = test {
        show(fly.logged(set(1, 1, 1)), bench)
        val viewModel = opened()

        show(fly.logged(set(1, 1, 1), set(2, 1, 1)), bench)

        assertEquals("fly", viewModel.shown.id)
        assertEquals(MainButton.Next("bench", "bench"), viewModel.shown.button)
    }

    @Test
    fun `with everything done the button finishes`() = test {
        show(fly.logged(set(1, 1, 1), set(2, 1, 1)))
        val viewModel = opened()

        assertEquals(MainButton.Finish, viewModel.shown.button)
        viewModel.finish()

        assertEquals(listOf("finish workout"), workouts.writes)
        assertTrue(viewModel.state.close)
    }

    @Test
    fun `a failed finish stays open and says so`() = test {
        show(bench)
        val viewModel = opened()
        workouts.failing = true

        viewModel.finish()

        assertTrue(viewModel.state.saveFailed)
        assertFalse(viewModel.state.close)
    }

    @Test
    fun `a workout that is gone closes the screen once`() = test {
        show(bench)
        val viewModel = opened()

        workouts.detail.emit(null)
        assertTrue(viewModel.state.close)

        viewModel.closed()
        workouts.detail.emit(null)
        assertFalse(viewModel.state.close)
    }

    @Test
    fun `gone before the answer to a finish still shows the result`() = test {
        show(bench.logged(set(1, 1, 1)))
        val viewModel = opened()
        workouts.gate = CompletableDeferred()

        viewModel.finish()
        workouts.detail.emit(null)
        assertFalse(viewModel.state.close)

        workouts.gate?.complete(Unit)

        assertTrue(viewModel.state.close)
        assertTrue(viewModel.state.showResult)
    }

    @Test
    fun `gone after the answer to a finish shows the result once`() = test {
        show(bench.logged(set(1, 1, 1)))
        val viewModel = opened()

        viewModel.finish()
        assertTrue(viewModel.state.close)
        assertTrue(viewModel.state.showResult)
        viewModel.closed()
        workouts.detail.emit(null)

        assertFalse(viewModel.state.close)
    }

    @Test
    fun `discarding, leaving and finishing nothing show no result`() = test {
        show(bench.logged(set(1, 1, 1)))
        val discarded = opened()
        discarded.discard()
        assertTrue(discarded.state.close)
        assertFalse(discarded.state.showResult)

        val left = opened()
        left.leave()
        assertTrue(left.state.close)
        assertFalse(left.state.showResult)

        workouts.finishResult = FinishResult.Discarded
        val empty = opened()
        empty.finish()
        assertTrue(empty.state.close)
        assertFalse(empty.state.showResult)
    }

    @Test
    fun `leaving while a finish saves shows no result`() = test {
        show(bench.logged(set(1, 1, 1)))
        val viewModel = opened()
        workouts.gate = CompletableDeferred()

        viewModel.finish()
        viewModel.leave()
        workouts.gate?.complete(Unit)

        assertTrue(viewModel.state.close)
        assertFalse(viewModel.state.showResult)
    }

    @Test
    fun `gone during a failed finish closes without a result`() = test {
        show(bench.logged(set(1, 1, 1)))
        val viewModel = opened()
        workouts.gate = CompletableDeferred()
        workouts.failing = true

        viewModel.finish()
        workouts.detail.emit(null)
        workouts.gate?.complete(Unit)

        assertTrue(viewModel.state.close)
        assertFalse(viewModel.state.showResult)
    }

    @Test
    fun `finishing a stale workout shows the result`() = test {
        clock = 13 * HOUR
        show(bench.logged(set(1, 1, 1)))
        val viewModel = opened()
        assertTrue(viewModel.state.question is WorkoutQuestion.Stale)

        viewModel.finish()

        assertTrue(viewModel.state.showResult)
    }

    @Test
    fun `leaving drops the workout if it is empty`() = test {
        show(bench)
        val viewModel = opened()

        viewModel.leave()
        viewModel.leave()

        assertTrue(viewModel.state.close)
        assertEquals(listOf("discardIfEmpty workout"), workouts.writes)
    }

    @Test
    fun `leaving while the first set saves drops nothing before the set is in`() = test {
        show(bench)
        val viewModel = opened()
        workouts.gate = CompletableDeferred()

        viewModel.log()
        viewModel.leave()
        assertTrue(viewModel.state.close)
        assertTrue(workouts.writes.isEmpty())
        workouts.gate?.complete(Unit)

        assertEquals(
            listOf("logSet workout bench 1 60000 10", "discardIfEmpty workout"),
            workouts.writes
        )
    }

    @Test
    fun `undo shows the exercise of the newest set`() = test {
        show(bench.logged(set(1, 1, 1, 2)), fly.logged(set(1, 1, 1, 1)))
        val viewModel = opened()
        viewModel.select("fly")

        viewModel.undo()

        assertEquals(listOf("undoLastSet workout"), workouts.writes)
        assertEquals("bench", viewModel.shown.id)
    }

    @Test
    fun `reopening shows the exercise of the last set`() = test {
        show(bench.logged(set(1, 1, 1, 2)), fly.logged(set(1, 1, 1, 1)))

        assertEquals("bench", opened().shown.id)
    }

    @Test
    fun `reopening shows the next unfinished one if that is done`() = test {
        val doneFly = fly.logged(set(1, 1, 1, 1), set(2, 1, 1, 2))
        show(exercise("row"), doneFly, bench)

        assertEquals("bench", opened().shown.id)
    }

    @Test
    fun `rows pair last time with today and mark the next set`() = test {
        val first = set(1, 62_500, 10)
        show(bench.logged(first))
        val viewModel = opened()

        assertEquals(
            listOf(
                SetRow(1, SetValues(1, Weight(60_000), 10, 0), first, isNext = false),
                SetRow(2, SetValues(2, Weight(60_000), 8, 0), null, isNext = true),
                SetRow(3, null, null, isNext = false)
            ),
            viewModel.shown.rows
        )
        assertEquals(listOf(1), viewModel.page.tabs.map { it.loggedSets })
    }

    @Test
    fun `a correction updates untouched numbers but not edited ones`() = test {
        val first = set(1, 60_000, 10)
        show(bench.logged(first))
        val viewModel = opened()
        viewModel.moreReps()

        viewModel.openCorrection("set1")
        viewModel.adjust(Heavier(KG.mainBox))
        viewModel.adjust(FewerReps)
        viewModel.saveCorrection()
        show(bench.logged(first.copy(weight = Weight(62_500), reps = 9)))

        assertEquals(listOf("correctSet set1 62500 9"), workouts.writes)
        assertNull(viewModel.state.correction)
        // The weight was not touched, so it follows; the reps were.
        assertEquals(62_500L to 9, viewModel.numbers)
    }

    @Test
    fun `a correction keeps to the limits and needs both numbers`() = test {
        show(bench.logged(set(1, 60_000, 10)))
        val viewModel = opened()
        viewModel.openCorrection("set1")

        viewModel.adjust(TypedWeight("", KG.mainBox))
        assertFalse(viewModel.state.correction!!.canSave)
        viewModel.saveCorrection()
        assertTrue(workouts.writes.isEmpty())

        viewModel.adjust(TypedWeight("5000", KG.mainBox))
        viewModel.adjust(TypedReps("500"))
        viewModel.saveCorrection()

        assertEquals(listOf("correctSet set1 1000000 100"), workouts.writes)
    }

    @Test
    fun `a failed correction keeps the panel and its numbers`() = test {
        show(bench.logged(set(1, 60_000, 10)))
        val viewModel = opened()
        viewModel.openCorrection("set1")
        viewModel.adjust(MoreReps)
        workouts.failing = true

        viewModel.saveCorrection()

        val correction = viewModel.state.correction!!
        assertTrue(correction.failed)
        assertEquals(11, correction.reps)
        viewModel.closeCorrection()
        assertNull(viewModel.state.correction)
    }

    @Test
    fun `an extra set, a second one, and undoing it`() = test {
        val done = arrayOf(set(1, 15_000, 12), set(2, 15_000, 12))
        show(fly.logged(*done))
        val viewModel = opened()
        assertTrue(viewModel.shown.canAddSet)
        assertEquals(MainButton.Finish, viewModel.shown.button)

        viewModel.addSet()
        assertFalse(viewModel.shown.canAddSet)
        assertEquals(MainButton.Log(3, enabled = true), viewModel.shown.button)
        assertEquals(3, viewModel.shown.rows.size)

        viewModel.log()
        show(fly.logged(*done, set(3, 15_000, 12)))
        assertEquals(MainButton.Finish, viewModel.shown.button)
        assertTrue(viewModel.shown.canAddSet)

        viewModel.addSet()
        assertEquals(MainButton.Log(4, enabled = true), viewModel.shown.button)
        advanceTimeBy(501)
        viewModel.log()
        show(fly.logged(*done, set(3, 15_000, 12), set(4, 15_000, 12)))
        assertEquals(4, viewModel.shown.rows.size)

        viewModel.undo()
        show(fly.logged(*done, set(3, 15_000, 12)))

        assertEquals(MainButton.Log(4, enabled = true), viewModel.shown.button)
        assertEquals("undoLastSet workout", workouts.writes.last())
    }

    @Test
    fun `no set can be added before the planned ones are done`() = test {
        show(bench)
        val viewModel = opened()

        assertFalse(viewModel.shown.canAddSet)
        viewModel.addSet()

        assertEquals(1, viewModel.shown.button.let { (it as MainButton.Log).setNumber })
        assertEquals(3, viewModel.shown.rows.size)
    }

    @Test
    fun `body weight is asked once, cancelled, then changed`() = test {
        show(dip, exercise("pull", share = 100), bench)
        val viewModel = opened()
        assertEquals(BodyWeightQuestion(currentGrams = null), viewModel.state.bodyWeight)

        viewModel.cancelBodyWeight()
        viewModel.select("pull")

        assertNull(viewModel.state.bodyWeight)
        assertEquals(MainButton.AddBodyWeight, viewModel.shown.button)

        viewModel.askBodyWeight()
        viewModel.saveBodyWeight(70_000)
        show(dip, exercise("pull", share = 100), bench, bodyWeight = 70_000)
        assertNull(viewModel.state.bodyWeight)
        assertEquals(70_000L, viewModel.shown.bodyWeightGrams)

        viewModel.askBodyWeight()
        assertEquals(BodyWeightQuestion(currentGrams = 70_000), viewModel.state.bodyWeight)
        viewModel.saveBodyWeight(71_000)

        assertEquals(
            listOf("setBodyWeight 70000", "setBodyWeight 71000"),
            workouts.writes
        )
    }

    @Test
    fun `body weight is not asked for an exercise that doesn't count it`() = test {
        show(bench)

        assertNull(opened().state.bodyWeight)
    }

    @Test
    fun `a body weight outside the range or that fails to save is not taken`() = test {
        show(dip)
        val viewModel = opened()

        viewModel.saveBodyWeight(19_999)
        viewModel.saveBodyWeight(300_001)
        assertTrue(workouts.writes.isEmpty())

        workouts.failing = true
        viewModel.saveBodyWeight(70_000)

        assertTrue(viewModel.state.bodyWeight!!.failed)
    }

    @Test
    fun `a body weight that fails after Cancel is still said`() = test {
        show(dip)
        val viewModel = opened()
        workouts.gate = CompletableDeferred()
        workouts.failing = true

        viewModel.saveBodyWeight(70_000)
        viewModel.cancelBodyWeight()
        assertFalse(viewModel.state.saveFailed)
        workouts.gate?.complete(Unit)

        assertNull(viewModel.state.bodyWeight)
        assertTrue(viewModel.state.saveFailed)

        workouts.failing = false
        viewModel.saveBodyWeight(70_000)

        assertFalse(viewModel.state.saveFailed)
    }

    @Test
    fun `finishing with sets left asks first`() = test {
        show(bench.logged(set(1, 1, 1)), fly)
        val viewModel = opened()

        viewModel.finishTapped()

        assertEquals(WorkoutQuestion.SetsLeft(4), viewModel.state.question)
        assertTrue(workouts.writes.isEmpty())
        viewModel.closeQuestion()
        assertNull(viewModel.state.question)

        viewModel.finishTapped()
        viewModel.finish()
        assertEquals(listOf("finish workout"), workouts.writes)
        assertTrue(viewModel.state.close)
        assertNull(viewModel.state.question)
    }

    @Test
    fun `finishing with none left finishes at once`() = test {
        show(fly.logged(set(1, 1, 1), set(2, 1, 1)))
        val viewModel = opened()

        viewModel.finishTapped()

        assertNull(viewModel.state.question)
        assertEquals(listOf("finish workout"), workouts.writes)
    }

    @Test
    fun `finishing with nothing logged only offers to discard`() = test {
        show(bench)
        val viewModel = opened()

        viewModel.finishTapped()

        assertEquals(WorkoutQuestion.Discard(0), viewModel.state.question)
        viewModel.discard()
        assertEquals(listOf("discard workout"), workouts.writes)
        assertTrue(viewModel.state.close)
    }

    @Test
    fun `discard asks twice`() = test {
        show(bench.logged(set(1, 1, 1), set(2, 1, 1)))
        val viewModel = opened()

        viewModel.finishTapped()
        viewModel.askDiscard()

        assertEquals(WorkoutQuestion.Discard(2), viewModel.state.question)
        assertTrue(workouts.writes.isEmpty())
        viewModel.discard()
        assertEquals(listOf("discard workout"), workouts.writes)
        assertTrue(viewModel.state.close)
    }

    @Test
    fun `a failed discard stays open and says so`() = test {
        show(bench.logged(set(1, 1, 1)))
        val viewModel = opened()
        workouts.failing = true

        viewModel.askDiscard()
        viewModel.discard()

        assertTrue(viewModel.state.saveFailed)
        assertFalse(viewModel.state.close)
    }

    @Test
    fun `a stale workout asks once, and Keep going doesn't ask again`() = test {
        clock = 13 * HOUR
        show(dip.logged(set(1, 0, 8)))
        val viewModel = opened()

        val question = WorkoutQuestion.Stale("Push day", LocalDate.of(2026, 12, 26))
        assertEquals(question, viewModel.state.question)
        // Nothing else is asked over it.
        assertNull(viewModel.state.bodyWeight)

        viewModel.keepGoing()
        viewModel.checkStale()
        show(dip.logged(set(1, 0, 8)), bench)

        assertNull(viewModel.state.question)
        assertTrue(workouts.writes.isEmpty())
    }

    @Test
    fun `a workout that goes stale while open asks on coming back`() = test {
        show(bench.logged(set(1, 1, 1)))
        val viewModel = opened()
        assertNull(viewModel.state.question)

        clock = 13 * HOUR
        viewModel.checkStale()

        assertTrue(viewModel.state.question is WorkoutQuestion.Stale)
    }

    @Test
    fun `discarding a stale workout asks again, and cancel goes back`() = test {
        clock = 13 * HOUR
        show(bench.logged(set(1, 1, 1)))
        val viewModel = opened()

        viewModel.askDiscard()
        assertEquals(WorkoutQuestion.Discard(1), viewModel.state.question)

        viewModel.closeQuestion()
        assertTrue(viewModel.state.question is WorkoutQuestion.Stale)
    }

    @Test
    fun `a stale workout without sets is dropped`() = test {
        clock = 13 * HOUR
        show(bench)
        val viewModel = opened()

        assertNull(viewModel.state.question)
        assertTrue(viewModel.state.close)
        assertEquals(listOf("discardIfEmpty workout"), workouts.writes)
    }

    @Test
    fun `swap is offered until the planned sets are done`() = test {
        show(fly, bench)
        val viewModel = opened()
        assertTrue(viewModel.shown.canSwap)

        show(fly.logged(set(1, 1, 1)), bench)
        assertTrue(viewModel.shown.canSwap)

        show(fly.logged(set(1, 1, 1), set(2, 1, 1)), bench)
        viewModel.select("fly")
        assertFalse(viewModel.shown.canSwap)
    }

    @Test
    fun `remove is offered with no sets and another exercise left`() = test {
        show(bench, fly)
        val viewModel = opened()
        assertTrue(viewModel.shown.canRemove)

        show(bench.logged(set(1, 1, 1)), fly)
        assertFalse(viewModel.shown.canRemove)

        show(fly)
        assertFalse(viewModel.shown.canRemove)
    }

    @Test
    fun `remove takes out the shown exercise, once`() = test {
        show(bench, fly)
        val viewModel = opened()
        viewModel.select("fly")
        workouts.gate = CompletableDeferred()

        viewModel.removeExercise()
        viewModel.removeExercise()
        workouts.gate?.complete(Unit)

        assertEquals(listOf("removeExercise workout fly"), workouts.writes)
        show(bench)
        assertEquals("bench", viewModel.shown.id)
        assertFalse(viewModel.state.saveFailed)
    }

    @Test
    fun `a failed or refused remove says so`() = test {
        show(bench, fly)
        val viewModel = opened()
        workouts.failing = true

        viewModel.removeExercise()
        assertTrue(viewModel.state.saveFailed)

        workouts.failing = false
        workouts.refusing = true
        viewModel.select("bench")
        viewModel.removeExercise()
        assertTrue(viewModel.state.saveFailed)
    }

    @Test
    fun `an exercise swapped in for the shown one is shown`() = test {
        show(bench, fly)
        val viewModel = opened()

        show(dip, fly, bodyWeight = 70_000)

        assertEquals("dip", viewModel.shown.id)
    }

    @Test
    fun `swapping the shown exercise away and back leaves the warm-up switch off`() = test {
        show(bench, fly)
        val viewModel = opened()
        viewModel.setWarmUp(true)

        show(exercise("row"), fly)
        show(bench, fly)

        assertEquals("bench", viewModel.shown.id)
        assertFalse(viewModel.shown.warmUp)
    }

    @Test
    fun `an exercise given the shown one's remaining sets is shown`() = test {
        show(bench.logged(set(1, 1, 1)), fly)
        val viewModel = opened()

        val kept = bench.copy(plan = Plan(sets = 1)).logged(set(1, 1, 1))
        show(kept, dip, fly, bodyWeight = 70_000)

        assertEquals("dip", viewModel.shown.id)
    }

    @Test
    fun `an added or removed exercise doesn't pass for a swapped one`() = test {
        show(bench, fly)
        val viewModel = opened()
        viewModel.select("fly")

        show(bench, fly, dip)
        assertEquals("fly", viewModel.shown.id)

        show(bench, dip)
        assertEquals("bench", viewModel.shown.id)
    }

    private val WorkoutViewModel.restLeft get() = state.restLeft

    @Test
    fun `a screen brought back after leaving works again`() = test {
        show(bench)
        val viewModel = opened()
        viewModel.leave()
        viewModel.closed()

        viewModel.shownAgain()
        viewModel.log()

        assertEquals("logSet workout bench 1 60000 10", workouts.writes.last())
        viewModel.leave()
        assertTrue(viewModel.state.close)
    }

    @Test
    fun `a second of rest doesn't rebuild the page`() = test {
        show(bench, fly)
        val viewModel = opened()
        viewModel.log()
        val page = viewModel.page

        advanceTimeBy(1_001)

        assertEquals(89, viewModel.restLeft)
        assertSame(page, viewModel.page)
    }

    @Test
    fun `logging starts a rest that counts down`() = test {
        show(bench, fly)
        val viewModel = opened()
        assertNull(viewModel.restLeft)

        viewModel.log()

        assertEquals(90, viewModel.restLeft)
        assertEquals(listOf("set 90000 bench 2"), alarm.calls)
        advanceTimeBy(6_001)
        assertEquals(84, viewModel.restLeft)
        advanceTimeBy(84_000)
        assertNull(viewModel.restLeft)
    }

    @Test
    fun `the rest is still right after the app was away`() = test {
        show(bench)
        val viewModel = opened()
        viewModel.log()

        away = 60_000
        advanceTimeBy(1_001)

        assertEquals(29, viewModel.restLeft)
    }

    @Test
    fun `an exercise's own rest length is used, and the next set restarts it`() = test {
        show(bench.copy(restSeconds = 120), fly)
        val viewModel = opened()
        viewModel.log()
        assertEquals(120, viewModel.restLeft)

        advanceTimeBy(30_000)
        show(bench.copy(restSeconds = 120).logged(set(1, 60_000, 10)), fly)
        viewModel.log()

        assertEquals(120, viewModel.restLeft)
    }

    @Test
    fun `a rest that is off doesn't start`() = test {
        show(bench.copy(restSeconds = 0))
        val viewModel = opened()

        viewModel.log()

        assertNull(viewModel.restLeft)
        assertNull(rest.endsAt.value)
    }

    @Test
    fun `no rest after the last planned set, even with an extra row open`() = test {
        val first = set(1, 15_000, 12)
        show(fly.logged(first))
        val viewModel = opened()
        rest.start(90, NextSet("fly", 2))

        viewModel.log()

        assertNull(rest.endsAt.value)
        show(fly.logged(first, set(2, 15_000, 12)))
        viewModel.addSet()
        advanceTimeBy(501)
        viewModel.log()
        assertNull(rest.endsAt.value)
    }

    @Test
    fun `after an exercise's last set the rest leads to the next one`() = test {
        val first = set(1, 15_000, 12)
        show(fly.logged(first), bench)
        val viewModel = opened()

        viewModel.log()

        assertEquals("set 90000 bench 1", alarm.calls.last())
    }

    @Test
    fun `what is up next follows the list while resting`() = test {
        show(fly.logged(set(1, 15_000, 12)), bench)
        val viewModel = opened()
        viewModel.log()

        val done = fly.logged(set(1, 15_000, 12), set(2, 15_000, 12))
        show(done, dip, bench)

        assertEquals("set 90000 dip 1", alarm.calls.last())
        assertEquals(90, viewModel.restLeft)
    }

    @Test
    fun `a set that didn't save starts no rest`() = test {
        show(bench)
        val viewModel = opened()
        workouts.refusing = true

        viewModel.log()

        assertNull(rest.endsAt.value)
    }

    @Test
    fun `leaving while a set saves still starts its rest`() = test {
        show(bench)
        val viewModel = opened()
        val store = ViewModelStore()
        store.put("workout", viewModel)
        workouts.gate = CompletableDeferred()

        viewModel.log()
        viewModel.leave()
        store.clear()
        workouts.gate?.complete(Unit)

        assertEquals(90_000L, rest.endsAt.value)
    }

    @Test
    fun `skip and undo stop the rest`() = test {
        show(bench.logged(set(1, 60_000, 10)))
        val viewModel = opened()
        val stops = listOf(
            viewModel::skipRest,
            viewModel::undo
        )
        stops.forEach { stop ->
            rest.start(90, NextSet("bench", 2))

            stop()

            assertNull(rest.endsAt.value)
            assertNull(viewModel.restLeft)
        }
    }

    @Test
    fun `finish and discard leave the rest to the timer's own watch`() = test {
        show(bench.logged(set(1, 60_000, 10)))
        val viewModel = opened()
        rest.start(90, NextSet("bench", 2))
        workouts.failing = true

        viewModel.finish()
        assertEquals(90, viewModel.restLeft)

        workouts.failing = false
        viewModel.discard()
        assertEquals(90_000L, rest.endsAt.value)
    }

    @Test
    fun `reopening a closed app takes the rest up from the last set's time`() = test {
        clock = 30_000
        show(bench.logged(set(1, 60_000, 10)))

        val viewModel = opened()

        assertEquals(60, viewModel.restLeft)
        assertEquals("set 60000 bench 2", alarm.calls.last())
    }

    @Test
    fun `a skipped rest stays skipped when the screen is opened again`() = test {
        show(bench.logged(set(1, 60_000, 10)))
        opened().skipRest()

        assertNull(opened().restLeft)
    }

    @Test
    fun `a skipped rest stays skipped after the app is killed`() = test {
        show(bench.logged(set(1, 60_000, 10)))
        opened().skipRest()

        // A new run has a new timer, which only the memory reaches.
        val reopened = WorkoutViewModel("workout", workouts, exercises, queue, newRest()) {
            clock
        }
        backgroundScope.launch(dispatcher) { reopened.uiState.collect {} }

        assertNull(reopened.restLeft)
    }

    @Test
    fun `no rest is taken up once it is over, off or not needed`() = test {
        clock = 90_000
        show(bench.logged(set(1, 60_000, 10)))
        assertNull(opened().restLeft)

        clock = 1_000
        show(bench.copy(restSeconds = 0).logged(set(1, 60_000, 10)))
        assertNull(opened().restLeft)

        show(fly.logged(set(1, 15_000, 12), set(2, 15_000, 12)))
        assertNull(opened().restLeft)
    }

    /** A set of 62,500 g is planned, which is 137.8 lb as shown. */
    private val press = exercise("press", plan = Plan(weightGrams = 62_500))

    /** 63,503 g is 140 lb, and 63.5 kg as shown. */
    private val curl = exercise("curl", plan = Plan(weightGrams = 63_503))

    /** The weight box tapped, which reports what it shows, and left or not. */
    private fun WorkoutViewModel.tapWeight(shown: String, unit: WeightUnit) {
        startTyping(unit.mainBox)
        typed(shown)
    }

    private val WorkoutViewModel.correcting get() = state.correction!!.weight!!.grams

    @Test
    fun `a weight tapped and left in pounds is logged with its exact grams`() = test {
        show(press)
        val viewModel = opened()

        viewModel.tapWeight("137.8", LBS)
        viewModel.commitTyped()
        viewModel.log()

        assertEquals(listOf("logSet workout press 1 62500 10"), workouts.writes)
    }

    @Test
    fun `logging with the box open in pounds keeps the exact grams`() = test {
        show(press)
        val viewModel = opened()

        viewModel.tapWeight("137.8", LBS)
        assertEquals(62_500L, viewModel.shown.weight?.grams)
        viewModel.log()

        assertEquals(listOf("logSet workout press 1 62500 10"), workouts.writes)
    }

    @Test
    fun `a correction focused and saved in pounds keeps the exact grams`() = test {
        show(press.logged(set(1, 62_500, 10)))
        val viewModel = opened()
        viewModel.openCorrection("set1")

        viewModel.adjust(TypedWeight("137.8", LBS.mainBox))
        viewModel.saveCorrection()

        assertEquals(listOf("correctSet set1 62500 10"), workouts.writes)
    }

    @Test
    fun `typing back what was saved in pounds returns the exact grams`() = test {
        show(press.logged(set(1, 62_500, 10)))
        val viewModel = opened()
        viewModel.openCorrection("set1")

        viewModel.adjust(TypedWeight("140", LBS.mainBox))
        assertEquals(63_503L, viewModel.correcting)
        listOf("1", "13", "137", "137.", "137.8").forEach {
            viewModel.adjust(TypedWeight(it, LBS.mainBox))
        }
        viewModel.saveCorrection()

        assertEquals(listOf("correctSet set1 62500 10"), workouts.writes)
    }

    @Test
    fun `a set steps to the next 5 pounds`() = test {
        show(press)
        val viewModel = opened()

        viewModel.heavier(LBS.mainBox)
        assertEquals(63_503L, viewModel.shown.weight?.grams)
        viewModel.lighter(LBS.mainBox)

        assertEquals("135", formatWeight(viewModel.shown.weight!!.grams, LBS))
    }

    @Test
    fun `a correction steps to the next 5 pounds`() = test {
        show(press.logged(set(1, 62_500, 10)))
        val viewModel = opened()
        viewModel.openCorrection("set1")

        viewModel.adjust(Heavier(LBS.mainBox))
        assertEquals(63_503L, viewModel.correcting)
        viewModel.adjust(Lighter(LBS.mainBox))

        assertEquals("135", formatWeight(viewModel.correcting, LBS))
    }

    @Test
    fun `typing that started in pounds is read in pounds`() = test {
        show(press)
        val viewModel = opened()

        viewModel.tapWeight("140", LBS)
        viewModel.heavier(KG.mainBox)

        // 140 lb is 63.5 kg, and a step up from there is 66.
        assertEquals(66_000L, viewModel.shown.weight?.grams)
    }

    @Test
    fun `a box closed by a change of unit commits in its own unit`() = test {
        show(press)
        val viewModel = opened()
        viewModel.tapWeight("70", KG)

        // The old box leaves, committing, before the new one can be tapped.
        viewModel.commitTyped()
        viewModel.tapWeight("154.3", LBS)
        viewModel.commitTyped()
        viewModel.log()

        assertEquals(listOf("logSet workout press 1 70000 10"), workouts.writes)
    }

    @Test
    fun `a blank weight stays blank in pounds`() = test {
        show(exercise("row"))
        val viewModel = opened()

        viewModel.tapWeight("", LBS)
        viewModel.commitTyped()
        viewModel.lighter(LBS.mainBox)

        assertNull(viewModel.shown.weight?.grams)
    }

    @Test
    fun `pounds stop at 1000 kg`() = test {
        show(press)
        val viewModel = opened()

        viewModel.tapWeight("5000", LBS)
        viewModel.commitTyped()
        viewModel.heavier(LBS.mainBox)
        assertEquals(1_000_000L, viewModel.shown.weight?.grams)

        viewModel.tapWeight("2204.6", LBS)
        viewModel.commitTyped()
        assertEquals(1_000_000L, viewModel.shown.weight?.grams)
    }

    @Test
    fun `a weight tapped and left in kg is logged with its exact grams`() = test {
        show(curl)
        val viewModel = opened()

        viewModel.tapWeight("63.5", KG)
        viewModel.commitTyped()
        viewModel.log()

        assertEquals(listOf("logSet workout curl 1 63503 10"), workouts.writes)
    }

    @Test
    fun `logging with the box open in kg keeps the exact grams`() = test {
        show(curl)
        val viewModel = opened()

        viewModel.tapWeight("63.5", KG)
        viewModel.log()

        assertEquals(listOf("logSet workout curl 1 63503 10"), workouts.writes)
    }

    @Test
    fun `a correction focused and saved in kg keeps the exact grams`() = test {
        show(curl.logged(set(1, 63_503, 10)))
        val viewModel = opened()
        viewModel.openCorrection("set1")

        viewModel.adjust(TypedWeight("63.5", KG.mainBox))
        viewModel.saveCorrection()

        assertEquals(listOf("correctSet set1 63503 10"), workouts.writes)
    }

    @Test
    fun `typing back what was saved in kg returns the exact grams`() = test {
        show(curl.logged(set(1, 63_503, 10)))
        val viewModel = opened()
        viewModel.openCorrection("set1")

        viewModel.adjust(TypedWeight("70", KG.mainBox))
        viewModel.adjust(TypedWeight("63.5", KG.mainBox))
        viewModel.saveCorrection()

        assertEquals(listOf("correctSet set1 63503 10"), workouts.writes)
    }

    @Test
    fun `a set and a correction step 2,5 kg from the number shown`() = test {
        show(curl.logged(set(1, 63_503, 10)))
        val viewModel = opened()

        viewModel.heavier(KG.mainBox)
        assertEquals(66_000L, viewModel.shown.weight?.grams)

        viewModel.openCorrection("set1")
        viewModel.adjust(Lighter(KG.mainBox))
        assertEquals(61_000L, viewModel.correcting)
    }

    private fun warmUp(number: Int, grams: Long = 20_000, sequence: Int = number) =
        WorkoutSet("warm$sequence", number, Weight(grams), 10, 0, 0, 0, sequence, isWarmUp = true)

    private fun WorkoutExercise.warmedUp(vararg sets: WorkoutSet) = copy(warmUps = sets.toList())

    private val warmUpButton = MainButton.Log(1, enabled = true, warmUp = true)

    @Test
    fun `the switch is off, and on makes the next save a warm-up`() = test {
        show(bench)
        val viewModel = opened()
        assertFalse(viewModel.shown.warmUp)
        assertEquals(logButton, viewModel.shown.button)

        viewModel.setWarmUp(true)

        assertTrue(viewModel.shown.warmUp)
        assertEquals(warmUpButton, viewModel.shown.button)
        assertTrue(viewModel.shown.rows.none { it.isNext })
        assertEquals(60_000L to 10, viewModel.numbers)
        viewModel.log()
        assertEquals("logSet workout bench 1 60000 10 warm-up", workouts.writes.single())
    }

    @Test
    fun `switching off again changes no number and logs a set`() = test {
        show(bench)
        val viewModel = opened()
        viewModel.type(PlanField.Weight, "20")
        viewModel.setWarmUp(true)
        assertEquals(20_000L to 10, viewModel.numbers)

        viewModel.setWarmUp(false)

        assertEquals(20_000L to 10, viewModel.numbers)
        viewModel.log()
        assertEquals("logSet workout bench 1 20000 10", workouts.writes.single())
    }

    @Test
    fun `it is on for one set, and the boxes go back to the working set's`() = test {
        show(bench)
        val viewModel = opened()
        viewModel.setWarmUp(true)
        viewModel.type(PlanField.Weight, "20")

        viewModel.log()
        show(bench.warmedUp(warmUp(1)))

        assertFalse(viewModel.shown.warmUp)
        assertEquals(60_000L to 10, viewModel.numbers)
        assertEquals(logButton, viewModel.shown.button)
        assertEquals(listOf(warmUp(1)), viewModel.shown.warmUps)
        assertTrue(viewModel.shown.rows.first().isNext)
        advanceTimeBy(501)
        viewModel.log()
        assertEquals("logSet workout bench 1 60000 10", workouts.writes.last())
    }

    @Test
    fun `an exercise never logged starts blank again after a warm-up`() = test {
        val row = exercise("row", plan = Plan(reps = null))
        show(row)
        val viewModel = opened()
        viewModel.setWarmUp(true)
        viewModel.type(PlanField.Weight, "20")
        viewModel.type(PlanField.Reps, "12")

        viewModel.log()
        show(row.warmedUp(warmUp(1)))

        assertEquals(null to null, viewModel.numbers)
    }

    @Test
    fun `a double tap on a slow warm-up saves one, and the switch waits`() = test {
        show(bench)
        val viewModel = opened()
        viewModel.setWarmUp(true)
        workouts.gate = CompletableDeferred()

        viewModel.log()
        viewModel.log()
        viewModel.setWarmUp(false)
        assertTrue(viewModel.shown.warmUp)
        workouts.gate?.complete(Unit)
        viewModel.log()

        assertEquals(listOf("logSet workout bench 1 60000 10 warm-up"), workouts.writes)
        assertFalse(viewModel.shown.warmUp)
    }

    @Test
    fun `a failed warm-up keeps the switch and the numbers`() = test {
        show(bench)
        val viewModel = opened()
        viewModel.setWarmUp(true)
        viewModel.type(PlanField.Weight, "20")
        workouts.failing = true

        viewModel.log()

        assertTrue(viewModel.state.saveFailed)
        assertTrue(viewModel.shown.warmUp)
        assertEquals(20_000L to 10, viewModel.numbers)
    }

    @Test
    fun `the switch is off again after another exercise`() = test {
        show(bench, fly)
        val viewModel = opened()
        viewModel.setWarmUp(true)

        viewModel.select("fly")
        assertFalse(viewModel.shown.warmUp)
        viewModel.select("bench")

        assertFalse(viewModel.shown.warmUp)
    }

    @Test
    fun `undo takes back a warm-up and leaves the switch off`() = test {
        show(bench)
        val viewModel = opened()
        viewModel.setWarmUp(true)
        viewModel.log()
        show(bench.warmedUp(warmUp(1)))
        advanceTimeBy(501)
        assertTrue(viewModel.page.canUndo)

        viewModel.undo()
        show(bench)

        assertEquals("undoLastSet workout", workouts.writes.last())
        assertFalse(viewModel.shown.warmUp)
        assertFalse(viewModel.page.canUndo)
    }

    @Test
    fun `leaving with only warm-ups never discards outright`() = test {
        show(bench.warmedUp(warmUp(1)))
        val viewModel = opened()

        viewModel.leave()

        // The repository keeps a workout with a set of either kind.
        assertEquals(listOf("discardIfEmpty workout"), workouts.writes)
        assertTrue(viewModel.state.close)
        assertFalse(viewModel.state.showResult)
    }

    @Test
    fun `a warm-up on an exercise with no sets planned rests before another`() = test {
        show(fly.copy(plan = Plan(sets = 0)).warmedUp(warmUp(1)), bench)
        val viewModel = opened()
        viewModel.select("fly")
        viewModel.addSet()
        viewModel.setWarmUp(true)

        viewModel.log()

        assertEquals("set 90000 bench 1", alarm.calls.last())
    }

    @Test
    fun `warm-ups count in no tick, plan or total`() = test {
        show(fly.warmedUp(warmUp(1), warmUp(2)), bench)
        val viewModel = opened()

        val tab = viewModel.page.tabs.first()
        assertEquals(0, tab.loggedSets)
        assertFalse(tab.done)
        assertNull(viewModel.page.volumeGrams)
        assertEquals(1, viewModel.shown.rows.first { it.isNext }.number)
        assertEquals(2, viewModel.shown.rows.size)
        assertFalse(viewModel.shown.canRemove)
    }

    @Test
    fun `an exercise swapped out after warm-ups has no tick`() = test {
        show(bench.copy(plan = Plan(sets = 0)).warmedUp(warmUp(1)), fly)
        val viewModel = opened()

        assertFalse(viewModel.page.tabs.first().done)
    }

    @Test
    fun `finish counts planned sets only`() = test {
        show(fly.warmedUp(warmUp(1)).logged(set(1, 1, 1, sequence = 2)))
        val viewModel = opened()

        viewModel.finishTapped()

        assertEquals(WorkoutQuestion.SetsLeft(1), viewModel.state.question)
    }

    @Test
    fun `with only warm-ups, finish offers to discard`() = test {
        show(bench.warmedUp(warmUp(1)), fly)
        val viewModel = opened()

        viewModel.finishTapped()

        assertEquals(WorkoutQuestion.Discard(1, onlyWarmUps = true), viewModel.state.question)
        assertTrue(workouts.writes.isEmpty())
    }

    @Test
    fun `a finish refused for only warm-ups stays open, resting, and asks`() = test {
        show(bench.logged(set(1, 60_000, 10)))
        val viewModel = opened()
        rest.start(90, NextSet("bench", 2))
        workouts.finishResult = FinishResult.OnlyWarmUps

        viewModel.finish()

        assertFalse(viewModel.state.close)
        assertEquals(90_000L, rest.endsAt.value)
        val question = viewModel.state.question as WorkoutQuestion.Discard
        assertTrue(question.onlyWarmUps)
        viewModel.discard()
        assertEquals("discard workout", workouts.writes.last())
    }

    @Test
    fun `a stale workout with only warm-ups asks, and is not dropped`() = test {
        clock = 13 * HOUR
        show(bench.warmedUp(warmUp(1)))
        val viewModel = opened()

        val question = viewModel.state.question as WorkoutQuestion.Stale
        assertTrue(question.onlyWarmUps)
        assertTrue(workouts.writes.isEmpty())
    }

    @Test
    fun `the rest after a warm-up leads to the next working set`() = test {
        show(bench)
        val viewModel = opened()
        viewModel.setWarmUp(true)

        viewModel.log()

        assertEquals(90, viewModel.restLeft)
        assertEquals("set 90000 bench 1", alarm.calls.last())
    }

    @Test
    fun `a warm-up on an extra row rests before the same exercise`() = test {
        val done = fly.logged(set(1, 1, 1), set(2, 1, 1))
        show(done, bench)
        val viewModel = opened()
        viewModel.select("fly")
        viewModel.addSet()
        viewModel.setWarmUp(true)

        viewModel.log()
        show(done.warmedUp(warmUp(1, sequence = 3)), bench)

        assertEquals("set 90000 fly 3", alarm.calls.last())
    }

    @Test
    fun `a rest after a warm-up is taken up again after a restart`() = test {
        clock = 30_000
        show(bench.warmedUp(warmUp(1)))

        val viewModel = opened()

        assertEquals(60, viewModel.restLeft)
        assertEquals("set 60000 bench 1", alarm.calls.last())
    }

    @Test
    fun `a tapped warm-up is corrected by its id, not by its number`() = test {
        show(bench.logged(set(1, 60_000, 10, sequence = 2)).warmedUp(warmUp(1)))
        val viewModel = opened()

        viewModel.openCorrection("warm1")

        val correction = viewModel.state.correction!!
        assertTrue(correction.savedAsWarmUp)
        assertEquals(20_000L, correction.weight?.grams)
        viewModel.saveCorrection()
        assertEquals("correctSet warm1 20000 10", workouts.writes.single())
    }

    @Test
    fun `the shown exercise's note is on the page, and the dialog starts with it`() = test {
        show(bench.copy(note = "Seat 4"), fly)
        val viewModel = opened()
        assertEquals("Seat 4", viewModel.shown.note)

        viewModel.editNote()

        val form = viewModel.state.note!!
        assertEquals("bench", form.id)
        assertEquals("bench", form.name)
        assertEquals("Seat 4", form.text)
        assertEquals(EXERCISE_NOTE_LENGTH, form.limit)
    }

    @Test
    fun `a note is saved to the exercise it was opened for`() = test {
        show(bench, fly)
        val viewModel = opened()
        viewModel.editNote()
        viewModel.notes.typed("Seat 4")

        viewModel.select("fly")
        viewModel.notes.save()

        assertEquals(listOf("bench" to "Seat 4"), exercises.notes)
        assertNull(viewModel.state.note)
    }

    @Test
    fun `saving a note keeps the next set, the exercise, the switch and the rest`() = test {
        show(bench, fly)
        val viewModel = opened()
        viewModel.log()
        viewModel.select("fly")
        viewModel.setWarmUp(true)
        viewModel.startTyping(KG.mainBox)
        viewModel.typed("17.5")
        viewModel.editNote()
        viewModel.notes.typed("Seat 4")
        val before = viewModel.shown
        val left = viewModel.restLeft
        assertEquals(17_500L, before.weight?.grams)

        viewModel.notes.save()
        show(bench, fly.copy(note = "Seat 4"))

        assertEquals(before.copy(note = "Seat 4"), viewModel.shown)
        assertEquals(left, viewModel.restLeft)
    }

    @Test
    fun `an exercise swapped in shows its own note`() = test {
        show(bench.copy(note = "Seat 4"), fly)
        val viewModel = opened()

        show(dip.copy(note = "Pin 7"), fly, bodyWeight = 70_000)

        assertEquals("Pin 7", viewModel.shown.note)
    }

    @Test
    fun `a question goes over the note, which keeps its text`() = test {
        show(bench.logged(set(1, 1, 1)))
        val viewModel = opened()
        viewModel.editNote()
        viewModel.notes.typed("Seat 4")

        clock = 13 * HOUR
        viewModel.checkStale()
        assertNull(viewModel.state.note)
        assertTrue(viewModel.state.question is WorkoutQuestion.Stale)

        viewModel.keepGoing()
        assertEquals("Seat 4", viewModel.state.note?.text)
    }

    @Test
    fun `a failed note save keeps the dialog and its text`() = test {
        show(bench)
        val viewModel = opened()
        viewModel.editNote()
        viewModel.notes.typed("Seat 4")
        exercises.failing = true

        viewModel.notes.save()

        assertEquals("Seat 4", viewModel.state.note?.text)
        assertEquals(true, viewModel.state.note?.failed)
    }

    @Test
    fun `typing a note doesn't build the page again`() = test {
        show(bench)
        val viewModel = opened()
        viewModel.editNote()
        val page = viewModel.page

        viewModel.notes.typed("Seat 4")

        assertEquals("Seat 4", viewModel.state.note?.text)
        assertSame(page, viewModel.page)
    }

    @Test
    fun `no note is written once the workout is being left`() = test {
        show(bench)
        val viewModel = opened()
        viewModel.leave()

        viewModel.editNote()

        assertNull(viewModel.state.note)
    }

    /** Last time every one of 3 × 5 was done at [grams]. */
    private fun earned(id: String, grams: Long = 60_000, share: Int = 0) = exercise(
        id,
        share = share,
        plan = Plan(sets = 3, reps = 5),
        lastTime = (1..3).map { SetValues(it, Weight(grams), 5, share) }
    ).copy(lastTimePlan = Plan(sets = 3, reps = 5))

    @Test
    fun `the hint shows with last time's weight in the box and writes nothing`() = test {
        show(earned("bench"))
        val viewModel = opened()

        assertEquals(Weight(60_000), viewModel.shown.heavierFrom)
        assertEquals(60_000L to 5, viewModel.numbers)
        assertTrue(workouts.writes.isEmpty())
    }

    @Test
    fun `tapping the hint fills in the next weight, which the log saves`() = test {
        show(earned("bench"))
        val viewModel = opened()

        viewModel.goHeavier(KG.mainBox)

        assertEquals(62_500L to 5, viewModel.numbers)
        assertNull(viewModel.shown.heavierFrom)
        assertTrue(workouts.writes.isEmpty())
        viewModel.goHeavier(KG.mainBox)
        assertEquals(62_500L to 5, viewModel.numbers)
        viewModel.log()
        assertEquals(listOf("logSet workout bench 1 62500 5"), workouts.writes)
    }

    @Test
    fun `the step buttons hide the hint and bring it back`() = test {
        show(earned("bench"))
        val viewModel = opened()

        viewModel.heavier(KG.mainBox)
        assertNull(viewModel.shown.heavierFrom)
        viewModel.lighter(KG.mainBox)
        assertEquals(Weight(60_000), viewModel.shown.heavierFrom)
    }

    @Test
    fun `typing another weight hides the hint and typing the same one doesn't`() = test {
        show(earned("bench"))
        val viewModel = opened()

        viewModel.type(PlanField.Weight, "60")
        assertEquals(Weight(60_000), viewModel.shown.heavierFrom)
        viewModel.type(PlanField.Weight, "70")
        assertNull(viewModel.shown.heavierFrom)
    }

    @Test
    fun `a warm-up doesn't get the hint or the heavier weight`() = test {
        val bench = earned("bench")
        show(bench)
        val viewModel = opened()

        viewModel.setWarmUp(true)
        assertNull(viewModel.shown.heavierFrom)
        viewModel.goHeavier(KG.mainBox)
        assertEquals(60_000L to 5, viewModel.numbers)
        viewModel.setWarmUp(false)
        assertEquals(Weight(60_000), viewModel.shown.heavierFrom)

        viewModel.goHeavier(KG.mainBox)
        viewModel.setWarmUp(true)
        viewModel.log()
        show(bench.copy(warmUps = listOf(set(1, 62_500, 5).copy(isWarmUp = true))))

        assertEquals(60_000L to 5, viewModel.numbers)
        assertEquals(Weight(60_000), viewModel.shown.heavierFrom)
    }

    @Test
    fun `the hint goes after set one and is back after its undo`() = test {
        val bench = earned("bench")
        show(bench)
        val viewModel = opened()

        show(bench.logged(set(1, 60_000, 5)))
        assertNull(viewModel.shown.heavierFrom)
        viewModel.goHeavier(KG.mainBox)
        assertEquals(60_000L, viewModel.numbers.first)

        show(bench)
        assertEquals(Weight(60_000), viewModel.shown.heavierFrom)
    }

    @Test
    fun `each exercise has its own hint`() = test {
        show(earned("bench"), earned("row", grams = 40_000))
        val viewModel = opened()

        viewModel.goHeavier(KG.mainBox)
        viewModel.select("row")

        assertEquals(Weight(40_000), viewModel.shown.heavierFrom)
        assertEquals(40_000L to 5, viewModel.numbers)
        viewModel.select("bench")
        assertNull(viewModel.shown.heavierFrom)
    }

    @Test
    fun `in pounds the hint goes to the next multiple of five`() = test {
        show(earned("bench"))
        val viewModel = opened()

        viewModel.goHeavier(LBS.mainBox)

        assertEquals("135", formatWeight(viewModel.numbers.first!!, LBS))
    }

    @Test
    fun `tapping the hint while another weight is being typed keeps that weight`() = test {
        show(earned("bench"))
        val viewModel = opened()

        viewModel.startTyping(KG.mainBox)
        viewModel.typed("70")
        viewModel.goHeavier(KG.mainBox)

        assertEquals(70_000L to 5, viewModel.numbers)
        // Typing has ended, so more text goes nowhere.
        viewModel.typed("80")
        assertEquals(70_000L to 5, viewModel.numbers)
    }

    @Test
    fun `tapping the hint while last time's weight is being typed steps up from it`() = test {
        show(earned("bench"))
        val viewModel = opened()

        viewModel.startTyping(KG.mainBox)
        viewModel.typed("60")
        viewModel.goHeavier(KG.mainBox)

        assertEquals(62_500L to 5, viewModel.numbers)
        viewModel.typed("80")
        assertEquals(62_500L to 5, viewModel.numbers)
    }

    @Test
    fun `in pounds typing last time's shown weight brings the hint back`() = test {
        show(earned("bench"))
        val viewModel = opened()
        viewModel.goHeavier(LBS.mainBox)

        viewModel.startTyping(LBS.mainBox)
        viewModel.typed("132.3")
        assertEquals(Weight(60_000), viewModel.shown.heavierFrom)
        viewModel.commitTyped()

        assertEquals(Weight(60_000), viewModel.shown.heavierFrom)
        assertEquals(60_000L to 5, viewModel.numbers)
        viewModel.log()
        assertEquals(listOf("logSet workout bench 1 60000 5"), workouts.writes)
    }

    @Test
    fun `in pounds stepping down to last time's shown weight brings the hint back`() = test {
        show(earned("bench", grams = 97_500), earned("row", grams = 220_000))
        val viewModel = opened()

        listOf("bench" to 97_500L, "row" to 220_000L).forEach { (id, grams) ->
            viewModel.select(id)
            viewModel.goHeavier(LBS.mainBox)
            viewModel.lighter(LBS.mainBox)

            assertEquals(grams, viewModel.numbers.first)
            assertEquals(Weight(grams), viewModel.shown.heavierFrom)
        }
        viewModel.log()
        assertEquals(listOf("logSet workout row 1 220000 5"), workouts.writes)
    }

    @Test
    fun `last time's weight typed with the warm-up switch on keeps its grams`() = test {
        show(earned("bench"))
        val viewModel = opened()
        viewModel.goHeavier(LBS.mainBox)
        viewModel.setWarmUp(true)

        viewModel.startTyping(LBS.mainBox)
        viewModel.typed("132.3")
        viewModel.commitTyped()
        assertEquals(60_000L, viewModel.numbers.first)
        assertNull(viewModel.shown.heavierFrom)

        viewModel.setWarmUp(false)
        assertEquals(Weight(60_000), viewModel.shown.heavierFrom)
    }

    @Test
    fun `a body-weight exercise has the hint only with added weight`() = test {
        show(
            earned("dip", grams = 10_000, share = 100),
            earned("pullup", grams = 0, share = 100),
            bodyWeight = 70_000
        )
        val viewModel = opened()

        assertEquals(Weight(10_000), viewModel.shown.heavierFrom)
        viewModel.select("pullup")
        assertNull(viewModel.shown.heavierFrom)
    }

    @Test
    fun `without last time's plan there is no hint`() = test {
        show(earned("bench").copy(lastTimePlan = null))
        val viewModel = opened()

        assertNull(viewModel.shown.heavierFrom)
    }

    @Test
    fun `a last time that used body weight otherwise reads as logged, its weight blank`() = test {
        val changed = earned("bench").copy(sharePercent = 50)
        show(changed, bodyWeight = 70_000)
        val viewModel = opened()

        assertEquals(null to 5, viewModel.numbers)
        assertNull(viewModel.shown.heavierFrom)
        assertEquals(0, viewModel.shown.rows.first().lastTime?.sharePercent)
    }

    @Test
    fun `today's set from before body weight use changed isn't carried on`() = test {
        show(fly.copy(sharePercent = 50).logged(set(1, 40_000, 10)), bodyWeight = 70_000)

        assertNull(opened().numbers.first)
    }

    @Test
    fun `a changed weight goes when body weight use changes, the reps stay`() = test {
        show(bench)
        val viewModel = opened()
        viewModel.heavier(KG.mainBox)
        viewModel.adjust(FewerReps)
        val typed = viewModel.numbers

        show(bench.copy(sharePercent = 50), bodyWeight = 70_000)

        assertEquals(null to typed.second, viewModel.numbers)
        viewModel.adjust(FewerReps)
        assertNull(viewModel.numbers.first)

        show(bench.copy(sharePercent = 100), bodyWeight = 70_000)
        viewModel.heavier(KG.mainBox)
        val added = viewModel.numbers.first
        show(bench.copy(sharePercent = 65), bodyWeight = 70_000)

        assertEquals(added, viewModel.numbers.first)
    }

    @Test
    fun `a weight being typed goes too when body weight use changes under it`() = test {
        show(bench)
        val viewModel = opened()
        viewModel.startTyping(KG.mainBox)
        viewModel.typed("62.5")

        show(bench.copy(sharePercent = 50), bodyWeight = 70_000)

        assertNull(viewModel.numbers.first)
        viewModel.commitTyped()
        assertNull(viewModel.numbers.first)
    }

    /** 20 kg and 45 lb. */
    private val both = Weight(40_412, 20_412)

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

    @Test
    fun `an exercise's own unit is shown, and goes to the panel of its set`() = test {
        show(bench.logged(set(1, 60_000, 10)).copy(unit = LBS))
        val viewModel = opened()

        assertEquals(LBS, viewModel.shown.unit)
        viewModel.openCorrection("set1")
        assertEquals(LBS, viewModel.state.correction!!.unit)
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

        assertEquals(listOf("logSet workout bench 1 0 10"), workouts.writes)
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
        assertEquals(listOf("logSet workout bench 1 0 10"), workouts.writes)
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

        assertEquals(listOf("logSet workout bench 1 0 10"), workouts.writes)
    }

    @Test
    fun `changed parts are not logged once body weight use changes`() = test {
        show(mixed())
        val viewModel = opened()
        viewModel.heavier(lbBox)

        show(mixed().copy(sharePercent = 50), bodyWeight = 70_000)
        viewModel.log()

        assertEquals(listOf("logSet workout bench 1 0 10"), workouts.writes)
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
}
