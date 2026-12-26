package com.luna.workoutjournal.ui.playlists

import com.luna.workoutjournal.data.FakeExerciseRepository
import com.luna.workoutjournal.data.FakePlaylistRepository
import com.luna.workoutjournal.data.PlaylistDetail
import com.luna.workoutjournal.data.PlaylistEntry
import com.luna.workoutjournal.domain.Exercise
import com.luna.workoutjournal.domain.NameCheck
import com.luna.workoutjournal.domain.Plan
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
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

/** Holds what it is given until a test runs it, in whichever order. */
private class HeldDispatcher : CoroutineDispatcher() {
    val held = mutableListOf<Runnable>()

    override fun dispatch(context: CoroutineContext, block: Runnable) {
        held += block
    }

    fun runNewestFirst() {
        while (held.isNotEmpty()) held.removeAt(held.lastIndex).run()
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class PickerViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val playlists = FakePlaylistRepository()
    private val exercises = FakeExerciseRepository()
    private val appScope = CoroutineScope(dispatcher)

    private fun exercise(id: String, name: String, muscle: String, share: Int? = 0) =
        Exercise(id, name, muscle, share, isCustom = false)

    private val bench = exercise("bench", "Bench Press", "chest")
    private val curl = exercise("curl", "Barbell Curl", "biceps")
    private val crunches = exercise("crunches", "Crunches", "abdominals", share = null)
    private val facePull = exercise("face-pull", "Face Pull", "shoulders")

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun test(body: suspend TestScope.() -> Unit) = runTest(dispatcher) { body() }

    private fun TestScope.opened(
        search: CoroutineDispatcher = dispatcher,
        list: List<Exercise> = listOf(bench, curl, crunches, facePull)
    ): PickerViewModel {
        playlists.showPage(
            PlaylistDetail(
                "pull",
                "Pull day",
                listOf(PlaylistEntry("face-pull", "Face Pull", 0, Plan()))
            )
        )
        exercises.show(*list.toTypedArray())
        val viewModel = PickerViewModel("pull", playlists, exercises, appScope, search)
        backgroundScope.launch(dispatcher) { viewModel.uiState.collect {} }
        return viewModel
    }

    private val PickerViewModel.state get() = uiState.value

    private val PickerViewModel.names get() = state.results.map { it.name }

    @Test
    fun `yours come first and stay where they are`() = test {
        exercises.usedIds.value = setOf("face-pull")
        val viewModel = opened()

        exercises.usedIds.value = setOf("curl")
        viewModel.search("")

        assertEquals("Face Pull", viewModel.names.first())
        assertEquals(setOf("face-pull"), viewModel.state.added)
    }

    @Test
    fun `the muscles are those in the list`() = test {
        val viewModel = opened()

        assertEquals(listOf("abdominals", "biceps", "chest", "shoulders"), viewModel.state.muscles)
    }

    @Test
    fun `ticks survive a search and a filter and keep their order`() = test {
        val viewModel = opened()

        viewModel.toggle("curl")
        viewModel.toggle("bench")
        viewModel.search("bench")
        viewModel.filter("chest")

        assertEquals(listOf("Bench Press"), viewModel.names)
        assertEquals(listOf("curl", "bench"), viewModel.state.ticked)

        viewModel.search("")
        viewModel.filter(null)

        assertEquals(4, viewModel.names.size)
        assertEquals(listOf("curl", "bench"), viewModel.state.ticked)
    }

    @Test
    fun `search runs on its own dispatcher and only the newest counts`() = test {
        val search = HeldDispatcher()
        val viewModel = opened(search)

        assertTrue(viewModel.state.loading)
        search.runNewestFirst()
        assertEquals(4, viewModel.names.size)

        viewModel.search("bench")
        viewModel.search("curl")
        assertEquals(4, viewModel.names.size)
        search.runNewestFirst()

        assertEquals(listOf("Barbell Curl"), viewModel.names)
    }

    @Test
    fun `an unknown share asks, and cancel leaves it unticked`() = test {
        val viewModel = opened()

        viewModel.toggle("crunches")

        assertEquals("crunches", viewModel.state.askingShareFor)
        assertTrue(viewModel.state.ticked.isEmpty())

        viewModel.cancelShare()

        assertNull(viewModel.state.askingShareFor)
        assertTrue(viewModel.state.ticked.isEmpty())
    }

    @Test
    fun `an answer ticks it and unticking forgets the answer`() = test {
        val viewModel = opened()

        viewModel.toggle("crunches")
        viewModel.answerShare(50)
        assertEquals(listOf("crunches"), viewModel.state.ticked)

        viewModel.toggle("crunches")
        viewModel.toggle("bench")
        viewModel.add()

        assertEquals(listOf("bench") to emptyMap<String, Int>(), exercises.adds.single())
    }

    @Test
    fun `adding passes the order ticked and the answers, then goes back once`() = test {
        val viewModel = opened()
        viewModel.toggle("curl")
        viewModel.toggle("crunches")
        viewModel.answerShare(65)

        viewModel.add()

        assertEquals(
            listOf("curl", "crunches") to mapOf("crunches" to 65),
            exercises.adds.single()
        )
        assertTrue(viewModel.state.goBack)
        viewModel.wentBack()
        assertFalse(viewModel.state.goBack)
    }

    @Test
    fun `already added can't be ticked`() = test {
        val viewModel = opened()

        viewModel.toggle("face-pull")

        assertEquals(setOf("face-pull"), viewModel.state.added)
        assertTrue(viewModel.state.ticked.isEmpty())
    }

    @Test
    fun `a double tap on Add adds once`() = test {
        val viewModel = opened()
        viewModel.toggle("bench")
        exercises.gate = CompletableDeferred()

        viewModel.add()
        viewModel.add()
        exercises.gate?.complete(Unit)
        viewModel.add()

        assertEquals(1, exercises.adds.size)
    }

    @Test
    fun `a failed save keeps the ticks`() = test {
        val viewModel = opened()
        viewModel.toggle("bench")
        exercises.failing = true

        viewModel.add()

        assertTrue(viewModel.state.saveFailed)
        assertFalse(viewModel.state.goBack)
        assertFalse(viewModel.state.saving)
        assertEquals(listOf("bench"), viewModel.state.ticked)

        exercises.failing = false
        viewModel.add()

        assertTrue(viewModel.state.goBack)
    }

    @Test
    fun `an empty list offers no new exercise, then Try again loads it`() = test {
        val viewModel = opened(list = emptyList())
        exercises.builtIn = listOf(bench)

        assertTrue(viewModel.state.listEmpty)
        assertFalse(viewModel.state.canCreate)
        viewModel.newExercise()
        assertNull(viewModel.state.own)

        viewModel.loadList()

        assertFalse(viewModel.state.listEmpty)
        assertTrue(viewModel.state.canCreate)
        assertEquals(listOf("Bench Press"), viewModel.names)
    }

    @Test
    fun `a failed Try again says so and can be tried again`() = test {
        val viewModel = opened(list = emptyList())
        exercises.failing = true

        viewModel.loadList()

        assertTrue(viewModel.state.loadFailed)
        assertTrue(viewModel.state.listEmpty)

        exercises.failing = false
        exercises.builtIn = listOf(bench)
        viewModel.loadList()

        assertFalse(viewModel.state.loadFailed)
        assertEquals(2, exercises.loads)
        assertFalse(viewModel.state.listEmpty)
    }

    @Test
    fun `an own exercise starts from the search and comes back ticked`() = test {
        val viewModel = opened()
        viewModel.toggle("bench")
        viewModel.filter("chest")
        viewModel.search(" Sled push ")

        viewModel.newExercise()
        assertEquals("Sled push", viewModel.state.own?.name)
        viewModel.ownMuscle("quadriceps")
        viewModel.ownUsesBodyWeight(false)
        viewModel.saveOwn("Sled push")

        val created = exercises.creates.single()
        assertEquals(0, created.sharePercent)
        assertEquals("quadriceps", created.muscle)
        assertNull(viewModel.state.own)
        assertEquals(listOf("bench", created.id), viewModel.state.ticked)
        // The chest filter would have hidden it.
        assertNull(viewModel.state.muscle)
        assertEquals(listOf("Sled push"), viewModel.names)
    }

    @Test
    fun `using body weight asks the share, and cancel unanswers`() = test {
        val viewModel = opened()
        viewModel.newExercise()
        viewModel.ownMuscle("chest")

        viewModel.ownUsesBodyWeight(true)
        assertTrue(viewModel.state.askingOwnShare)
        viewModel.cancelShare()
        assertNull(viewModel.state.own?.usesBodyWeight)
        viewModel.saveOwn("Ring dip")
        assertTrue(exercises.creates.isEmpty())

        viewModel.ownUsesBodyWeight(true)
        viewModel.answerShare(65)
        assertFalse(viewModel.state.askingOwnShare)
        viewModel.saveOwn("Ring dip")

        assertEquals(65, exercises.creates.single().sharePercent)
    }

    @Test
    fun `a taken name or a failed save keeps the form`() = test {
        val viewModel = opened()
        viewModel.newExercise()
        viewModel.ownMuscle("chest")
        viewModel.ownUsesBodyWeight(false)

        viewModel.saveOwn("bench press")

        assertEquals(NameCheck.Taken("Bench Press"), viewModel.state.own?.problem)

        viewModel.ownName("Floor press")
        assertNull(viewModel.state.own?.problem)
        exercises.failing = true
        viewModel.saveOwn("Floor press")

        assertEquals(true, viewModel.state.own?.failed)
        assertEquals("Floor press", viewModel.state.own?.name)
        assertEquals("chest", viewModel.state.own?.muscle)
        assertTrue(viewModel.state.ticked.isEmpty())
    }

    @Test
    fun `a double tap on Save creates once`() = test {
        val viewModel = opened()
        viewModel.newExercise()
        viewModel.ownMuscle("chest")
        viewModel.ownUsesBodyWeight(false)
        exercises.gate = CompletableDeferred()

        viewModel.saveOwn("Floor press")
        viewModel.saveOwn("Floor press")
        exercises.gate?.complete(Unit)

        assertEquals(1, exercises.creates.size)
    }
}
