package com.luna.workoutjournal.ui.past

import com.luna.workoutjournal.data.FakePlaylistRepository
import com.luna.workoutjournal.data.FakeResultRepository
import com.luna.workoutjournal.domain.DayWorkout
import com.luna.workoutjournal.domain.HeatLevel
import com.luna.workoutjournal.domain.PlaylistWorkout
import com.luna.workoutjournal.domain.Today
import java.time.LocalDate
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
import org.junit.Before
import org.junit.Test

private val DAY = LocalDate.parse("2026-12-20")

@OptIn(ExperimentalCoroutinesApi::class)
class ChoosePlaylistViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val playlists = FakePlaylistRepository()
    private val results = FakeResultRepository()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun test(body: suspend TestScope.() -> Unit) = runTest(dispatcher) { body() }

    private fun TestScope.opened(): ChoosePlaylistViewModel {
        val today = Today { LocalDate.parse("2026-12-28") }
        val viewModel = ChoosePlaylistViewModel(DAY.toEpochDay(), playlists, results, today)
        backgroundScope.launch(dispatcher) { viewModel.uiState.collect {} }
        return viewModel
    }

    private val ChoosePlaylistViewModel.rows
        get() = (uiState.value.content as ChooseContent.Playlists).rows

    private fun done(name: String, day: LocalDate) = PlaylistWorkout(
        "id of $name",
        DayWorkout("$name $day", day, name, 1, HeatLevel.THREE)
    )

    private fun history(vararg workouts: PlaylistWorkout) {
        results.historyWorkouts.tryEmit(workouts.toList())
    }

    @Test
    fun `playlists keep their order, and ones without exercises are left out`() = test {
        playlists.showCounts("Push day" to 3, "Empty" to 0, "Arms" to 2)
        history()

        assertEquals(listOf("Push day", "Arms"), opened().rows.map { it.name })
    }

    @Test
    fun `last done is before the day only`() = test {
        playlists.showCounts("Push day" to 3, "Arms" to 2)
        history(
            done("Push day", DAY.plusDays(1)),
            done("Arms", DAY),
            done("Push day", DAY.minusDays(3)),
            done("Push day", DAY.minusDays(8))
        )

        assertEquals(
            listOf(
                ChoosePlaylist("id of Push day", "Push day", DAY.minusDays(3)),
                ChoosePlaylist("id of Arms", "Arms", null)
            ),
            opened().rows
        )
    }

    @Test
    fun `with none that has exercises, it says so`() = test {
        playlists.showCounts("Empty" to 0)
        history()

        assertEquals(ChooseContent.None, opened().uiState.value.content)
    }

    @Test
    fun `a failed load says so and can be tried again`() = test {
        playlists.showCounts("Arms" to 2)
        results.historyFailing = true
        val viewModel = opened()

        assertEquals(ChooseContent.Failed, viewModel.uiState.value.content)

        results.historyFailing = false
        history()
        viewModel.retry()

        assertEquals(listOf("Arms"), viewModel.rows.map { it.name })
    }

    @Test
    fun `the page knows its day and today`() = test {
        val state = opened().uiState.value

        assertEquals(DAY, state.date)
        assertEquals(LocalDate.parse("2026-12-28"), state.today)
        assertEquals(ChooseContent.Loading, state.content)
    }
}
