package com.luna.workoutjournal.ui.home

import com.luna.workoutjournal.data.FakePlaylistRepository
import com.luna.workoutjournal.data.FakeResultRepository
import com.luna.workoutjournal.data.FakeWorkoutRepository
import com.luna.workoutjournal.domain.DayLine
import com.luna.workoutjournal.domain.DayTime
import com.luna.workoutjournal.domain.DayWorkout
import com.luna.workoutjournal.domain.HeatLevel
import com.luna.workoutjournal.domain.OpenWorkout
import com.luna.workoutjournal.domain.RotationEntry
import com.luna.workoutjournal.domain.StartResult
import com.luna.workoutjournal.domain.Today
import com.luna.workoutjournal.ui.components.monthCaption
import com.luna.workoutjournal.ui.workout.FakeRestMemory
import com.luna.workoutjournal.ui.workout.NoRestAlarm
import com.luna.workoutjournal.ui.workout.RestTimer
import com.luna.workoutjournal.ui.workout.WorkoutQueue
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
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
        HomeViewModel(source, playlists, workouts, results, today, queue, rest)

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
        results.firstDate.tryEmit(LocalDate.parse("2026-12-01").takeIf { everFinished })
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

        assertEquals(6_000_000L, viewModel.shown.grid.totalGrams)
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

        assertEquals(0L, viewModel.shown.grid.totalGrams)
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

        assertEquals(6_000_000L, viewModel.shown.grid.totalGrams)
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
        assertEquals(0L, viewModel.shown.grid.totalGrams)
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

        assertEquals(
            MonthSection.Failed(YearMonth.parse("2026-12"), now),
            viewModel.state.month
        )
        assertEquals(HomeCardContent.Next("push", "Push day", 6), viewModel.card)

        results.monthFailing = false
        viewModel.retry()

        assertEquals(0L, viewModel.shown.grid.totalGrams)
    }

    @Test
    fun `a failed card leaves the month`() = test {
        playlists.failingToRead = true
        loaded()
        month()

        val viewModel = home()

        assertEquals(BottomSection.Failed, viewModel.state.bottom)
        assertEquals(0L, viewModel.shown.grid.totalGrams)

        playlists.failingToRead = false
        show(push)
        viewModel.retry()

        assertEquals(HomeCardContent.Next("push", "Push day", 6), viewModel.card)
    }

    @Test
    fun `with the card unread, today doesn't say nothing was logged`() = test {
        playlists.failingToRead = true
        loaded(open = unfinished)
        month()

        val viewModel = home()

        assertEquals(listOf(DayLine.TodayUnknown), viewModel.lines("2026-12-27"))
        assertEquals(listOf(DayLine.Rest), viewModel.lines("2026-12-26"))
    }

    @Test
    fun `both failed say so once`() = test {
        playlists.failingToRead = true
        results.monthFailing = true
        loaded()

        val viewModel = home()

        assertEquals(
            MonthSection.Failed(YearMonth.parse("2026-12"), now),
            viewModel.state.month
        )
        assertNull(viewModel.state.bottom)
    }

    @Test
    fun `an unfinished workout counts only once it is finished`() = test {
        show(push, pull)
        loaded(open = unfinished)
        month()
        val viewModel = home()

        assertEquals(0L, viewModel.shown.grid.totalGrams)
        assertEquals(listOf(DayLine.TodayUnfinished), viewModel.lines("2026-12-27"))

        val finished = dayWorkout("2026-12-27")
        month(finished)
        loaded(everFinished = true)

        assertEquals(6_000_000L, viewModel.shown.grid.totalGrams)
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
        assertEquals(1_000_000L, viewModel.shown.grid.totalGrams)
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

    private fun otherMonth(month: String) = results.otherMonths.getOrPut(YearMonth.parse(month)) {
        MutableSharedFlow(replay = 1)
    }

    private fun since(date: String?) {
        results.firstDate.tryEmit(date?.let { LocalDate.parse(it) })
    }

    private fun date(text: String): LocalDate = LocalDate.parse(text)

    private val november =
        listOf(dayWorkout("2026-11-10", 2_000_000), dayWorkout("2026-11-20", 3_000_000))

    /** Home on 27 December, with workouts back to 5 October. */
    private fun TestScope.threeMonths(): HomeViewModel {
        show(push)
        loaded()
        since("2026-10-05")
        month(dayWorkout("2026-12-01"))
        otherMonth("2026-11").tryEmit(november)
        otherMonth("2026-10").tryEmit(listOf(dayWorkout("2026-10-05", 1_000_000)))
        return home()
    }

    private val HomeViewModel.month get() = shown.month.toString()

    private val HomeViewModel.selected get() = shown.selected.toString()

    @Test
    fun `back shows an earlier month, and forward returns`() = test {
        val viewModel = threeMonths()
        assertEquals("2026-12" to "2026-12-27", viewModel.month to viewModel.selected)

        viewModel.earlierMonth()

        assertEquals("2026-11", viewModel.month)
        assertEquals(30, viewModel.shown.grid.days.size)
        assertEquals(5_000_000L, viewModel.shown.grid.totalGrams)
        assertEquals(now, viewModel.shown.today)
        assertEquals(
            listOf(DayLine.Done(november[1], null, newBest = false)),
            viewModel.shown.lines.getValue(viewModel.shown.selected)
        )

        viewModel.laterMonth()

        assertEquals("2026-12" to "2026-12-27", viewModel.month to viewModel.selected)
        assertEquals(6_000_000L, viewModel.shown.grid.totalGrams)
    }

    @Test
    fun `back stops at the first workout's month and forward at this one`() = test {
        val viewModel = threeMonths()
        assertEquals(true to false, viewModel.shown.canGoBack to viewModel.shown.canGoForward)
        viewModel.laterMonth()
        assertEquals("2026-12", viewModel.month)

        viewModel.earlierMonth()
        assertEquals(true to true, viewModel.shown.canGoBack to viewModel.shown.canGoForward)
        viewModel.earlierMonth()
        viewModel.earlierMonth()

        assertEquals("2026-10", viewModel.month)
        assertEquals(false to true, viewModel.shown.canGoBack to viewModel.shown.canGoForward)
    }

    @Test
    fun `with no workouts there is nowhere to go back to`() = test {
        show(push)
        loaded()
        month()
        val viewModel = home()

        viewModel.earlierMonth()

        assertEquals("2026-12", viewModel.month)
        assertEquals(false, viewModel.shown.canGoBack)
    }

    @Test
    fun `the caption names the year only when it isn't this one`() {
        assertEquals("December", monthCaption(YearMonth.of(2026, 12), now))
        assertEquals("January", monthCaption(YearMonth.of(2026, 1), now))
        assertEquals("December 2025", monthCaption(YearMonth.of(2025, 12), now))
    }

    @Test
    fun `two quick taps go two months, and a month is only shown whole`() = test {
        results.otherMonths[YearMonth.of(2026, 11)] = MutableSharedFlow()
        results.otherMonths[YearMonth.of(2026, 10)] = MutableSharedFlow()
        show(push)
        loaded()
        since("2026-10-05")
        month(dayWorkout("2026-12-01"))
        val viewModel = home()

        viewModel.earlierMonth()
        viewModel.earlierMonth()

        assertEquals("2026-12", viewModel.month)
        assertEquals(6_000_000L, viewModel.shown.grid.totalGrams)
        assertEquals(31, viewModel.shown.grid.days.size)
        assertEquals(false to true, viewModel.shown.canGoBack to viewModel.shown.canGoForward)

        // The month passed over answers late.
        otherMonth("2026-11").emit(november)
        assertEquals("2026-12", viewModel.month)

        otherMonth("2026-10").emit(listOf(dayWorkout("2026-10-05", 1_000_000)))

        assertEquals("2026-10", viewModel.month)
        assertEquals(1_000_000L, viewModel.shown.grid.totalGrams)
        assertEquals("2026-10-05", viewModel.selected)
    }

    @Test
    fun `an earlier month without workouts opens on its last day`() = test {
        val viewModel = threeMonths()
        otherMonth("2026-11").tryEmit(emptyList())

        viewModel.earlierMonth()

        assertEquals("2026-11-30", viewModel.selected)
    }

    @Test
    fun `a tapped day is selected`() = test {
        val viewModel = threeMonths()

        viewModel.selectDay(date("2026-12-01"))
        assertEquals("2026-12-01", viewModel.selected)

        viewModel.earlierMonth()
        viewModel.selectDay(date("2026-11-10"))
        assertEquals("2026-11-10", viewModel.selected)
    }

    @Test
    fun `leaving Home returns it to this month and today`() = test {
        val viewModel = threeMonths()
        viewModel.earlierMonth()
        viewModel.selectDay(date("2026-11-10"))

        viewModel.left()

        assertEquals("2026-12" to "2026-12-27", viewModel.month to viewModel.selected)
    }

    @Test
    fun `opening a workout keeps the month, until the leave after`() = test {
        val viewModel = threeMonths()
        viewModel.earlierMonth()
        viewModel.selectDay(date("2026-11-10"))

        viewModel.openingWorkout()
        viewModel.left()
        assertEquals("2026-11" to "2026-11-10", viewModel.month to viewModel.selected)

        viewModel.left()
        assertEquals("2026-12" to "2026-12-27", viewModel.month to viewModel.selected)
    }

    @Test
    fun `the day a workout was added to is still selected on coming back`() = test {
        val viewModel = threeMonths()
        viewModel.earlierMonth()
        viewModel.selectDay(date("2026-11-11"))

        // Choosing the playlist and filling it in, then back with the workout saved.
        viewModel.openingWorkout()
        viewModel.left()
        otherMonth("2026-11").tryEmit(november + dayWorkout("2026-11-11"))
        viewModel.onTop()

        assertEquals("2026-11" to "2026-11-11", viewModel.month to viewModel.selected)
        assertTrue(viewModel.lines("2026-11-11").single() is DayLine.Done)
    }

    @Test
    fun `an opened workout's day stays selected after it is deleted`() = test {
        val viewModel = threeMonths()
        viewModel.earlierMonth()
        assertEquals("2026-11-20", viewModel.selected)

        viewModel.openingWorkout()
        viewModel.left()
        otherMonth("2026-11").tryEmit(november.take(1))

        assertEquals("2026-11-20", viewModel.selected)
        assertEquals(2_000_000L, viewModel.shown.grid.totalGrams)
    }

    @Test
    fun `a new day returns to today`() = test {
        val viewModel = threeMonths()
        viewModel.earlierMonth()

        now = LocalDate.parse("2026-12-28")
        today.refresh()

        assertEquals("2026-12" to "2026-12-28", viewModel.month to viewModel.selected)
    }

    @Test
    fun `a failed earlier month can be tried again`() = test {
        val viewModel = threeMonths()
        results.monthFailing = true
        viewModel.earlierMonth()
        assertTrue(viewModel.state.month is MonthSection.Failed)

        results.monthFailing = false
        viewModel.retry()

        assertEquals("2026-11", viewModel.month)
        assertEquals(5_000_000L, viewModel.shown.grid.totalGrams)
    }

    @Test
    fun `a month that can't be read still leads back to this one`() = test {
        val viewModel = threeMonths()
        results.monthFailing = true
        viewModel.earlierMonth()
        assertEquals(
            MonthSection.Failed(
                YearMonth.parse("2026-11"),
                now,
                canGoBack = true,
                canGoForward = true
            ),
            viewModel.state.month
        )

        viewModel.laterMonth()

        assertEquals("2026-12", viewModel.month)
        assertEquals(6_000_000L, viewModel.shown.grid.totalGrams)
    }

    @Test
    fun `back on top after opening a workout, the next leave returns to today`() = test {
        val viewModel = threeMonths()
        viewModel.earlierMonth()

        // So quick that Home never went off screen.
        viewModel.openingWorkout()
        viewModel.onTop()
        viewModel.left()

        assertEquals("2026-12" to "2026-12-27", viewModel.month to viewModel.selected)
    }

    @Test
    fun `deleting a month's only workout keeps the month shown`() = test {
        val viewModel = threeMonths()
        viewModel.earlierMonth()
        viewModel.earlierMonth()

        otherMonth("2026-10").tryEmit(emptyList())
        since("2026-11-10")

        assertEquals("2026-10", viewModel.month)
        assertEquals(0L, viewModel.shown.grid.totalGrams)
        assertEquals(false to true, viewModel.shown.canGoBack to viewModel.shown.canGoForward)
    }

    @Test
    fun `deleting the last workout with no playlists brings the offer back`() = test {
        playlists.show()
        loaded()
        since("2026-11-10")
        month()
        otherMonth("2026-11").tryEmit(november)
        val viewModel = home()
        viewModel.earlierMonth()

        since(null)

        assertNull(viewModel.state.month)
        assertEquals(BottomSection.Offer, viewModel.state.bottom)
    }
}
