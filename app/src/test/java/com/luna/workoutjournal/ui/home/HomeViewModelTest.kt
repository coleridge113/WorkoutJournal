package com.luna.workoutjournal.ui.home

import com.luna.workoutjournal.data.FakePlaylistRepository
import com.luna.workoutjournal.data.FakeResultRepository
import com.luna.workoutjournal.data.FakeWorkoutRepository
import com.luna.workoutjournal.domain.DayLine
import com.luna.workoutjournal.domain.DayTime
import com.luna.workoutjournal.domain.DayWorkout
import com.luna.workoutjournal.domain.FinishedSummary
import com.luna.workoutjournal.domain.HeatLevel
import com.luna.workoutjournal.domain.OpenWorkout
import com.luna.workoutjournal.domain.RotationEntry
import com.luna.workoutjournal.domain.StartResult
import com.luna.workoutjournal.domain.Today
import com.luna.workoutjournal.ui.workout.FakeRestMemory
import com.luna.workoutjournal.ui.workout.NoRestAlarm
import com.luna.workoutjournal.ui.workout.RestTimer
import com.luna.workoutjournal.ui.workout.WorkoutQueue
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val playlists = FakePlaylistRepository()
    private val workouts = FakeWorkoutRepository()
    private val results = FakeResultRepository()
    private var now = LocalDate.parse("2026-12-27")
    private val today = Today { now }
    private val queue = WorkoutQueue(CoroutineScope(dispatcher))
    private val rest = RestTimer(NoRestAlarm, FakeRestMemory()) { 0 }

    private val push = RotationEntry("item 1", "Push day", true, "push", 6)
    private val pull = RotationEntry("item 2", "Pull day", false, "pull", 5)
    private val unfinished =
        OpenWorkout("old", "Pull day", LocalDate.parse("2026-12-27"), 0, setCount = 3)

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun test(body: suspend TestScope.() -> Unit) = runTest(dispatcher) { body() }

    private fun TestScope.source() =
        HomeSource(playlists, workouts, results, today, backgroundScope)

    private fun viewModel(source: HomeSource) =
        HomeViewModel(source, playlists, workouts, queue, rest)

    /** Home with its screen watching. */
    private fun TestScope.home(): HomeViewModel {
        val viewModel = viewModel(source())
        backgroundScope.launch(dispatcher) { viewModel.uiState.collect {} }
        return viewModel
    }

    private fun show(vararg rotation: RotationEntry) {
        playlists.show("Push day", "Pull day")
        playlists.rotation.tryEmit(rotation.toList())
    }

    private fun loaded(open: OpenWorkout? = null, everFinished: Boolean = false) {
        workouts.openWorkout.tryEmit(open)
        workouts.lastFinished.tryEmit(
            FinishedSummary("Pull day", 1).takeIf { everFinished }
        )
    }

    private fun month(vararg workouts: DayWorkout) {
        results.monthWorkouts.tryEmit(workouts.toList())
    }

    private fun dayWorkout(date: String, volumeGrams: Long = 6_000_000) =
        DayWorkout(date, LocalDate.parse(date), "Pull day", volumeGrams, HeatLevel.THREE)

    private val HomeViewModel.state get() = uiState.value

    private val HomeViewModel.shown get() = (state.month as MonthSection.Shown).month

    private val HomeViewModel.card get() = (state.bottom as BottomSection.Card).content

    private fun HomeViewModel.lines(date: String) = shown.lines.getValue(LocalDate.parse(date))

    @Test
    fun `filled from the first value when the source is`() = test {
        show(push)
        loaded()
        month(dayWorkout("2026-12-01"))
        val source = source()
        backgroundScope.launch(dispatcher) { source.data.collect {} }

        val viewModel = viewModel(source)

        assertEquals(6_000_000L, viewModel.shown.totalGrams)
        assertEquals(HomeCardContent.Next("push", "Push day", 6), viewModel.card)
    }

    @Test
    fun `nothing shows before the card's data, then it fills`() = test {
        month()
        val viewModel = home()
        assertNull(viewModel.state.month)
        assertNull(viewModel.state.bottom)

        show(push)
        loaded()

        assertEquals(0L, viewModel.shown.totalGrams)
        assertEquals(HomeCardContent.Next("push", "Push day", 6), viewModel.card)
    }

    @Test
    fun `a new user sees only the offer`() = test {
        playlists.show()
        loaded()
        month()

        val viewModel = home()

        assertNull(viewModel.state.month)
        assertEquals(BottomSection.Offer, viewModel.state.bottom)
    }

    @Test
    fun `with past workouts and no playlists, the month and the offer`() = test {
        playlists.show()
        loaded(everFinished = true)
        month(dayWorkout("2026-12-01"))

        val viewModel = home()

        assertEquals(6_000_000L, viewModel.shown.totalGrams)
        assertEquals(BottomSection.Offer, viewModel.state.bottom)
    }

    @Test
    fun `the card offers the next playlist, even one without exercises`() = test {
        show(push.copy(exerciseCount = 0), pull)
        loaded()

        assertEquals(HomeCardContent.Next("push", "Push day", 0), home().card)
    }

    @Test
    fun `the card shows an unfinished workout instead of the next`() = test {
        show(push, pull)
        loaded(open = unfinished)

        assertEquals(HomeCardContent.Unfinished("old", "Pull day"), home().card)
    }

    @Test
    fun `with an empty rotation the card offers to edit it`() = test {
        show()
        loaded()
        month()

        val viewModel = home()

        assertEquals(HomeCardContent.EmptyRotation, viewModel.card)
        assertEquals(0L, viewModel.shown.totalGrams)
    }

    @Test
    fun `an unfinished workout comes before an empty rotation`() = test {
        show()
        loaded(open = unfinished)

        assertEquals(HomeCardContent.Unfinished("old", "Pull day"), home().card)
    }

    @Test
    fun `a failed month leaves the card, and retry recovers it`() = test {
        results.monthFailing = true
        show(push)
        loaded()
        month()
        val viewModel = home()

        assertEquals(MonthSection.Failed, viewModel.state.month)
        assertEquals(HomeCardContent.Next("push", "Push day", 6), viewModel.card)

        results.monthFailing = false
        viewModel.retry()

        assertEquals(0L, viewModel.shown.totalGrams)
    }

    @Test
    fun `a failed card leaves the month`() = test {
        playlists.failingToRead = true
        loaded()
        month()

        val viewModel = home()

        assertEquals(BottomSection.Failed, viewModel.state.bottom)
        assertEquals(0L, viewModel.shown.totalGrams)

        playlists.failingToRead = false
        show(push)
        viewModel.retry()

        assertEquals(HomeCardContent.Next("push", "Push day", 6), viewModel.card)
    }

    @Test
    fun `both failed say so once`() = test {
        playlists.failingToRead = true
        results.monthFailing = true
        loaded()

        val viewModel = home()

        assertEquals(MonthSection.Failed, viewModel.state.month)
        assertNull(viewModel.state.bottom)
    }

    @Test
    fun `an unfinished workout counts only once it is finished`() = test {
        show(push, pull)
        loaded(open = unfinished)
        month()
        val viewModel = home()

        assertEquals(0L, viewModel.shown.totalGrams)
        assertEquals(listOf(DayLine.TodayUnfinished), viewModel.lines("2026-12-27"))

        val finished = dayWorkout("2026-12-27")
        month(finished)
        loaded(everFinished = true)

        assertEquals(6_000_000L, viewModel.shown.totalGrams)
        assertEquals(
            listOf(DayLine.Done(finished, null, newBest = false)),
            viewModel.lines("2026-12-27")
        )
        assertEquals(HeatLevel.THREE, viewModel.shown.grid.days[26].level)
        assertEquals(HomeCardContent.Next("push", "Push day", 6), viewModel.card)
    }

    @Test
    fun `today, the month and the total follow the clock`() = test {
        show(push)
        loaded()
        month(dayWorkout("2026-12-01"))
        val viewModel = home()

        now = LocalDate.parse("2026-12-28")
        today.refresh()

        assertEquals(now, viewModel.shown.today)
        assertEquals(DayTime.TODAY, viewModel.shown.grid.days[27].time)
        assertEquals(listOf(DayLine.TodayEmpty), viewModel.lines("2026-12-28"))

        results.monthWorkouts.resetReplayCache()
        now = LocalDate.parse("2027-01-01")
        today.refresh()
        month(dayWorkout("2027-01-01", 1_000_000))

        assertEquals(now, viewModel.shown.today)
        assertEquals(31, viewModel.shown.grid.days.size)
        assertEquals(1_000_000L, viewModel.shown.totalGrams)
    }

    @Test
    fun `starting goes through the same question`() = test {
        show(push, pull)
        loaded()
        val viewModel = home()
        workouts.startResult = StartResult.OtherOpen("old", "Pull day")

        viewModel.starter.start("push", "Push day")

        assertEquals("Pull day", viewModel.state.start.question?.workoutName)
    }

    @Test
    fun `a first playlist can be made from Home`() = test {
        playlists.show()
        loaded()
        val viewModel = home()

        viewModel.newPlaylist.askName()
        viewModel.newPlaylist.create("Arms")

        assertEquals("id of Arms", viewModel.state.creation.openPlaylistId)
    }
}
