package com.luna.workoutjournal.ui

import com.luna.workoutjournal.data.FakeWorkoutRepository
import com.luna.workoutjournal.data.WorkoutRepository
import com.luna.workoutjournal.domain.OpenWorkout
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LaunchViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val workouts = FakeWorkoutRepository()
    private val open =
        OpenWorkout("old", "Pull day", LocalDate.of(2026, 12, 25), 0, setCount = 3)

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun test(body: suspend TestScope.() -> Unit) = runTest(dispatcher) { body() }

    private fun reading(openWorkout: Flow<OpenWorkout?>) = LaunchViewModel(
        object : WorkoutRepository by workouts {
            override val openWorkout = openWorkout
        }
    )

    @Test
    fun `waits for the saved data`() = test {
        val viewModel = LaunchViewModel(workouts)
        runCurrent()

        assertEquals(LaunchUiState.Loading, viewModel.uiState.value)
    }

    @Test
    fun `opens the unfinished workout`() = test {
        workouts.openWorkout.emit(open)
        val viewModel = LaunchViewModel(workouts)
        runCurrent()

        assertEquals(LaunchUiState.Ready("old"), viewModel.uiState.value)
    }

    @Test
    fun `with none unfinished opens Home`() = test {
        workouts.openWorkout.emit(null)
        val viewModel = LaunchViewModel(workouts)
        runCurrent()

        assertEquals(LaunchUiState.Ready(null), viewModel.uiState.value)
    }

    @Test
    fun `a failed load opens Home`() = test {
        val viewModel = reading(flow { throw IllegalStateException("The file is broken") })
        runCurrent()

        assertEquals(LaunchUiState.Ready(null), viewModel.uiState.value)
    }

    @Test
    fun `data within 2 seconds of the splash's end still counts`() = test {
        val viewModel = reading(
            flow {
                delay(2_999)
                emit(open)
            }
        )
        advanceTimeBy(3_000)

        assertEquals(LaunchUiState.Ready("old"), viewModel.uiState.value)
    }

    @Test
    fun `slower data opens Home and stays there`() = test {
        val viewModel = LaunchViewModel(workouts)
        advanceTimeBy(2_999)
        assertEquals(LaunchUiState.Loading, viewModel.uiState.value)

        advanceTimeBy(2)
        assertEquals(LaunchUiState.Ready(null), viewModel.uiState.value)

        workouts.openWorkout.emit(open)
        runCurrent()
        assertEquals(LaunchUiState.Ready(null), viewModel.uiState.value)
    }

    @Test
    fun `a read that can't be stopped doesn't hold the splash`() = test {
        val viewModel = reading(
            flow {
                withContext(NonCancellable) { delay(60_000) }
                emit(open)
            }
        )
        advanceTimeBy(3_001)

        assertEquals(LaunchUiState.Ready(null), viewModel.uiState.value)
    }
}
