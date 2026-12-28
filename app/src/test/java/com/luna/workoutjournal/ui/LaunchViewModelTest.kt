package com.luna.workoutjournal.ui

import androidx.lifecycle.viewModelScope
import com.luna.workoutjournal.data.AppSettings
import com.luna.workoutjournal.data.FakePlaylistRepository
import com.luna.workoutjournal.data.FakeResultRepository
import com.luna.workoutjournal.data.FakeSettingsRepository
import com.luna.workoutjournal.data.FakeWorkoutRepository
import com.luna.workoutjournal.data.SettingsRepository
import com.luna.workoutjournal.data.WorkoutRepository
import com.luna.workoutjournal.data.cloud.FakeAccountService
import com.luna.workoutjournal.data.cloud.FakeSyncMemory
import com.luna.workoutjournal.domain.OpenWorkout
import com.luna.workoutjournal.domain.Today
import com.luna.workoutjournal.domain.WeightUnit
import com.luna.workoutjournal.ui.home.HomeSource
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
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
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LaunchViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val workouts = FakeWorkoutRepository()
    private val open =
        OpenWorkout("old", "Pull day", LocalDate.of(2026, 12, 25), 0, setCount = 3)

    private val playlists = FakePlaylistRepository()
    private val results = FakeResultRepository()
    private val settings = FakeSettingsRepository()
    private val inKg = AppSettings(WeightUnit.KG, 90, null)
    private val inLbs = inKg.copy(unit = WeightUnit.LBS)
    private val accounts = FakeAccountService().apply { add("ana") }

    // Chosen already, as on every launch but the first.
    private val memory = FakeSyncMemory().apply { launchChoiceMade = true }

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        settings.saved.tryEmit(inKg)
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun test(body: suspend TestScope.() -> Unit) = runTest(dispatcher) { body() }

    private fun TestScope.launching(
        repository: WorkoutRepository = workouts,
        saved: SettingsRepository = settings
    ) = LaunchViewModel(
        repository,
        HomeSource(
            playlists,
            repository,
            results,
            Today { LocalDate.of(2026, 12, 27) },
            backgroundScope
        ),
        saved,
        accounts,
        memory
    )

    private fun TestScope.launchingWith(unitRead: Flow<AppSettings>) = launching(
        saved = object : SettingsRepository by settings {
            override val settings = unitRead
        }
    )

    private fun ready(
        openWorkoutId: String?,
        unit: WeightUnit? = WeightUnit.KG,
        askSignIn: Boolean = false
    ) = LaunchUiState.Ready(openWorkoutId, unit, askSignIn)

    private fun TestScope.reading(openWorkout: Flow<OpenWorkout?>) = launching(
        object : WorkoutRepository by workouts {
            override val openWorkout = openWorkout
        }
    )

    /** Everything Home shows, but for the unfinished workout. */
    private suspend fun loadHome() {
        playlists.show()
        results.firstDate.emit(null)
        results.monthWorkouts.emit(emptyList())
    }

    @Test
    fun `waits for the saved data`() = test {
        val viewModel = launching()
        runCurrent()

        assertEquals(LaunchUiState.Loading, viewModel.uiState.value)
    }

    @Test
    fun `opens the unfinished workout`() = test {
        workouts.openWorkout.emit(open)
        val viewModel = launching()
        runCurrent()

        assertEquals(ready("old"), viewModel.uiState.value)
    }

    @Test
    fun `with none unfinished opens Home`() = test {
        workouts.openWorkout.emit(null)
        loadHome()
        val viewModel = launching()
        runCurrent()

        assertEquals(ready(null), viewModel.uiState.value)
    }

    @Test
    fun `waits for the card and the month`() = test {
        workouts.openWorkout.emit(null)
        val viewModel = launching()
        results.monthWorkouts.emit(emptyList())
        runCurrent()
        assertEquals(LaunchUiState.Loading, viewModel.uiState.value)

        playlists.show()
        results.firstDate.emit(null)
        runCurrent()
        assertEquals(ready(null), viewModel.uiState.value)
    }

    @Test
    fun `a failed month doesn't hold the splash`() = test {
        results.monthFailing = true
        workouts.openWorkout.emit(null)
        playlists.show()
        results.firstDate.emit(null)
        val viewModel = launching()
        runCurrent()

        assertEquals(ready(null), viewModel.uiState.value)
    }

    @Test
    fun `Home's data hanging holds the splash for 3 seconds`() = test {
        workouts.openWorkout.emit(null)
        val viewModel = launching()
        advanceTimeBy(2_999)
        assertEquals(LaunchUiState.Loading, viewModel.uiState.value)

        advanceTimeBy(2)
        assertEquals(ready(null), viewModel.uiState.value)
    }

    @Test
    fun `a failed load opens Home`() = test {
        results.monthFailing = true
        val viewModel = reading(flow { throw IllegalStateException("The file is broken") })
        runCurrent()

        assertEquals(ready(null), viewModel.uiState.value)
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

        assertEquals(ready("old"), viewModel.uiState.value)
    }

    @Test
    fun `slower data opens Home and stays there`() = test {
        val viewModel = launching()
        advanceTimeBy(2_999)
        assertEquals(LaunchUiState.Loading, viewModel.uiState.value)

        advanceTimeBy(2)
        assertEquals(ready(null), viewModel.uiState.value)

        workouts.openWorkout.emit(open)
        runCurrent()
        assertEquals(ready(null), viewModel.uiState.value)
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

        assertEquals(ready(null), viewModel.uiState.value)
    }

    @Test
    fun `waits for the unit`() = test {
        workouts.openWorkout.emit(null)
        loadHome()
        val unit = MutableSharedFlow<AppSettings>()
        val viewModel = launchingWith(unit)
        runCurrent()
        assertEquals(LaunchUiState.Loading, viewModel.uiState.value)

        unit.emit(inLbs)
        runCurrent()
        assertEquals(ready(null, WeightUnit.LBS), viewModel.uiState.value)
    }

    @Test
    fun `waits for the unit with a workout unfinished too`() = test {
        workouts.openWorkout.emit(open)
        val unit = MutableSharedFlow<AppSettings>()
        val viewModel = launchingWith(unit)
        runCurrent()
        assertEquals(LaunchUiState.Loading, viewModel.uiState.value)

        unit.emit(inLbs)
        runCurrent()
        assertEquals(ready("old", WeightUnit.LBS), viewModel.uiState.value)
    }

    @Test
    fun `a change of unit arrives later, and the workout opened stays`() = test {
        workouts.openWorkout.emit(open)
        val viewModel = launching()
        runCurrent()

        workouts.openWorkout.emit(null)
        settings.setUnit(WeightUnit.LBS)
        runCurrent()

        assertEquals(ready("old", WeightUnit.LBS), viewModel.uiState.value)
    }

    @Test
    fun `a failed read of the unit opens without one, at once`() = test {
        workouts.openWorkout.emit(open)
        val viewModel = launchingWith(flow { throw IllegalStateException("The file is broken") })
        runCurrent()

        assertEquals(ready("old", null), viewModel.uiState.value)
    }

    @Test
    fun `failed reads of the unit wait longer each time, then stop`() = test {
        workouts.openWorkout.emit(open)
        var reads = 0
        launchingWith(
            flow {
                reads++
                throw IllegalStateException("The file is broken")
            }
        )
        runCurrent()
        assertEquals(1, reads)

        // 1, 2, 4, 8 and 16 seconds apart.
        listOf(1_000L, 2_000L, 4_000L, 8_000L, 16_000L).forEachIndexed { index, wait ->
            advanceTimeBy(wait)
            assertEquals(index + 1, reads)
            runCurrent()
            assertEquals(index + 2, reads)
        }

        advanceTimeBy(600_000)
        assertEquals(6, reads)
    }

    @Test
    fun `a read that works starts the retries over`() = test {
        workouts.openWorkout.emit(open)
        var reads = 0
        val viewModel = launchingWith(
            flow {
                // Only the fifth read answers.
                if (++reads == 5) emit(inLbs)
                throw IllegalStateException("The disk is busy")
            }
        )
        advanceTimeBy(600_000)

        // Four retries to the answer, then five more.
        assertEquals(10, reads)
        assertEquals(ready("old", WeightUnit.LBS), viewModel.uiState.value)
    }

    @Test
    fun `the last unit shows until one is read`() {
        assertEquals(WeightUnit.LBS, LaunchUiState.Loading.unitOr(WeightUnit.LBS))
        assertEquals(WeightUnit.LBS, ready(null, null).unitOr(WeightUnit.LBS))
        assertEquals(WeightUnit.KG, ready(null, WeightUnit.KG).unitOr(WeightUnit.LBS))
    }

    @Test
    fun `a failed read of the unit is tried again`() = test {
        workouts.openWorkout.emit(open)
        var reads = 0
        val viewModel = launchingWith(
            flow {
                if (reads++ == 0) throw IllegalStateException("The disk is busy")
                emit(inLbs)
            }
        )
        runCurrent()
        assertEquals(ready("old", null), viewModel.uiState.value)

        advanceTimeBy(1_001)
        assertEquals(ready("old", WeightUnit.LBS), viewModel.uiState.value)
    }

    @Test
    fun `a failure after lbs was read stays in lbs`() = test {
        workouts.openWorkout.emit(open)
        var reads = 0
        val viewModel = launchingWith(
            flow {
                if (reads++ == 0) emit(inLbs)
                throw IllegalStateException("The disk is busy")
            }
        )
        runCurrent()
        assertEquals(ready("old", WeightUnit.LBS), viewModel.uiState.value)

        advanceTimeBy(2_001)
        assertEquals(ready("old", WeightUnit.LBS), viewModel.uiState.value)

        viewModel.viewModelScope.cancel()
        val readsWhenGone = reads
        advanceTimeBy(5_000)
        assertEquals(readsWhenGone, reads)
    }

    @Test
    fun `a unit that never arrives holds the splash for 3 seconds`() = test {
        workouts.openWorkout.emit(open)
        val viewModel = launchingWith(MutableSharedFlow())
        advanceTimeBy(2_999)
        assertEquals(LaunchUiState.Loading, viewModel.uiState.value)

        advanceTimeBy(2)
        assertEquals(ready("old", null), viewModel.uiState.value)
    }

    @Test
    fun `a late unit still arrives`() = test {
        workouts.openWorkout.emit(open)
        val viewModel = launchingWith(
            flow {
                delay(10_000)
                emit(inLbs)
            }
        )
        advanceTimeBy(3_001)
        assertEquals(ready("old", null), viewModel.uiState.value)

        advanceTimeBy(7_000)
        assertEquals(ready("old", WeightUnit.LBS), viewModel.uiState.value)
    }

    /** A launch with the saved data read. */
    private suspend fun TestScope.launched(openWorkout: OpenWorkout? = null): LaunchViewModel {
        workouts.openWorkout.emit(openWorkout)
        loadHome()
        return launching().also { runCurrent() }
    }

    @Test
    fun `the first launch asks to sign in`() = test {
        memory.launchChoiceMade = false

        assertEquals(ready(null, askSignIn = true), launched().uiState.value)
    }

    @Test
    fun `a choice made isn't asked again`() = test {
        assertEquals(ready(null), launched().uiState.value)
    }

    @Test
    fun `an account signed in isn't asked`() = test {
        memory.launchChoiceMade = false
        accounts.signIn("ana@example.com", "password-ana")

        assertEquals(ready(null), launched().uiState.value)
    }

    @Test
    fun `an unfinished workout opens, and the choice waits`() = test {
        memory.launchChoiceMade = false

        assertEquals(ready("old"), launched(open).uiState.value)
        assertFalse(memory.launchChoiceMade)
    }

    @Test
    fun `a workout that couldn't be read doesn't ask`() = test {
        memory.launchChoiceMade = false
        val viewModel = reading(flow { throw IllegalStateException("The file is broken") })
        loadHome()
        runCurrent()

        assertEquals(ready(null), viewModel.uiState.value)
    }

    @Test
    fun `once the choice is made the app shows`() = test {
        memory.launchChoiceMade = false
        val viewModel = launched()

        viewModel.signInAnswered()
        runCurrent()

        assertEquals(ready(null), viewModel.uiState.value)
    }
}
