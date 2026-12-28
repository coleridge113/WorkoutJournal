package com.luna.workoutjournal.ui.playlists

import com.luna.workoutjournal.data.FakePlaylistRepository
import com.luna.workoutjournal.data.FakeResultRepository
import com.luna.workoutjournal.data.FakeWorkoutRepository
import com.luna.workoutjournal.domain.NameCheck
import com.luna.workoutjournal.domain.Today
import com.luna.workoutjournal.ui.workout.FakeRestMemory
import com.luna.workoutjournal.ui.workout.NoRestAlarm
import com.luna.workoutjournal.ui.workout.RestTimer
import com.luna.workoutjournal.ui.workout.WorkoutQueue
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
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
class PlaylistsViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val repository = FakePlaylistRepository()

    private val workouts = FakeWorkoutRepository()
    private val results = FakeResultRepository()
    private var now = LocalDate.of(2026, 12, 27)
    private val today = Today { now }
    private val queue = WorkoutQueue(CoroutineScope(dispatcher))
    private val rest = RestTimer(NoRestAlarm, FakeRestMemory()) { 0 }

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        workouts.openWorkout.tryEmit(null)
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    /** A ViewModel with its screen watching, and every state the screen saw. */
    private fun TestScope.watched(): Pair<PlaylistsViewModel, List<PlaylistsUiState>> {
        val viewModel = PlaylistsViewModel(repository, workouts, queue, rest, results, today)
        val seen = mutableListOf<PlaylistsUiState>()
        backgroundScope.launch(dispatcher) { viewModel.uiState.toList(seen) }
        return viewModel to seen
    }

    private fun test(body: suspend TestScope.() -> Unit) = runTest(dispatcher) { body() }

    private val PlaylistsViewModel.state get() = uiState.value

    private fun PlaylistsViewModel.askName() = newPlaylist.askName()

    private fun PlaylistsViewModel.nameChanged(name: String) = newPlaylist.nameChanged(name)

    private fun PlaylistsViewModel.closeName() = newPlaylist.closeName()

    private fun PlaylistsViewModel.create(name: String) = newPlaylist.create(name)

    private fun PlaylistsViewModel.playlistOpened() = newPlaylist.playlistOpened()

    private fun PlaylistsViewModel.askAboutStarters() = newPlaylist.askAboutStarters()

    private fun PlaylistsViewModel.dismissStarters() = newPlaylist.dismissStarters()

    private fun PlaylistsViewModel.createStarters(filled: Boolean) =
        newPlaylist.createStarters(filled)

    private fun PlaylistsViewModel.playlistsTabShown() = newPlaylist.playlistsTabShown()

    private val PlaylistsViewModel.names
        get() = (state.content as PlaylistsContent.Playlists).playlists.map { it.name }

    @Test
    fun `loading until the data arrives`() = test {
        val (viewModel, _) = watched()

        assertEquals(PlaylistsContent.Loading, viewModel.state.content)
    }

    @Test
    fun `never offers a first playlist to someone who has playlists`() = test {
        val (viewModel, seen) = watched()

        repository.show("Push day", "Pull day")

        assertEquals(listOf("Push day", "Pull day"), viewModel.names)
        assertFalse(seen.any { it.content == PlaylistsContent.None })
    }

    @Test
    fun `a screen coming back never sees an offer that is out of date`() = test {
        repository.show()
        val viewModel = PlaylistsViewModel(repository, workouts, queue, rest, results, today)
        val screen = launch(dispatcher) { viewModel.uiState.collect {} }
        screen.cancel()
        advanceTimeBy(60_000)

        repository.show("Push day")
        val seen = mutableListOf<PlaylistsUiState>()
        backgroundScope.launch(dispatcher) { viewModel.uiState.toList(seen) }

        assertFalse(seen.any { it.content == PlaylistsContent.None })
    }

    @Test
    fun `the rotation comes with the playlists`() = test {
        val (viewModel, _) = watched()

        repository.show("Push day", "Pull day")

        val content = viewModel.state.content as PlaylistsContent.Playlists
        assertEquals(listOf("Push day", "Pull day"), content.rotation.map { it.playlistName })
        assertEquals(listOf(true, false), content.rotation.map { it.isNext })
    }

    @Test
    fun `an empty rotation still shows the playlists`() = test {
        val (viewModel, _) = watched()

        repository.show("Push day")
        repository.showRotation()

        val content = viewModel.state.content as PlaylistsContent.Playlists
        assertEquals(listOf("Push day"), viewModel.names)
        assertTrue(content.rotation.isEmpty())
    }

    @Test
    fun `none after the last playlist is deleted`() = test {
        val (viewModel, _) = watched()
        repository.show("Push day")

        repository.delete("id of Push day")

        assertEquals(PlaylistsContent.None, viewModel.state.content)
    }

    @Test
    fun `creating a playlist says which page to open, once`() = test {
        repository.show()
        val (viewModel, _) = watched()
        viewModel.askName()

        viewModel.create(" Upper body ")

        assertNull(viewModel.state.creation.nameForm)
        assertFalse(viewModel.state.creation.saving)
        assertEquals("id of Upper body", viewModel.state.creation.openPlaylistId)

        viewModel.playlistOpened()

        assertNull(viewModel.state.creation.openPlaylistId)
    }

    @Test
    fun `a taken name is refused and kept until it is changed`() = test {
        repository.show("Push day")
        val (viewModel, _) = watched()
        viewModel.askName()

        viewModel.create("push day")

        assertEquals("push day", viewModel.state.creation.nameForm?.name)
        assertEquals(NameCheck.Taken("Push day"), viewModel.state.creation.nameForm?.problem)
        assertNull(viewModel.state.creation.openPlaylistId)

        viewModel.nameChanged("push day 2")

        assertEquals(NameForm("push day 2"), viewModel.state.creation.nameForm)
    }

    @Test
    fun `a failed save keeps the typed name and can be tried again`() = test {
        repository.show()
        val (viewModel, _) = watched()
        viewModel.askName()
        repository.failing = true

        viewModel.create("Upper body")

        assertEquals(NameForm("Upper body", failed = true), viewModel.state.creation.nameForm)
        assertFalse(viewModel.state.creation.saving)

        repository.failing = false
        viewModel.create("Upper body")

        assertEquals("id of Upper body", viewModel.state.creation.openPlaylistId)
    }

    @Test
    fun `a second tap while saving creates once`() = test {
        repository.show()
        val (viewModel, _) = watched()
        viewModel.askName()
        repository.gate = CompletableDeferred()

        viewModel.create("Upper body")
        viewModel.create("Upper body")

        assertTrue(viewModel.state.creation.saving)
        repository.gate?.complete(Unit)
        assertEquals(listOf("Upper body"), repository.creates)
    }

    @Test
    fun `the name form can't be closed while saving`() = test {
        repository.show()
        val (viewModel, _) = watched()
        viewModel.askName()
        repository.gate = CompletableDeferred()
        viewModel.create("Upper body")

        viewModel.closeName()

        assertEquals("Upper body", viewModel.state.creation.nameForm?.name)
    }

    @Test
    fun `closing the name form forgets what was typed`() = test {
        repository.show()
        val (viewModel, _) = watched()
        viewModel.askName()
        viewModel.nameChanged("Upper")

        viewModel.closeName()
        viewModel.askName()

        assertEquals(NameForm(), viewModel.state.creation.nameForm)
    }

    @Test
    fun `filling the starters shows the Playlists tab`() = test {
        repository.show()
        val (viewModel, _) = watched()
        viewModel.askAboutStarters()
        assertTrue(viewModel.state.creation.askingAboutStarters)

        viewModel.createStarters(filled = true)

        assertFalse(viewModel.state.creation.askingAboutStarters)
        assertEquals(listOf(true), repository.starters)
        assertTrue(viewModel.state.creation.showPlaylistsTab)

        viewModel.playlistsTabShown()

        assertFalse(viewModel.state.creation.showPlaylistsTab)
    }

    @Test
    fun `empty starters are asked for as empty`() = test {
        repository.show()
        val (viewModel, _) = watched()
        viewModel.askAboutStarters()

        viewModel.createStarters(filled = false)

        assertEquals(listOf(false), repository.starters)
        assertTrue(viewModel.state.creation.showPlaylistsTab)
    }

    @Test
    fun `dismissing the prompt creates nothing`() = test {
        repository.show()
        val (viewModel, _) = watched()
        viewModel.askAboutStarters()

        viewModel.dismissStarters()

        assertFalse(viewModel.state.creation.askingAboutStarters)
        assertTrue(repository.starters.isEmpty())
        assertEquals(PlaylistsContent.None, viewModel.state.content)
    }

    @Test
    fun `nothing else starts while the starters are saving`() = test {
        repository.show()
        val (viewModel, _) = watched()
        repository.gate = CompletableDeferred()
        viewModel.askAboutStarters()
        viewModel.createStarters(filled = true)

        viewModel.createStarters(filled = false)
        viewModel.askAboutStarters()
        viewModel.askName()

        assertFalse(viewModel.state.creation.askingAboutStarters)
        assertNull(viewModel.state.creation.nameForm)
        repository.gate?.complete(Unit)
        assertEquals(listOf(true), repository.starters)
    }

    @Test
    fun `failed starters say so until the next try`() = test {
        repository.show()
        val (viewModel, _) = watched()
        repository.failing = true
        viewModel.askAboutStarters()

        viewModel.createStarters(filled = true)

        assertTrue(viewModel.state.creation.startersFailed)
        assertFalse(viewModel.state.creation.saving)
        assertFalse(viewModel.state.creation.showPlaylistsTab)

        viewModel.askAboutStarters()

        assertFalse(viewModel.state.creation.startersFailed)
    }

    @Test
    fun `the day the page counts from moves on with today`() = test {
        repository.show("Push day")
        val viewModel = watched().first
        assertEquals(now, (viewModel.state.content as PlaylistsContent.Playlists).today)

        now = now.plusDays(1)
        today.refresh()

        assertEquals(now, (viewModel.state.content as PlaylistsContent.Playlists).today)
    }

    private val PlaylistsViewModel.records
        get() = (state.content as PlaylistsContent.Playlists).records

    @Test
    fun `rows get no record, one, or the latest six`() = test {
        val (viewModel, _) = watched()
        repository.show("Push day", "Pull day", "Leg day")
        assertTrue(viewModel.records.isEmpty())

        results.recordsByPlaylist.emit(
            mapOf("id of Push day" to record(1), "id of Pull day" to record(9))
        )

        assertEquals(1, viewModel.records.getValue("id of Push day").recent.size)
        assertEquals(6, viewModel.records.getValue("id of Pull day").recent.size)
        assertNull(viewModel.records["id of Leg day"])
    }

    @Test
    fun `a failed read of the records leaves the playlists usable`() = test {
        results.recordsFailing = true
        val (viewModel, _) = watched()

        repository.show("Push day")

        assertEquals(listOf("Push day"), viewModel.names)
        assertTrue(viewModel.records.isEmpty())
    }
}
