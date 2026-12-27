package com.luna.workoutjournal.ui.home

import com.luna.workoutjournal.data.FakePlaylistRepository
import com.luna.workoutjournal.data.FakeResultRepository
import com.luna.workoutjournal.data.FakeWorkoutRepository
import com.luna.workoutjournal.data.WorkoutRepository
import com.luna.workoutjournal.domain.DayWorkout
import com.luna.workoutjournal.domain.FinishedSummary
import com.luna.workoutjournal.domain.HeatLevel
import com.luna.workoutjournal.domain.OpenWorkout
import com.luna.workoutjournal.domain.Today
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HomeSourceTest {
    private val playlists = FakePlaylistRepository()
    private val workouts = FakeWorkoutRepository()
    private val results = FakeResultRepository()
    private var now = LocalDate.parse("2026-12-27")
    private val today = Today { now }

    private var openFailing = false
    private val repository =
        object : WorkoutRepository by workouts {
            override val openWorkout: Flow<OpenWorkout?>
                get() =
                    if (openFailing) {
                        flow { throw IllegalStateException("The disk is full") }
                    } else {
                        workouts.openWorkout
                    }
        }

    private val seen = mutableListOf<HomeData>()

    private fun TestScope.source(): HomeSource {
        val source = HomeSource(playlists, repository, results, today, backgroundScope)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            source.data.collect { seen += it }
        }
        testScheduler.runCurrent()
        return source
    }

    private fun TestScope.settle() = testScheduler.runCurrent()

    private fun dayWorkout(date: String) =
        DayWorkout(date, LocalDate.parse(date), "Pull day", 1_000, HeatLevel.THREE)

    private suspend fun loadCard() {
        playlists.show("Pull day")
        workouts.openWorkout.emit(null)
        workouts.lastFinished.emit(null)
    }

    private val HomeData.loadedMonth get() = (month as HomePart.Loaded).value

    private val HomeData.loadedCard get() = (card as HomePart.Loaded).value

    private fun moveTo(date: String) {
        now = LocalDate.parse(date)
        today.refresh()
    }

    @Test
    fun `nothing is read until someone asks`() = runTest {
        val source = HomeSource(playlists, repository, results, today, backgroundScope)
        settle()

        assertEquals(HomeData(), source.data.value)
        assertEquals(emptyList<YearMonth>(), results.months)
    }

    @Test
    fun `the month can arrive before the card`() = runTest {
        val source = source()

        results.monthWorkouts.emit(listOf(dayWorkout("2026-12-01")))
        settle()
        assertEquals(HomePart.Loading, source.data.value.card)
        assertEquals(false, source.data.value.settled)

        loadCard()
        settle()
        assertEquals(true, source.data.value.settled)
        assertEquals(now, source.data.value.loadedMonth.today)
        assertEquals(listOf(YearMonth.of(2026, 12)), results.months)
    }

    @Test
    fun `the card can arrive before the month`() = runTest {
        val source = source()

        playlists.show("Pull day")
        workouts.openWorkout.emit(null)
        workouts.lastFinished.emit(FinishedSummary("Pull day", 1_000))
        settle()
        assertEquals(HomePart.Loading, source.data.value.month)
        assertEquals(false, source.data.value.settled)
        val card = source.data.value.loadedCard
        assertEquals(listOf("Pull day"), card.playlists.map { it.name })
        assertEquals(listOf("Pull day"), card.rotation.map { it.playlistName })
        assertEquals(null, card.open)
        assertEquals(true, card.everFinished)

        results.monthWorkouts.emit(emptyList())
        settle()
        assertEquals(true, source.data.value.settled)
    }

    @Test
    fun `a failed month leaves the card, and retry recovers it`() = runTest {
        results.monthFailing = true
        val source = source()
        loadCard()
        settle()

        assertEquals(HomePart.Failed, source.data.value.month)
        assertEquals(false, source.data.value.loadedCard.everFinished)
        assertEquals(true, source.data.value.settled)

        results.monthFailing = false
        results.monthWorkouts.emit(emptyList())
        source.retry()
        settle()
        assertEquals(now, source.data.value.loadedMonth.today)
    }

    @Test
    fun `a failed card leaves the month, and retry recovers it`() = runTest {
        openFailing = true
        val source = source()
        loadCard()
        results.monthWorkouts.emit(emptyList())
        settle()

        assertEquals(HomePart.Failed, source.data.value.card)
        assertTrue(source.data.value.month is HomePart.Loaded)

        openFailing = false
        source.retry()
        settle()
        assertEquals(null, source.data.value.loadedCard.open)
    }

    @Test
    fun `the old answer stays until the new one arrives`() = runTest {
        val source = source()
        loadCard()
        results.monthWorkouts.emit(listOf(dayWorkout("2026-12-01")))
        settle()
        val before = source.data.value

        results.otherMonths[YearMonth.of(2026, 12)] = MutableSharedFlow()
        source.retry()
        settle()

        assertEquals(before, source.data.value)
        assertTrue(seen.drop(seen.indexOfFirst { it.settled }).all { it.settled })
    }

    @Test
    fun `a finish changes the month`() = runTest {
        val source = source()
        results.monthWorkouts.emit(emptyList())
        settle()

        results.monthWorkouts.emit(listOf(dayWorkout("2026-12-27")))
        settle()

        assertEquals(1, source.data.value.loadedMonth.workouts.size)
    }

    @Test
    fun `today moves within the month`() = runTest {
        val source = source()
        results.monthWorkouts.emit(emptyList())
        settle()

        moveTo("2026-12-28")
        settle()

        assertEquals(now, source.data.value.loadedMonth.today)
    }

    @Test
    fun `a new month is never shown with the old month's workouts`() = runTest {
        val january = MutableSharedFlow<List<DayWorkout>>(replay = 1)
        results.otherMonths[YearMonth.of(2027, 1)] = january
        val source = source()
        results.monthWorkouts.emit(listOf(dayWorkout("2026-12-01")))
        settle()

        moveTo("2027-01-01")
        settle()
        assertEquals(LocalDate.parse("2026-12-27"), source.data.value.loadedMonth.today)

        january.emit(listOf(dayWorkout("2027-01-01")))
        settle()
        assertEquals(now, source.data.value.loadedMonth.today)
        val months = seen.mapNotNull { (it.month as? HomePart.Loaded)?.value }
        assertTrue(
            months.all { month ->
                month.workouts.all { YearMonth.from(it.date) == YearMonth.from(month.today) }
            }
        )
    }

    @Test
    fun `a new day reads again after a failure`() = runTest {
        results.monthFailing = true
        val source = source()
        assertEquals(HomePart.Failed, source.data.value.month)

        results.monthFailing = false
        results.monthWorkouts.emit(emptyList())
        moveTo("2026-12-28")
        settle()

        assertEquals(now, source.data.value.loadedMonth.today)
    }
}
