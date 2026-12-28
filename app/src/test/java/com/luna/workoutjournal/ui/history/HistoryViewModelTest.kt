package com.luna.workoutjournal.ui.history

import com.luna.workoutjournal.data.FakePlaylistRepository
import com.luna.workoutjournal.data.FakeResultRepository
import com.luna.workoutjournal.domain.DayWorkout
import com.luna.workoutjournal.domain.HeatLevel
import com.luna.workoutjournal.domain.LiftTrend
import com.luna.workoutjournal.domain.PlaylistWorkout
import com.luna.workoutjournal.domain.Today
import java.time.LocalDate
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
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val playlists = FakePlaylistRepository()
    private val results = FakeResultRepository()
    private val date = LocalDate.parse("2026-12-27")

    private val bench = LiftTrend("bench", "Bench", false, listOf(60_000), false)

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun test(body: suspend TestScope.() -> Unit) = runTest(dispatcher) { body() }

    /** History with its screen watching. */
    private fun TestScope.history(): HistoryViewModel {
        val viewModel = HistoryViewModel(playlists, results, Today { date })
        backgroundScope.launch(dispatcher) { viewModel.uiState.collect {} }
        return viewModel
    }

    private fun HistoryViewModel.page() = uiState.value as HistoryUiState.Page

    private fun HistoryViewModel.shown() = page().workouts.map { it.id }

    /** A finished workout of the playlist that [FakePlaylistRepository.show] calls [name]. */
    private fun done(id: String, name: String) =
        PlaylistWorkout("id of $name", DayWorkout(id, date, name, 6_000_000, HeatLevel.THREE))

    private fun finished(vararg workouts: PlaylistWorkout) {
        results.historyWorkouts.tryEmit(workouts.toList())
        results.liftTrends.tryEmit(if (workouts.isEmpty()) emptyList() else listOf(bench))
    }

    @Test
    fun `loading until everything has been read`() = test {
        val viewModel = history()
        assertEquals(HistoryUiState.Loading, viewModel.uiState.value)

        playlists.show("Push day")
        results.historyWorkouts.tryEmit(emptyList())

        assertEquals(HistoryUiState.Loading, viewModel.uiState.value)
    }

    @Test
    fun `empty with nothing finished`() = test {
        val viewModel = history()

        playlists.show("Push day")
        finished()

        assertEquals(HistoryUiState.Empty, viewModel.uiState.value)
    }

    @Test
    fun `the page opens on all workouts`() = test {
        val viewModel = history()

        playlists.show("Push day")
        finished(done("b", "Push day"), done("a", "Push day"))

        val page = viewModel.page()
        assertEquals(HistoryView.WORKOUTS, page.view)
        assertNull(page.chosen)
        assertEquals(listOf("b", "a"), viewModel.shown())
        assertEquals(listOf(bench), page.lifts)
        assertEquals(date, page.today)
    }

    @Test
    fun `no filters with one playlist`() = test {
        val viewModel = history()

        playlists.show("Push day", "Pull day")
        finished(done("a", "Push day"))

        assertEquals(emptyList<PlaylistFilter>(), viewModel.page().filters)
    }

    @Test
    fun `a deleted playlist counts towards two but has no filter`() = test {
        val viewModel = history()

        playlists.show("Push day")
        finished(done("b", "Push day"), done("a", "Gone"))

        assertEquals(listOf("Push day"), viewModel.page().filters.map { it.name })
        assertEquals(listOf("b", "a"), viewModel.shown())
    }

    @Test
    fun `filters go A to Z ignoring capitals, for playlists with workouts`() = test {
        val viewModel = history()

        playlists.show("push", "Legs", "Arms", "Pull")
        finished(done("c", "push"), done("b", "Pull"), done("a", "Arms"))

        assertEquals(listOf("Arms", "Pull", "push"), viewModel.page().filters.map { it.name })
    }

    @Test
    fun `filtering shows one playlist, kept when switching views`() = test {
        val viewModel = history()
        playlists.show("Push day", "Pull day")
        finished(done("c", "Push day"), done("b", "Pull day"), done("a", "Push day"))

        viewModel.filter("id of Push day")
        viewModel.show(HistoryView.LIFTS)
        viewModel.show(HistoryView.WORKOUTS)

        assertEquals("id of Push day", viewModel.page().chosen)
        assertEquals(listOf("c", "a"), viewModel.shown())

        viewModel.filter(null)

        assertEquals(listOf("c", "b", "a"), viewModel.shown())
    }

    @Test
    fun `deleting the chosen playlist goes back to all`() = test {
        val viewModel = history()
        playlists.show("Push day", "Pull day")
        finished(done("b", "Push day"), done("a", "Pull day"))
        viewModel.filter("id of Push day")

        playlists.show("Pull day")

        assertNull(viewModel.page().chosen)
        assertEquals(listOf("b", "a"), viewModel.shown())
    }

    @Test
    fun `a finished workout appears`() = test {
        val viewModel = history()
        playlists.show("Push day")
        finished()

        finished(done("a", "Push day"))

        assertEquals(listOf("a"), viewModel.shown())
    }

    @Test
    fun `reading stops a while after the screen goes, and starts again with it`() = test {
        val viewModel = HistoryViewModel(playlists, results, Today { date })
        val screen = launch { viewModel.uiState.collect {} }
        playlists.show("Push day")
        finished(done("a", "Push day"))

        screen.cancel()
        advanceTimeBy(4_999)
        assertEquals(1, results.liftTrends.subscriptionCount.value)

        advanceTimeBy(2)
        assertEquals(0, results.liftTrends.subscriptionCount.value)
        assertEquals(listOf("a"), viewModel.shown())

        finished(done("b", "Push day"), done("a", "Push day"))
        backgroundScope.launch { viewModel.uiState.collect {} }

        assertEquals(listOf("b", "a"), viewModel.shown())
    }

    @Test
    fun `a failed history read, then a retry that works`() = test {
        results.historyFailing = true
        val viewModel = history()
        playlists.show("Push day")
        finished(done("a", "Push day"))
        assertEquals(HistoryUiState.Failed, viewModel.uiState.value)

        results.historyFailing = false
        viewModel.retry()

        assertEquals(listOf("a"), viewModel.shown())
    }

    @Test
    fun `a failed lifts read, then a retry that works`() = test {
        results.liftsFailing = true
        val viewModel = history()
        playlists.show("Push day")
        finished(done("a", "Push day"))
        assertEquals(HistoryUiState.Failed, viewModel.uiState.value)

        results.liftsFailing = false
        viewModel.retry()

        assertEquals(listOf(bench), viewModel.page().lifts)
    }
}
