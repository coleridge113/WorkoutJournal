package com.luna.workoutjournal.ui.workout

import com.luna.workoutjournal.data.FakeExerciseRepository
import com.luna.workoutjournal.data.FakeWorkoutRepository
import com.luna.workoutjournal.data.WorkoutRepository
import com.luna.workoutjournal.domain.Plan
import com.luna.workoutjournal.domain.SetValues
import com.luna.workoutjournal.domain.Weight
import com.luna.workoutjournal.domain.WeightBox
import com.luna.workoutjournal.domain.WeightUnit
import com.luna.workoutjournal.domain.WeightUnit.KG
import com.luna.workoutjournal.domain.WorkoutDetail
import com.luna.workoutjournal.domain.WorkoutExercise
import com.luna.workoutjournal.domain.WorkoutSet
import com.luna.workoutjournal.ui.playlists.PlanField
import com.luna.workoutjournal.ui.workout.SetChange
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before

/** A workout view model over fakes, for the tests of the workout page. */
@OptIn(ExperimentalCoroutinesApi::class)
abstract class WorkoutViewModelFixture {
    protected val kgBox = WeightBox(WeightUnit.KG, WeightUnit.KG, null)
    protected val lbBox = WeightBox(WeightUnit.LBS, WeightUnit.KG, null)
    protected val bothParts = listOf(
        SetChange.TypedWeight("20", kgBox),
        SetChange.Mix,
        SetChange.TypedWeight("45", lbBox),
        SetChange.Heavier(lbBox),
        SetChange.Heavier(kgBox)
    )

    protected val dispatcher = UnconfinedTestDispatcher()
    protected var clock = 0L
    protected val workouts = FakeWorkoutRepository()
    protected val exercises = FakeExerciseRepository()
    protected val queue = WorkoutQueue(CoroutineScope(dispatcher))
    protected val alarm = FakeRestAlarm()

    /** Added to the test's time to make the time since the phone started. */
    protected var away = 0L
    protected val memory = FakeRestMemory()
    protected val rest = newRest()

    protected fun newRest() = RestTimer(alarm, memory, { clock }) {
        dispatcher.scheduler.currentTime + away
    }

    protected val bench = exercise(
        "bench",
        lastTime = listOf(SetValues(1, Weight(60_000), 10, 0), SetValues(2, Weight(60_000), 8, 0))
    )
    protected val fly = exercise("fly", plan = Plan(sets = 2, reps = 12, weightGrams = 15_000))
    protected val dip = exercise("dip", share = 100, plan = Plan(sets = 2, reps = 8))

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    protected fun test(body: suspend TestScope.() -> Unit) = runTest(dispatcher) { body() }

    protected fun exercise(
        id: String,
        share: Int? = 0,
        plan: Plan = Plan(),
        lastTime: List<SetValues> = emptyList(),
        sets: List<WorkoutSet> = emptyList()
    ) = WorkoutExercise(id, id, share, plan, 90, sets, lastTime)

    protected fun set(number: Int, grams: Long, reps: Int, sequence: Int = number) =
        WorkoutSet("set$sequence", number, Weight(grams), reps, 0, 0, 0, sequence)

    protected fun WorkoutExercise.logged(vararg sets: WorkoutSet) = copy(sets = sets.toList())

    protected fun detail(vararg exercises: WorkoutExercise, bodyWeight: Long? = null) =
        WorkoutDetail(
            "workout",
            "Push day",
            LocalDate.of(2026, 12, 26),
            lastActivity = 0,
            bodyWeight,
            emptyList(),
            exercises.toList()
        )

    protected suspend fun show(vararg exercises: WorkoutExercise, bodyWeight: Long? = null) =
        workouts.detail.emit(detail(*exercises, bodyWeight = bodyWeight))

    protected fun TestScope.opened(from: WorkoutRepository = workouts): WorkoutViewModel {
        val viewModel = WorkoutViewModel("workout", from, exercises, queue, rest) { clock }
        backgroundScope.launch(dispatcher) { viewModel.uiState.collect {} }
        return viewModel
    }

    protected val WorkoutViewModel.state get() = uiState.value

    protected val WorkoutViewModel.page get() = state.page!!

    protected val WorkoutViewModel.shown get() = page.exercise

    protected fun warmUp(number: Int, grams: Long = 20_000, sequence: Int = number) =
        WorkoutSet("warm$sequence", number, Weight(grams), 10, 0, 0, 0, sequence, isWarmUp = true)

    protected fun WorkoutExercise.warmedUp(vararg sets: WorkoutSet) = copy(warmUps = sets.toList())

    protected fun WorkoutViewModel.type(field: PlanField, text: String) {
        if (field == PlanField.Weight) startTyping(KG.mainBox) else startTypingReps()
        typed(text)
        commitTyped()
    }
}
