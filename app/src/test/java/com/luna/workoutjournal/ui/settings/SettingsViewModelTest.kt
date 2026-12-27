package com.luna.workoutjournal.ui.settings

import com.luna.workoutjournal.data.AppSettings
import com.luna.workoutjournal.data.FakeSettingsRepository
import com.luna.workoutjournal.data.FakeWorkoutRepository
import com.luna.workoutjournal.domain.WeightUnit
import com.luna.workoutjournal.ui.workout.BodyWeightQuestion
import com.luna.workoutjournal.ui.workout.WorkoutQueue
import kotlinx.coroutines.CompletableDeferred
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val settings = FakeSettingsRepository()
    private val workouts = FakeWorkoutRepository()
    private val queue = WorkoutQueue(CoroutineScope(dispatcher))
    private val saved = AppSettings(WeightUnit.KG, 90, 70_000)

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun test(body: suspend TestScope.() -> Unit) = runTest(dispatcher) { body() }

    /** A ViewModel with the screen watching it. */
    private fun TestScope.watched(): SettingsViewModel {
        val viewModel = SettingsViewModel(settings, workouts, queue)
        backgroundScope.launch(dispatcher) { viewModel.uiState.collect {} }
        return viewModel
    }

    private suspend fun TestScope.opened(with: AppSettings = saved): SettingsViewModel {
        settings.saved.emit(with)
        return watched()
    }

    private val SettingsViewModel.page get() = uiState.value as SettingsUiState.Page

    private fun hold() {
        settings.gate = CompletableDeferred()
    }

    private fun release() {
        settings.gate?.complete(Unit)
    }

    @Test
    fun `loading, then filled`() = test {
        val viewModel = watched()
        assertEquals(SettingsUiState.Loading, viewModel.uiState.value)

        settings.saved.emit(saved)

        assertEquals(
            SettingsUiState.Page(WeightUnit.KG, bodyWeightGrams = 70_000, restSeconds = 90),
            viewModel.uiState.value
        )
    }

    @Test
    fun `a failed read can be tried again`() = test {
        settings.readFailing = true
        val viewModel = opened()
        assertEquals(SettingsUiState.Failed, viewModel.uiState.value)

        settings.readFailing = false
        viewModel.retry()

        assertEquals(90, viewModel.page.restSeconds)
    }

    @Test
    fun `the unit and the rest are saved`() = test {
        val viewModel = opened()

        viewModel.setUnit(WeightUnit.LBS)
        viewModel.longerRest()
        viewModel.shorterRest()

        assertEquals(
            listOf("setUnit LBS", "setDefaultRest 105", "setDefaultRest 90"),
            settings.writes
        )
        assertEquals(WeightUnit.LBS, viewModel.page.unit)
    }

    @Test
    fun `choosing what is chosen saves nothing`() = test {
        val viewModel = opened()

        viewModel.setUnit(WeightUnit.KG)

        assertTrue(settings.writes.isEmpty())
    }

    @Test
    fun `quick taps show at once and are saved in order`() = test {
        val viewModel = opened()
        hold()

        repeat(3) { viewModel.longerRest() }
        assertEquals(135, viewModel.page.restSeconds)

        release()
        assertEquals(
            listOf("setDefaultRest 105", "setDefaultRest 120", "setDefaultRest 135"),
            settings.writes
        )
        assertEquals(135, viewModel.page.restSeconds)
    }

    @Test
    fun `the rest stops at both ends`() = test {
        val viewModel = opened(saved.copy(defaultRestSeconds = 600))
        viewModel.longerRest()
        assertTrue(settings.writes.isEmpty())

        settings.saved.emit(saved.copy(defaultRestSeconds = 0))
        val other = watched()
        other.shorterRest()

        assertTrue(settings.writes.isEmpty())
        assertEquals(0, other.page.restSeconds)
    }

    @Test
    fun `a failed save returns to what is saved`() = test {
        val viewModel = opened()
        settings.failing = true
        hold()

        viewModel.setUnit(WeightUnit.LBS)
        viewModel.longerRest()
        assertEquals(WeightUnit.LBS, viewModel.page.unit)
        assertEquals(105, viewModel.page.restSeconds)
        release()

        assertEquals(WeightUnit.KG, viewModel.page.unit)
        assertEquals(90, viewModel.page.restSeconds)
        assertTrue(viewModel.page.saveFailed)

        settings.failing = false
        viewModel.longerRest()
        assertEquals(false, viewModel.page.saveFailed)
    }

    @Test
    fun `the body weight is asked for and cancelled`() = test {
        val viewModel = opened()

        viewModel.askBodyWeight()
        assertEquals(BodyWeightQuestion(70_000), viewModel.page.bodyWeight)
        viewModel.cancelBodyWeight()

        assertNull(viewModel.page.bodyWeight)
        assertTrue(workouts.writes.isEmpty())
    }

    @Test
    fun `the body weight is saved through the workouts, which counts it`() = test {
        val viewModel = opened()
        viewModel.askBodyWeight()
        workouts.gate = CompletableDeferred()

        viewModel.saveBodyWeight(72_000)
        assertEquals(true, viewModel.page.bodyWeight?.saving)
        viewModel.saveBodyWeight(73_000)
        workouts.gate?.complete(Unit)

        assertEquals(listOf("setBodyWeight 72000"), workouts.writes)
        assertNull(viewModel.page.bodyWeight)
    }

    @Test
    fun `a failed body weight keeps the question open`() = test {
        val viewModel = opened()
        viewModel.askBodyWeight()
        workouts.failing = true

        viewModel.saveBodyWeight(72_000)

        assertEquals(BodyWeightQuestion(70_000, failed = true), viewModel.page.bodyWeight)
    }

    @Test
    fun `a body weight out of range is refused`() = test {
        val viewModel = opened()
        viewModel.askBodyWeight()

        viewModel.saveBodyWeight(19_999)
        viewModel.saveBodyWeight(300_001)

        assertTrue(workouts.writes.isEmpty())
        assertEquals(BodyWeightQuestion(70_000), viewModel.page.bodyWeight)
    }
}
