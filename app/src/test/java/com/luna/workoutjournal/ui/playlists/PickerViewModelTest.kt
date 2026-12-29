package com.luna.workoutjournal.ui.playlists

import com.luna.workoutjournal.data.FakeExerciseRepository
import com.luna.workoutjournal.data.FakePlaylistRepository
import com.luna.workoutjournal.data.FakeResultRepository
import com.luna.workoutjournal.data.FakeWorkoutRepository
import com.luna.workoutjournal.data.PlaylistDetail
import com.luna.workoutjournal.data.PlaylistEntry
import com.luna.workoutjournal.domain.Exercise
import com.luna.workoutjournal.domain.Movement
import com.luna.workoutjournal.domain.NameCheck
import com.luna.workoutjournal.domain.Plan
import com.luna.workoutjournal.domain.WorkoutDetail
import com.luna.workoutjournal.domain.WorkoutExercise
import com.luna.workoutjournal.ui.navigation.PickerTarget
import com.luna.workoutjournal.ui.past.PickedExercises
import com.luna.workoutjournal.ui.workout.WorkoutQueue
import java.time.LocalDate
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
    private val workouts = FakeWorkoutRepository()
    private val queue = WorkoutQueue(appScope)
    private val results = FakeResultRepository()
    private val picked = PickedExercises()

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
        val viewModel = PickerViewModel(
            PickerTarget.Playlist("pull"),
            playlists,
            exercises,
            workouts,
            queue,
            appScope,
            results,
            picked,
            search
        )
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
    fun `muscles are added to the filter and tapped again to leave it`() = test {
        val viewModel = opened()

        viewModel.toggleMuscle("chest")
        viewModel.toggleMuscle("biceps")
        assertEquals(listOf("Barbell Curl", "Bench Press"), viewModel.names)

        viewModel.toggleMuscle("chest")
        assertEquals(setOf("biceps"), viewModel.state.muscles)

        viewModel.clearMuscles()
        assertEquals(4, viewModel.names.size)
    }

    @Test
    fun `muscles tapped before the list is shown are all kept`() = test {
        val search = HeldDispatcher()
        val viewModel = opened(search)

        viewModel.toggleMuscle("chest")
        viewModel.toggleMuscle("biceps")
        search.runNewestFirst()

        assertEquals(setOf("chest", "biceps"), viewModel.state.muscles)
        assertEquals(listOf("Barbell Curl", "Bench Press"), viewModel.names)
    }

    @Test
    fun `ticks survive a search and a filter and keep their order`() = test {
        val viewModel = opened()

        viewModel.toggle("curl")
        viewModel.toggle("bench")
        viewModel.search("bench")
        viewModel.toggleMuscle("chest")

        assertEquals(listOf("Bench Press"), viewModel.names)
        assertEquals(listOf("curl", "bench"), viewModel.state.ticked)

        viewModel.search("")
        viewModel.clearMuscles()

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

        assertEquals(listOf("bench") to emptyMap<String, Int>(), playlists.adds.single())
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
            playlists.adds.single()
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
        playlists.gate = CompletableDeferred()

        viewModel.add()
        viewModel.add()
        playlists.gate?.complete(Unit)
        viewModel.add()

        assertEquals(1, playlists.adds.size)
    }

    @Test
    fun `a failed save keeps the ticks`() = test {
        val viewModel = opened()
        viewModel.toggle("bench")
        playlists.failing = true

        viewModel.add()

        assertTrue(viewModel.state.saveFailed)
        assertFalse(viewModel.state.goBack)
        assertFalse(viewModel.state.saving)
        assertEquals(listOf("bench"), viewModel.state.ticked)

        playlists.failing = false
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
        viewModel.toggleMuscle("chest")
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
        assertTrue(viewModel.state.muscles.isEmpty())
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

    private suspend fun TestScope.openedFor(
        target: PickerTarget,
        list: List<Exercise> = listOf(bench, curl, crunches, facePull)
    ): PickerViewModel {
        workouts.detail.emit(
            WorkoutDetail(
                "workout",
                "Pull day",
                LocalDate.of(2026, 12, 26),
                lastActivity = 0,
                bodyWeightGrams = null,
                earlierVolumes = emptyList(),
                exercises = listOf(
                    WorkoutExercise(
                        "face-pull",
                        "Face Pull",
                        0,
                        Plan(),
                        90,
                        emptyList(),
                        emptyList()
                    )
                )
            )
        )
        exercises.show(*list.toTypedArray())
        val viewModel =
            PickerViewModel(
                target,
                playlists,
                exercises,
                workouts,
                queue,
                appScope,
                results,
                picked,
                dispatcher
            )
        backgroundScope.launch(dispatcher) { viewModel.uiState.collect {} }
        return viewModel
    }

    private val today = PickerTarget.Today("workout")
    private val swap = PickerTarget.Swap("workout", "face-pull")

    @Test
    fun `adding to today keeps the ticked order`() = test {
        val viewModel = openedFor(today)
        assertEquals(setOf("face-pull"), viewModel.state.added)
        viewModel.toggle("face-pull")
        viewModel.toggle("curl")
        viewModel.toggle("bench")

        viewModel.add()

        assertEquals(listOf("addExercises workout [curl, bench] {}"), workouts.writes)
        assertTrue(playlists.adds.isEmpty())
        assertTrue(viewModel.state.goBack)
    }

    private val barbellRow = exercise("row", "Barbell Row", "middle back")
    private val cableRow = exercise("cable-row", "Cable Rows", "lats")
    private val shrug = exercise("shrug", "Back Shrug", "middle back")
    private val rows = listOf(barbellRow, cableRow, shrug, curl)
    private val swapRow = PickerTarget.Swap("workout", "row")

    @Test
    fun `a swap starts on the muscle, the same movement first, then from others`() = test {
        val viewModel = openedFor(swapRow, rows)

        assertEquals(setOf("middle back"), viewModel.state.muscles)
        assertEquals(listOf("Barbell Row", "Cable Rows", "Back Shrug"), viewModel.names)
        assertEquals(
            mapOf(
                "cable-row" to PickerHeading.Others(Movement.Row),
                "shrug" to PickerHeading.Rest("middle back")
            ),
            viewModel.state.headings
        )
    }

    @Test
    fun `the rest is still headed with no others to offer`() = test {
        val viewModel = openedFor(swapRow, listOf(barbellRow, shrug, curl))

        assertEquals(listOf("Barbell Row", "Back Shrug"), viewModel.names)
        assertEquals(
            mapOf("shrug" to PickerHeading.Rest("middle back")),
            viewModel.state.headings
        )
    }

    @Test
    fun `a swap's muscle can be taken off and more added`() = test {
        val viewModel = openedFor(swapRow, rows)

        viewModel.toggleMuscle("middle back")

        assertTrue(viewModel.state.muscles.isEmpty())
        assertEquals(
            listOf("Barbell Row", "Cable Rows", "Back Shrug", "Barbell Curl"),
            viewModel.names
        )
        assertTrue(viewModel.state.headings.isEmpty())
    }

    private fun PickerViewModel.create(name: String, muscle: String) {
        newExercise()
        ownMuscle(muscle)
        ownUsesBodyWeight(false)
        saveOwn(name)
    }

    @Test
    fun `an own exercise listed with the others keeps a swap's filter`() = test {
        val viewModel = openedFor(swapRow, rows)

        viewModel.create("Seated row", "lats")

        assertEquals(setOf("middle back"), viewModel.state.muscles)
        assertTrue("Seated row" in viewModel.names)
    }

    @Test
    fun `an own exercise a swap's filter would hide clears it`() = test {
        val viewModel = openedFor(swapRow, rows)

        viewModel.create("Straight arm push", "lats")

        assertTrue(viewModel.state.muscles.isEmpty())
        assertTrue("Straight arm push" in viewModel.names)
    }

    @Test
    fun `adding has no filter or headings`() = test {
        val viewModel = openedFor(today, rows)

        assertTrue(viewModel.state.muscles.isEmpty())
        assertTrue(viewModel.state.headings.isEmpty())
    }

    @Test
    fun `a swap ticks one, and ticking another replaces it`() = test {
        val viewModel = openedFor(swap)
        assertEquals(setOf("face-pull"), viewModel.state.added)

        viewModel.toggle("curl")
        viewModel.toggle("bench")
        assertEquals(listOf("bench"), viewModel.state.ticked)

        viewModel.toggle("bench")
        assertTrue(viewModel.state.ticked.isEmpty())

        viewModel.toggle("curl")
        viewModel.add()

        assertEquals(listOf("swapExercise workout face-pull curl {}"), workouts.writes)
        assertTrue(viewModel.state.goBack)
    }

    @Test
    fun `a swap asks an unknown share, and only an answer replaces the tick`() = test {
        val viewModel = openedFor(swap)
        viewModel.toggle("bench")

        viewModel.toggle("crunches")
        assertEquals("crunches", viewModel.state.askingShareFor)
        viewModel.cancelShare()
        assertEquals(listOf("bench"), viewModel.state.ticked)

        viewModel.toggle("crunches")
        viewModel.answerShare(30)
        assertEquals(listOf("crunches"), viewModel.state.ticked)

        viewModel.add()

        assertEquals(
            listOf("swapExercise workout face-pull crunches {crunches=30}"),
            workouts.writes
        )
    }

    @Test
    fun `an own exercise replaces a swap's tick`() = test {
        val viewModel = openedFor(swap)
        viewModel.toggle("bench")
        viewModel.newExercise()
        viewModel.ownMuscle("chest")
        viewModel.ownUsesBodyWeight(false)

        viewModel.saveOwn("Floor press")

        assertEquals(listOf("id of Floor press"), viewModel.state.ticked)
    }

    @Test
    fun `a double tap swaps once`() = test {
        val viewModel = openedFor(swap)
        viewModel.toggle("bench")
        workouts.gate = CompletableDeferred()

        viewModel.add()
        viewModel.add()
        workouts.gate?.complete(Unit)
        viewModel.add()

        assertEquals(listOf("swapExercise workout face-pull bench {}"), workouts.writes)
    }

    @Test
    fun `a failed or refused swap keeps the tick`() = test {
        val viewModel = openedFor(swap)
        viewModel.toggle("bench")
        workouts.failing = true

        viewModel.add()

        assertTrue(viewModel.state.saveFailed)
        assertFalse(viewModel.state.goBack)
        assertEquals(listOf("bench"), viewModel.state.ticked)

        workouts.failing = false
        workouts.refusing = true
        viewModel.add()

        assertTrue(viewModel.state.saveFailed)
        assertFalse(viewModel.state.goBack)
        assertEquals(listOf("bench"), viewModel.state.ticked)

        workouts.refusing = false
        viewModel.add()

        assertTrue(viewModel.state.goBack)
    }

    @Test
    fun `a swap waits for the sets saved before it`() = test {
        val viewModel = openedFor(swap)
        viewModel.toggle("bench")
        val saving = CompletableDeferred<Unit>()
        queue.submit { saving.await() }

        viewModel.add()
        assertTrue(workouts.writes.isEmpty())
        saving.complete(Unit)

        assertEquals(1, workouts.writes.size)
    }

    private val past = PickerTarget.Past("added", 20_000, setOf("face-pull"))

    @Test
    fun `picking for a past day leaves the exercises and shares, saving nothing`() = test {
        val viewModel = openedFor(past)
        assertEquals(setOf("face-pull"), viewModel.state.added)
        viewModel.toggle("face-pull")
        viewModel.toggle("curl")
        viewModel.toggle("crunches")
        viewModel.answerShare(65)

        viewModel.add()

        val picks = picked.take("added")!!
        assertEquals(listOf("curl", "crunches"), picks.exercises.map { it.exerciseId })
        assertEquals(mapOf("crunches" to 65), picks.shares)
        assertEquals(listOf(LocalDate.ofEpochDay(20_000)), results.datesAsked)
        assertTrue(viewModel.state.goBack)
        assertTrue(workouts.writes.isEmpty())
        assertTrue(playlists.adds.isEmpty())
        assertNull(picked.take("added"))
    }

    @Test
    fun `a failed read for a past day is said, and can be tried again`() = test {
        val viewModel = openedFor(past)
        viewModel.toggle("curl")
        results.failing = true

        viewModel.add()

        assertTrue(viewModel.state.saveFailed)
        assertFalse(viewModel.state.goBack)
        assertEquals(listOf("curl"), viewModel.state.ticked)
        assertNull(picked.take("added"))

        results.failing = false
        viewModel.add()

        assertTrue(viewModel.state.goBack)
    }

    private val cableCurl = Exercise("cable", "Cable Curl", "biceps", 50, isCustom = true)

    private fun TestScope.editing(exercise: Exercise = cableCurl): PickerViewModel {
        val viewModel = opened(list = listOf(bench, curl, exercise))
        viewModel.editOwn(exercise.id)
        return viewModel
    }

    @Test
    fun `an edit opens filled in, and an unknown share unanswered`() = test {
        val viewModel = editing()

        assertEquals(
            OwnForm("Cable Curl", "biceps", true, 50, editing = "cable"),
            viewModel.state.own
        )

        viewModel.closeOwn()
        exercises.show(cableCurl.copy(sharePercent = 0))
        viewModel.editOwn("cable")
        assertEquals(false, viewModel.state.own?.usesBodyWeight)

        viewModel.closeOwn()
        exercises.show(cableCurl.copy(sharePercent = null))
        viewModel.editOwn("cable")
        assertNull(viewModel.state.own?.usesBodyWeight)
        assertNull(viewModel.state.own?.sharePercent)
    }

    @Test
    fun `a double tap on Save edits once and ticks nothing`() = test {
        val viewModel = editing()
        viewModel.toggle("bench")
        exercises.gate = CompletableDeferred()

        viewModel.saveOwn("Rope curl")
        viewModel.saveOwn("Rope curl")
        exercises.gate?.complete(Unit)

        assertEquals(
            listOf(Exercise("cable", "Rope curl", "biceps", 50, isCustom = true)),
            exercises.edits
        )
        assertTrue(exercises.creates.isEmpty())
        assertNull(viewModel.state.own)
        assertFalse(viewModel.state.saving)
        assertEquals(listOf("bench"), viewModel.state.ticked)
    }

    @Test
    fun `an edit of a ticked one leaves it ticked`() = test {
        val viewModel = opened(list = listOf(bench, cableCurl))
        viewModel.toggle("cable")
        viewModel.editOwn("cable")

        viewModel.saveOwn("Rope curl")

        assertEquals(listOf("cable"), viewModel.state.ticked)
    }

    @Test
    fun `a taken or blank name or a failed save keeps the edit`() = test {
        val viewModel = editing()

        viewModel.saveOwn("bench press")
        assertEquals(NameCheck.Taken("Bench Press"), viewModel.state.own?.problem)

        viewModel.saveOwn("  ")
        assertEquals(NameCheck.Blank, viewModel.state.own?.problem)
        assertEquals("  ", viewModel.state.own?.name)

        exercises.failing = true
        viewModel.saveOwn("Rope curl")

        assertEquals(true, viewModel.state.own?.failed)
        assertEquals("Rope curl", viewModel.state.own?.name)
        assertEquals("cable", viewModel.state.own?.editing)
        assertFalse(viewModel.state.saving)
        assertTrue(exercises.edits.isEmpty())
    }

    @Test
    fun `an edit of one deleted meanwhile closes the sheet`() = test {
        val viewModel = editing()
        exercises.show(bench)

        viewModel.saveOwn("Rope curl")

        assertNull(viewModel.state.own)
        assertFalse(viewModel.state.saving)
        assertTrue(viewModel.state.ticked.isEmpty())
        assertTrue(exercises.edits.isEmpty())
    }

    @Test
    fun `cancelling an edit's share question puts back the old answer`() = test {
        val viewModel = editing()

        viewModel.ownUsesBodyWeight(true)
        assertTrue(viewModel.state.askingOwnShare)
        viewModel.cancelShare()

        assertEquals(true, viewModel.state.own?.usesBodyWeight)
        assertEquals(50, viewModel.state.own?.sharePercent)

        viewModel.ownUsesBodyWeight(false)
        viewModel.ownUsesBodyWeight(true)
        viewModel.cancelShare()

        assertEquals(false, viewModel.state.own?.usesBodyWeight)
        assertEquals(0, viewModel.state.own?.sharePercent)
    }

    @Test
    fun `an edit clears only a filter without the new muscle`() = test {
        val viewModel = editing()
        viewModel.closeOwn()
        viewModel.toggleMuscle("biceps")
        viewModel.toggleMuscle("chest")
        viewModel.editOwn("cable")
        viewModel.ownMuscle("chest")

        viewModel.saveOwn("Cable Curl")

        assertEquals(setOf("biceps", "chest"), viewModel.state.muscles)

        viewModel.editOwn("cable")
        viewModel.ownMuscle("lats")
        viewModel.saveOwn("Cable Curl")

        assertTrue(viewModel.state.muscles.isEmpty())
    }

    @Test
    fun `a rename a swap's filter would hide clears it`() = test {
        val mine = Exercise("mine", "Seated row", "lats", 0, isCustom = true)
        val viewModel = openedFor(swapRow, rows + mine)

        viewModel.editOwn("mine")
        viewModel.saveOwn("Cable row")

        assertEquals(setOf("middle back"), viewModel.state.muscles)

        viewModel.editOwn("mine")
        viewModel.saveOwn("Straight arm push")

        assertTrue(viewModel.state.muscles.isEmpty())
        assertTrue("Straight arm push" in viewModel.names)
    }

    @Test
    fun `your own can be changed in a list, today and a swap, but not a past day`() = test {
        assertTrue(opened().state.canChangeOwn)
        assertTrue(openedFor(today).state.canChangeOwn)
        assertTrue(openedFor(swap).state.canChangeOwn)
        val past = openedFor(past, listOf(cableCurl))

        assertFalse(past.state.canChangeOwn)
        past.editOwn("cable")
        assertNull(past.state.own)
    }

    private fun TestScope.withCable(playlistNames: List<String> = listOf("Arms")): PickerViewModel {
        exercises.playlists = mapOf("cable" to playlistNames)
        return opened(list = listOf(bench, curl, cableCurl))
    }

    @Test
    fun `the playlists in the delete question are listed in words`() = test {
        fun names(vararg names: String) =
            playlistNames(names.toList(), "%1\$s and %2\$s", "%1\$s, and %2\$d more")

        assertEquals("Arms", names("Arms"))
        assertEquals("Arms and Pull day", names("Arms", "Pull day"))
        assertEquals("A, B, C, D and E", names("A", "B", "C", "D", "E"))
        assertEquals("A, B, C, D, E, and 3 more", names("A", "B", "C", "D", "E", "F", "G", "H"))
    }

    @Test
    fun `asking to delete names it and its playlists, and cancel keeps it`() = test {
        val viewModel = withCable(listOf("Arms", "Pull day"))

        viewModel.askDelete("cable")

        assertEquals(
            DeleteQuestion("cable", "Cable Curl", listOf("Arms", "Pull day")),
            viewModel.state.deleting
        )
        viewModel.cancelDelete()
        assertNull(viewModel.state.deleting)
        assertTrue(exercises.deletes.isEmpty())
    }

    @Test
    fun `playlists that can't be read ask nothing and say so`() = test {
        val viewModel = withCable()
        exercises.failing = true

        viewModel.askDelete("cable")

        assertNull(viewModel.state.deleting)
        assertTrue(viewModel.state.askFailed)

        exercises.failing = false
        viewModel.askDelete("cable")

        assertFalse(viewModel.state.askFailed)
        assertEquals("cable", viewModel.state.deleting?.id)
    }

    @Test
    fun `a failed delete keeps the exercise and its tick`() = test {
        val viewModel = withCable()
        viewModel.toggle("cable")
        viewModel.askDelete("cable")
        exercises.failing = true

        viewModel.delete()

        assertTrue(viewModel.state.saveFailed)
        assertFalse(viewModel.state.removing)
        assertNull(viewModel.state.deleting)
        assertEquals(listOf("cable"), viewModel.state.ticked)
        assertTrue("Cable Curl" in viewModel.names)
    }

    @Test
    fun `deleting unticks it and forgets its share`() = test {
        val unanswered = cableCurl.copy(sharePercent = null)
        val viewModel = opened(list = listOf(bench, unanswered))
        viewModel.toggle("cable")
        viewModel.answerShare(65)
        viewModel.toggle("bench")
        viewModel.askDelete("cable")

        viewModel.delete()

        assertEquals(listOf("cable"), exercises.deletes)
        assertEquals(listOf("bench"), viewModel.state.ticked)
        assertFalse("Cable Curl" in viewModel.names)
        viewModel.add()
        assertEquals(listOf("bench") to emptyMap<String, Int>(), playlists.adds.single())
    }

    @Test
    fun `a ticked exercise that disappears from the list is unticked`() = test {
        val viewModel = openedFor(swap, listOf(bench, cableCurl))
        viewModel.toggle("cable")

        exercises.show(bench)

        assertTrue(viewModel.state.ticked.isEmpty())
        viewModel.add()
        assertTrue(workouts.writes.isEmpty())
    }

    @Test
    fun `a ticked exercise the search hides stays ticked`() = test {
        val viewModel = withCable()
        viewModel.toggle("cable")

        viewModel.search("bench")

        assertEquals(listOf("cable"), viewModel.state.ticked)
    }

    @Test
    fun `a double tap deletes once, and Add is off meanwhile`() = test {
        val viewModel = withCable()
        viewModel.toggle("bench")
        viewModel.askDelete("cable")
        exercises.gate = CompletableDeferred()

        viewModel.delete()
        viewModel.delete()
        assertTrue(viewModel.state.removing)
        viewModel.add()
        assertTrue(playlists.adds.isEmpty())
        exercises.gate?.complete(Unit)

        assertEquals(1, exercises.deleteCalls)
        assertFalse(viewModel.state.removing)
        viewModel.add()
        assertEquals(1, playlists.adds.size)
    }

    @Test
    fun `nothing is asked for a past day`() = test {
        val viewModel = openedFor(past, listOf(cableCurl))

        viewModel.askDelete("cable")

        assertNull(viewModel.state.deleting)
    }

    @Test
    fun `swapping out a deleted exercise keeps its filter and headings`() = test {
        val own = Exercise("row", "My Row", "middle back", 0, isCustom = true)
        exercises.show(own)
        exercises.deleteOwn("row")

        val viewModel = openedFor(swapRow, listOf(cableRow, shrug, curl))

        assertEquals(setOf("middle back"), viewModel.state.muscles)
        assertEquals(
            mapOf(
                "cable-row" to PickerHeading.Others(Movement.Row),
                "shrug" to PickerHeading.Rest("middle back")
            ),
            viewModel.state.headings
        )
    }

    @Test
    fun `the unread playlists message goes on Edit, Create and Add`() = test {
        val viewModel = withCable()
        viewModel.toggle("bench")
        fun fail() {
            exercises.failing = true
            viewModel.askDelete("cable")
            assertTrue(viewModel.state.askFailed)
            exercises.failing = false
        }

        fail()
        viewModel.editOwn("cable")
        assertFalse(viewModel.state.askFailed)
        viewModel.closeOwn()

        fail()
        viewModel.newExercise()
        assertFalse(viewModel.state.askFailed)
        viewModel.closeOwn()

        fail()
        viewModel.add()
        assertFalse(viewModel.state.askFailed)
    }
}
