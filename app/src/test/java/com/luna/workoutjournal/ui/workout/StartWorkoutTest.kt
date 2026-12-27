package com.luna.workoutjournal.ui.workout

import com.luna.workoutjournal.data.FakePlaylistRepository
import com.luna.workoutjournal.data.FakeResultRepository
import com.luna.workoutjournal.data.FakeWorkoutRepository
import com.luna.workoutjournal.domain.FinishedSummary
import com.luna.workoutjournal.domain.OpenWorkout
import com.luna.workoutjournal.domain.RotationEntry
import com.luna.workoutjournal.domain.StartResult
import com.luna.workoutjournal.domain.Today
import com.luna.workoutjournal.ui.playlists.HomeCardContent
import com.luna.workoutjournal.ui.playlists.PlaylistsContent
import com.luna.workoutjournal.ui.playlists.PlaylistsViewModel
import java.time.LocalDate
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class StartWorkoutTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val playlists = FakePlaylistRepository()
    private val workouts = FakeWorkoutRepository()
    private val scope = CoroutineScope(dispatcher)
    private val queue = WorkoutQueue(scope)
    private val rest = RestTimer(NoRestAlarm, FakeRestMemory()) { 0 }
    private val starter = StartWorkout(workouts, queue, rest, scope)

    private val state get() = starter.state.value

    private val push = RotationEntry("item 1", "Push day", true, "push", 6)
    private val pull = RotationEntry("item 2", "Pull day", false, "pull", 5)
    private val unfinished =
        OpenWorkout("old", "Pull day", LocalDate.of(2026, 12, 25), 0, setCount = 3)

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun test(body: suspend TestScope.() -> Unit) = runTest(dispatcher) { body() }

    private fun otherOpen() {
        workouts.startResult = StartResult.OtherOpen("old", "Pull day")
        starter.start("push", "Push day")
    }

    @Test
    fun `another open workout asks what to do`() = test {
        otherOpen()

        assertEquals(OtherWorkout("old", "Pull day", "push", "Push day"), state.question)
        assertNull(state.openWorkout)
        assertFalse(state.starting)
    }

    @Test
    fun `resume opens the unfinished one`() = test {
        otherOpen()

        starter.resume()

        assertNull(state.question)
        assertEquals("old", state.openWorkout)
        assertEquals(listOf("start push"), workouts.writes)
    }

    @Test
    fun `finish and start does both in one write, once`() = test {
        otherOpen()
        workouts.startResult = StartResult.Started("new")
        workouts.gate = CompletableDeferred()

        starter.finishAndStart()
        starter.finishAndStart()
        workouts.gate?.complete(Unit)

        assertEquals(listOf("start push", "finishAndStart old push"), workouts.writes)
        assertNull(state.question)
        assertEquals("new", state.openWorkout)
    }

    @Test
    fun `finishing to start another stops the rest`() = test {
        rest.start(90, NextSet("Barbell row", 3))
        otherOpen()
        assertEquals(90_000L, rest.endsAt.value)

        workouts.startResult = StartResult.Started("new")
        starter.finishAndStart()

        assertNull(rest.endsAt.value)
    }

    @Test
    fun `a finish and start that can't start leaves the rest`() = test {
        rest.start(90, NextSet("Barbell row", 3))
        otherOpen()

        workouts.startResult = StartResult.CannotStart
        starter.finishAndStart()

        assertEquals(90_000L, rest.endsAt.value)
    }

    @Test
    fun `cancel changes nothing`() = test {
        otherOpen()

        starter.cancel()

        assertEquals(StartState(), state)
        assertEquals(listOf("start push"), workouts.writes)
    }

    @Test
    fun `a failed finish and start says so`() = test {
        otherOpen()
        workouts.failing = true

        starter.finishAndStart()

        assertTrue(state.failed)
        assertNull(state.question)
        assertNull(state.openWorkout)
    }

    @Test
    fun `a double tap starts once and opens once`() = test {
        workouts.gate = CompletableDeferred()

        starter.start("push", "Push day")
        starter.start("push", "Push day")
        assertTrue(state.starting)
        workouts.gate?.complete(Unit)
        starter.start("push", "Push day")

        assertEquals(listOf("start push"), workouts.writes)
        assertEquals("workout", state.openWorkout)
        starter.opened()
        assertNull(state.openWorkout)
    }

    @Test
    fun `a failed start says so until the next try`() = test {
        workouts.failing = true

        starter.start("push", "Push day")

        assertTrue(state.failed)
        assertFalse(state.starting)
        assertNull(state.openWorkout)
        workouts.failing = false
        starter.start("push", "Push day")
        assertFalse(state.failed)
        assertEquals("workout", state.openWorkout)
    }

    @Test
    fun `a playlist that can't start opens nothing`() = test {
        workouts.startResult = StartResult.CannotStart

        starter.start("push", "Push day")

        assertEquals(StartState(), state)
    }

    /** Home's screen, with its playlists shown and watched. */
    private fun TestScope.home(): PlaylistsViewModel {
        val viewModel = PlaylistsViewModel(
            playlists,
            workouts,
            queue,
            rest,
            FakeResultRepository(),
            Today { LocalDate.of(2026, 12, 27) }
        )
        backgroundScope.launch(dispatcher) { viewModel.uiState.collect {} }
        return viewModel
    }

    private fun show(vararg rotation: RotationEntry) {
        playlists.show("Push day", "Pull day")
        playlists.rotation.tryEmit(rotation.toList())
    }

    private fun PlaylistsViewModel.content() = uiState.value.content as PlaylistsContent.Playlists

    private fun loaded(open: OpenWorkout? = null, last: FinishedSummary? = null) {
        workouts.openWorkout.tryEmit(open)
        workouts.lastFinished.tryEmit(last)
    }

    @Test
    fun `the card offers the next playlist in the rotation`() = test {
        show(push, pull)
        loaded()

        val content = home().content()

        assertEquals(HomeCardContent.Next("push", "Push day", 6), content.card)
        assertNull(content.lastFinished)
    }

    @Test
    fun `the card for an empty next playlist has no exercises`() = test {
        show(push.copy(exerciseCount = 0), pull)
        loaded()

        assertEquals(HomeCardContent.Next("push", "Push day", 0), home().content().card)
    }

    @Test
    fun `the card shows an unfinished workout instead of the next`() = test {
        show(push, pull)
        loaded(open = unfinished)

        assertEquals(HomeCardContent.Unfinished("old", "Pull day"), home().content().card)
    }

    @Test
    fun `with no rotation there is no card`() = test {
        show()
        loaded()

        assertNull(home().content().card)
    }

    @Test
    fun `the last finished workout comes with the card`() = test {
        show(push)
        loaded(last = FinishedSummary("Pull day", 6_830_000))

        assertEquals(FinishedSummary("Pull day", 6_830_000), home().content().lastFinished)
    }

    @Test
    fun `nothing shows before the data has loaded`() = test {
        show(push)
        val viewModel = home()

        assertEquals(PlaylistsContent.Loading, viewModel.uiState.value.content)
        workouts.openWorkout.tryEmit(null)
        assertEquals(PlaylistsContent.Loading, viewModel.uiState.value.content)
        workouts.lastFinished.tryEmit(null)
        assertTrue(viewModel.uiState.value.content is PlaylistsContent.Playlists)
    }

    @Test
    fun `starting from a tab goes through the same question`() = test {
        show(push, pull)
        loaded()
        val viewModel = home()
        workouts.startResult = StartResult.OtherOpen("old", "Pull day")

        viewModel.starter.start("push", "Push day")

        assertEquals("Pull day", viewModel.uiState.value.start.question?.workoutName)
    }
}
