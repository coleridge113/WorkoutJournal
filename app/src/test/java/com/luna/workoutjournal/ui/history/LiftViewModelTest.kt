package com.luna.workoutjournal.ui.history

import com.luna.workoutjournal.data.FakeResultRepository
import com.luna.workoutjournal.domain.LiftHistory
import com.luna.workoutjournal.domain.LiftHistorySet
import com.luna.workoutjournal.domain.LiftSession
import com.luna.workoutjournal.domain.Today
import com.luna.workoutjournal.domain.Weight
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
class LiftViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val results = FakeResultRepository()
    private val date = LocalDate.parse("2026-12-28")

    private fun lift(reps: Int) = LiftHistory(
        "Bench press",
        listOf(
            LiftSession("w", date, "Push day", listOf(LiftHistorySet(Weight(75_000), reps, 0, 0)))
        )
    )

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.viewModel(): LiftViewModel {
        val viewModel = LiftViewModel("bench", results, Today { date })
        backgroundScope.launch(dispatcher) { viewModel.uiState.toList(mutableListOf()) }
        return viewModel
    }

    @Test
    fun `loading until the lift is read`() = runTest {
        val state = viewModel().uiState.value

        assertNull(state.lift)
        assertFalse(state.failed)
        assertFalse(state.gone)
    }

    @Test
    fun `the lift read is shown with today's date`() = runTest {
        val viewModel = viewModel()

        results.liftHistory.emit(lift(5))

        assertEquals(lift(5), viewModel.uiState.value.lift)
        assertEquals(date, viewModel.uiState.value.today)
    }

    @Test
    fun `a failed read can be tried again`() = runTest {
        results.liftFailing = true
        val viewModel = viewModel()
        assertTrue(viewModel.uiState.value.failed)

        results.liftFailing = false
        results.liftHistory.emit(lift(5))
        viewModel.retry()

        assertFalse(viewModel.uiState.value.failed)
        assertEquals(lift(5), viewModel.uiState.value.lift)
    }

    @Test
    fun `a lift that is gone keeps what was last read`() = runTest {
        val viewModel = viewModel()
        results.liftHistory.emit(lift(5))

        results.liftHistory.emit(null)

        assertTrue(viewModel.uiState.value.gone)
        assertEquals(lift(5), viewModel.uiState.value.lift)
    }

    @Test
    fun `a new read replaces the lift`() = runTest {
        val viewModel = viewModel()
        results.liftHistory.emit(lift(5))

        results.liftHistory.emit(lift(8))

        assertEquals(lift(8), viewModel.uiState.value.lift)
        assertFalse(viewModel.uiState.value.gone)
    }
}
