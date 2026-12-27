package com.luna.workoutjournal.ui.rotation

import androidx.lifecycle.ViewModelStore
import com.luna.workoutjournal.data.FakePlaylistRepository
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
class RotationViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val playlists = FakePlaylistRepository()
    private val appScope = CoroutineScope(dispatcher)

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun test(body: suspend TestScope.() -> Unit) = runTest(dispatcher) { body() }

    private fun viewModel() = RotationViewModel(playlists, appScope)

    /** A ViewModel with the screen watching it. */
    private fun TestScope.watched(): RotationViewModel {
        val viewModel = viewModel()
        backgroundScope.launch(dispatcher) { viewModel.uiState.collect {} }
        return viewModel
    }

    /** Push, Pull and Legs, Push next: places "item 0" to "item 2". */
    private fun TestScope.opened(): RotationViewModel {
        playlists.show("Push", "Pull", "Legs")
        return watched()
    }

    private val RotationViewModel.state get() = uiState.value

    /** The names shown, with a star on the next one. */
    private val RotationViewModel.shown
        get() = state.rotation!!.map {
            if (it.isNext) "${it.playlistName}*" else it.playlistName
        }

    private fun hold() {
        playlists.gate = CompletableDeferred()
    }

    private fun release() {
        playlists.gate?.complete(Unit)
    }

    @Test
    fun `loading, then filled`() = test {
        val viewModel = watched()
        assertNull(viewModel.state.rotation)

        playlists.show("Push", "Pull")

        assertEquals(listOf("Push*", "Pull"), viewModel.shown)
        assertEquals(
            listOf("Push", "Pull", "Push", "Pull", "Push", "Pull"),
            viewModel.state.comingUp
        )
        assertFalse(viewModel.state.saveFailed)
    }

    @Test
    fun `the add buttons are A to Z and a reorder doesn't move them`() = test {
        playlists.show("pull", "Push", "Legs")
        val viewModel = watched()
        val buttons = listOf("Legs", "pull", "Push")
        assertEquals(buttons, viewModel.state.playlists.map { it.name })
        assertEquals("id of Legs", viewModel.state.playlists.first().id)

        viewModel.movePlace("item 0", "item 2")
        viewModel.saveOrder()

        assertEquals(buttons, viewModel.state.playlists.map { it.name })
    }

    @Test
    fun `a drag moves the list and what is coming up before saving`() = test {
        val viewModel = opened()

        viewModel.movePlace("item 2", "item 1")

        assertEquals(listOf("Push*", "Legs", "Pull"), viewModel.shown)
        assertEquals(listOf("Push", "Legs", "Pull"), viewModel.state.comingUp.take(3))
        assertEquals(emptyList<String>(), playlists.rotationEdits)

        viewModel.saveOrder()

        assertEquals(listOf("reorder item 0, item 2, item 1"), playlists.rotationEdits)
    }

    @Test
    fun `releasing without a move saves nothing`() = test {
        val viewModel = opened()

        viewModel.movePlace("item 0", "item 0")
        viewModel.saveOrder()

        assertEquals(emptyList<String>(), playlists.rotationEdits)
    }

    @Test
    fun `two quick drags with slow saves keep the last`() = test {
        val viewModel = opened()
        hold()

        viewModel.movePlace("item 0", "item 2")
        viewModel.saveOrder()
        viewModel.movePlace("item 1", "item 0")
        viewModel.saveOrder()
        release()

        assertEquals(
            listOf("reorder item 1, item 2, item 0", "reorder item 2, item 0, item 1"),
            playlists.rotationEdits
        )
        assertEquals(listOf("Legs", "Push*", "Pull"), viewModel.shown)
    }

    @Test
    fun `add, remove and make next while an order is saving`() = test {
        val viewModel = opened()
        hold()
        viewModel.movePlace("item 2", "item 0")
        viewModel.saveOrder()

        viewModel.add("id of Pull")
        viewModel.remove("item 1")
        viewModel.makeNext("item 2")
        release()

        assertEquals(
            listOf(
                "reorder item 2, item 0, item 1",
                "add id of Pull",
                "remove item 1",
                "next item 2"
            ),
            playlists.rotationEdits
        )
        assertEquals(listOf("Legs*", "Push", "Pull"), viewModel.shown)
    }

    @Test
    fun `leaving mid-save still saves`() = test {
        playlists.show("Push", "Pull")
        val store = ViewModelStore()
        val viewModel = viewModel()
        store.put("rotation", viewModel)
        backgroundScope.launch(dispatcher) { viewModel.uiState.collect {} }
        hold()

        viewModel.movePlace("item 1", "item 0")
        viewModel.saveOrder()
        viewModel.remove("item 0")
        store.clear()
        release()

        assertEquals(listOf("reorder item 1, item 0", "remove item 0"), playlists.rotationEdits)
    }

    @Test
    fun `an order that can't be saved goes back to the saved one`() = test {
        val viewModel = opened()
        playlists.failing = true

        viewModel.movePlace("item 2", "item 0")
        viewModel.saveOrder()

        assertEquals(listOf("Push*", "Pull", "Legs"), viewModel.shown)
        assertEquals("Push", viewModel.state.comingUp.first())
        assertTrue(viewModel.state.saveFailed)
    }

    @Test
    fun `a failed add, remove or make next says so until the next change`() = test {
        val viewModel = opened()
        val changes = listOf<() -> Unit>(
            { viewModel.add("id of Pull") },
            { viewModel.remove("item 1") },
            { viewModel.makeNext("item 1") }
        )

        changes.forEach { change ->
            playlists.failing = true
            change()
            assertTrue(viewModel.state.saveFailed)
            assertEquals(listOf("Push*", "Pull", "Legs"), viewModel.shown)

            playlists.failing = false
            viewModel.movePlace("item 1", "item 1")
            viewModel.movePlace("item 1", "item 2")
            assertFalse(viewModel.state.saveFailed)
            viewModel.movePlace("item 2", "item 1")
        }
    }

    @Test
    fun `make next on the next one leaves it next`() = test {
        val viewModel = opened()

        viewModel.makeNext("item 0")

        assertEquals(listOf("Push*", "Pull", "Legs"), viewModel.shown)
    }

    @Test
    fun `going back before the first tap shows on the page is still saved`() = test {
        val viewModel = opened()
        playlists.publishing = false

        viewModel.makeNext("item 1")
        viewModel.makeNext("item 0")

        assertEquals(listOf("next item 1", "next item 0"), playlists.rotationEdits)
    }

    @Test
    fun `going back to the next one while another is saving is saved`() = test {
        val viewModel = opened()
        hold()

        viewModel.makeNext("item 1")
        viewModel.makeNext("item 0")
        release()

        assertEquals(listOf("next item 1", "next item 0"), playlists.rotationEdits)
        assertEquals(listOf("Push*", "Pull", "Legs"), viewModel.shown)
    }

    @Test
    fun `up and down move one place, not past the ends`() = test {
        val viewModel = opened()

        viewModel.move("item 0", up = true)
        viewModel.move("item 2", up = false)
        assertEquals(emptyList<String>(), playlists.rotationEdits)

        viewModel.move("item 2", up = true)
        assertEquals(listOf("Push*", "Legs", "Pull"), viewModel.shown)
    }

    @Test
    fun `removing one copy of a repeat leaves the other`() = test {
        playlists.show("Push", "Pull")
        playlists.showRotation("Push", "Pull", "Push", next = 2)
        val viewModel = watched()

        viewModel.remove("item 0")

        assertEquals(listOf("Pull", "Push*"), viewModel.shown)
    }
}
