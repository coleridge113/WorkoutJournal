package com.luna.workoutjournal.ui.workout

import com.luna.workoutjournal.data.FakeWorkoutRepository
import com.luna.workoutjournal.domain.Goal
import com.luna.workoutjournal.domain.Plan
import com.luna.workoutjournal.domain.SetValues
import com.luna.workoutjournal.domain.WorkoutDetail
import com.luna.workoutjournal.domain.WorkoutExercise
import com.luna.workoutjournal.domain.WorkoutSet
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WorkoutViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val workouts = FakeWorkoutRepository()
    private val queue = WorkoutQueue(CoroutineScope(dispatcher))

    private val bench = exercise(
        "bench",
        lastTime = listOf(SetValues(1, 60_000, 10), SetValues(2, 60_000, 8))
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
        WorkoutSet("set$sequence", number, grams, reps, 0, 0, 0, sequence)

    private fun WorkoutExercise.logged(vararg sets: WorkoutSet) = copy(sets = sets.toList())

    private fun detail(vararg exercises: WorkoutExercise, bodyWeight: Long? = null) = WorkoutDetail(
        "workout",
        "Push day",
        LocalDate.of(2026, 12, 26),
        bodyWeight,
        emptyList(),
        exercises.toList()
    )

    private suspend fun show(vararg exercises: WorkoutExercise, bodyWeight: Long? = null) =
        workouts.detail.emit(detail(*exercises, bodyWeight = bodyWeight))

    private fun TestScope.opened(): WorkoutViewModel {
        val viewModel = WorkoutViewModel("workout", workouts, queue)
        backgroundScope.launch(dispatcher) { viewModel.uiState.collect {} }
        return viewModel
    }

    private val WorkoutViewModel.state get() = uiState.value

    private val WorkoutViewModel.page get() = state.page!!

    private val WorkoutViewModel.shown get() = page.exercise

    private val WorkoutViewModel.numbers get() = shown.weightGrams to shown.reps

    private val logButton = MainButton.Log(1, enabled = true)

    private fun WorkoutViewModel.type(field: SetField, text: String) {
        startTyping(field)
        typed(text)
        commitTyped()
    }

    @Test
    fun `nothing shows and nothing closes before the workout has loaded`() = test {
        val viewModel = opened()

        assertNull(viewModel.state.page)
        assertFalse(viewModel.state.close)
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
        viewModel.heavier()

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

        viewModel.type(SetField.Weight, "5000")
        viewModel.type(SetField.Reps, "500")
        assertEquals(1_000_000L to 100, viewModel.numbers)

        viewModel.heavier()
        viewModel.moreReps()
        assertEquals(1_000_000L to 100, viewModel.numbers)

        viewModel.type(SetField.Weight, "0")
        viewModel.type(SetField.Reps, "0")
        viewModel.lighter()
        viewModel.fewerReps()
        assertEquals(0L to 1, viewModel.numbers)
    }

    @Test
    fun `a number still being typed is what gets logged`() = test {
        show(bench)
        val viewModel = opened()
        viewModel.startTyping(SetField.Weight)
        viewModel.typed("70")

        viewModel.log()

        assertEquals(listOf("logSet workout bench 1 70000 10"), workouts.writes)
    }

    @Test
    fun `typing into a blank box enables the log button before Done`() = test {
        show(fly.copy(plan = Plan()))
        val viewModel = opened()

        viewModel.startTyping(SetField.Weight)
        viewModel.typed("60")

        assertEquals(logButton, viewModel.shown.button)
    }

    @Test
    fun `blank weight or reps cannot be logged`() = test {
        show(exercise("row", plan = Plan(reps = null)))
        val viewModel = opened()
        assertEquals(null to null, viewModel.numbers)
        assertEquals(MainButton.Log(1, enabled = false), viewModel.shown.button)

        viewModel.heavier()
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

        assertEquals(MainButton.Log(1, enabled = false), viewModel.shown.button)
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
                SetRow(1, SetValues(1, 60_000, 10), first, isNext = false),
                SetRow(2, SetValues(2, 60_000, 8), null, isNext = true),
                SetRow(3, null, null, isNext = false)
            ),
            viewModel.shown.rows
        )
        assertEquals(listOf(1), viewModel.page.tabs.map { it.loggedSets })
    }
}
