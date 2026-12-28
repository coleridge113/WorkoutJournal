package com.luna.workoutjournal.ui.playlists

import androidx.lifecycle.ViewModelStore
import com.luna.workoutjournal.data.AppSettings
import com.luna.workoutjournal.data.FakeExerciseRepository
import com.luna.workoutjournal.data.FakePlaylistRepository
import com.luna.workoutjournal.data.FakeResultRepository
import com.luna.workoutjournal.data.FakeSettingsRepository
import com.luna.workoutjournal.data.FakeWorkoutRepository
import com.luna.workoutjournal.data.PlaylistDetail
import com.luna.workoutjournal.data.PlaylistEntry
import com.luna.workoutjournal.domain.DEFAULT_REST_SECONDS
import com.luna.workoutjournal.domain.EXERCISE_NOTE_LENGTH
import com.luna.workoutjournal.domain.NameCheck
import com.luna.workoutjournal.domain.Plan
import com.luna.workoutjournal.domain.StartResult
import com.luna.workoutjournal.domain.WeightUnit.KG
import com.luna.workoutjournal.domain.WeightUnit.LBS
import com.luna.workoutjournal.domain.formatWeight
import com.luna.workoutjournal.ui.workout.WorkoutQueue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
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
class PlaylistViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val playlists = FakePlaylistRepository()
    private val defaults = AppSettings(KG, DEFAULT_REST_SECONDS, null)
    private val settings = FakeSettingsRepository().apply { saved.tryEmit(defaults) }
    private val exercises = FakeExerciseRepository()
    private val appScope = CoroutineScope(dispatcher)
    private val saver = PlanSaver(playlists, appScope)
    private val workouts = FakeWorkoutRepository()
    private val results = FakeResultRepository()
    private val queue = WorkoutQueue(appScope)

    private val pullUp = PlaylistEntry("pull-up", "Pull-up", 100, Plan())
    private val facePull = PlaylistEntry("face-pull", "Face Pull", 0, Plan())
    private val page = PlaylistDetail("pull", "Pull day", listOf(pullUp, facePull))

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun test(body: suspend TestScope.() -> Unit) = runTest(dispatcher) { body() }

    private fun viewModel() = PlaylistViewModel(
        "pull",
        playlists,
        settings,
        exercises,
        saver,
        appScope,
        workouts,
        queue,
        results
    )

    /** A ViewModel with the page loaded and its screen watching. */
    private fun TestScope.opened(): PlaylistViewModel {
        playlists.showPage(page)
        val viewModel = viewModel()
        backgroundScope.launch(dispatcher) { viewModel.uiState.collect {} }
        return viewModel
    }

    private val PlaylistViewModel.state get() = uiState.value

    private val PlaylistViewModel.draft get() = state.panel!!.plan

    private fun PlaylistViewModel.type(field: PlanField, text: String) {
        startTyping(field, KG)
        typed(text)
        commitTyped()
    }

    @Test
    fun `nothing shows and nothing closes before the page has loaded`() = test {
        val viewModel = viewModel()
        val seen = mutableListOf<PlaylistUiState>()
        backgroundScope.launch(dispatcher) { viewModel.uiState.toList(seen) }

        assertNull(viewModel.state.playlist)
        assertFalse(seen.any { it.goBack })
    }

    @Test
    fun `the page shows the playlist`() = test {
        val viewModel = opened()

        assertEquals(page, viewModel.state.playlist)
        assertNull(viewModel.state.panel)
    }

    @Test
    fun `the panel edits a draft and saves every change`() = test {
        val viewModel = opened()
        viewModel.openPanel("face-pull")

        viewModel.moreSets()
        viewModel.fewerReps()
        viewModel.heavier(KG)

        val expected = Plan(sets = 4, reps = 9, weightGrams = 2_500)
        assertEquals(expected, viewModel.draft)
        assertEquals(expected, playlists.plans.last())
    }

    @Test
    fun `a tap that changes nothing saves nothing`() = test {
        val viewModel = opened()
        viewModel.openPanel("face-pull")

        viewModel.lighter(KG)

        assertTrue(playlists.plans.isEmpty())
    }

    @Test
    fun `ten fast taps with slow saves end on the last value`() = test {
        val viewModel = opened()
        viewModel.openPanel("face-pull")
        playlists.gate = CompletableDeferred()

        repeat(10) { viewModel.moreReps() }

        assertEquals(20, viewModel.draft.reps)
        playlists.gate?.complete(Unit)
        assertEquals(20, playlists.plans.last().reps)
        // The values in between were already out of date.
        assertEquals(2, playlists.plans.size)
    }

    @Test
    fun `rest steps by 15 seconds from the default, down to off`() = test {
        val viewModel = opened()
        viewModel.openPanel("face-pull")

        viewModel.longerRest()
        assertEquals(105, viewModel.draft.restSeconds)
        assertEquals(105, playlists.plans.last().restSeconds)

        repeat(10) { viewModel.shorterRest() }
        assertEquals(0, playlists.plans.last().restSeconds)
    }

    @Test
    fun `rest steps from the saved default`() = test {
        settings.saved.tryEmit(defaults.copy(defaultRestSeconds = 120))
        val viewModel = opened()
        viewModel.openPanel("face-pull")

        viewModel.longerRest()

        assertEquals(120, viewModel.state.defaultRestSeconds)
        assertEquals(135, playlists.plans.last().restSeconds)
    }

    @Test
    fun `fast rest taps with slow saves end on the last value`() = test {
        val viewModel = opened()
        viewModel.openPanel("face-pull")
        playlists.gate = CompletableDeferred()

        repeat(10) { viewModel.longerRest() }

        assertEquals(240, viewModel.draft.restSeconds)
        playlists.gate?.complete(Unit)
        assertEquals(240, playlists.plans.last().restSeconds)
    }

    @Test
    fun `leaving mid-save still saves the newest plan`() = test {
        val viewModel = opened()
        val store = ViewModelStore()
        store.put("page", viewModel)
        viewModel.openPanel("face-pull")
        playlists.gate = CompletableDeferred()
        viewModel.moreSets()
        viewModel.moreSets()

        store.clear()
        playlists.gate?.complete(Unit)

        assertEquals(5, playlists.plans.last().sets)
    }

    @Test
    fun `a failed save restores the saved plan and says so`() = test {
        val viewModel = opened()
        viewModel.openPanel("face-pull")
        playlists.failing = true

        viewModel.moreSets()

        assertEquals(Plan(), viewModel.draft)
        assertTrue(viewModel.state.saveFailed)

        playlists.failing = false
        viewModel.moreSets()

        assertEquals(4, viewModel.draft.sets)
        assertFalse(viewModel.state.saveFailed)
    }

    @Test
    fun `reopening the panel while saving shows the newest plan`() = test {
        val viewModel = opened()
        viewModel.openPanel("face-pull")
        playlists.gate = CompletableDeferred()
        viewModel.moreSets()

        viewModel.closePanel()
        viewModel.openPanel("face-pull")

        assertEquals(4, viewModel.draft.sets)
    }

    @Test
    fun `typed values are applied within the limits`() = test {
        val viewModel = opened()
        viewModel.openPanel("face-pull")

        viewModel.type(PlanField.Sets, "0")
        assertEquals(1, viewModel.draft.sets)
        viewModel.type(PlanField.Sets, "50")
        assertEquals(20, viewModel.draft.sets)
        viewModel.type(PlanField.Reps, "500")
        assertEquals(100, viewModel.draft.reps)
        viewModel.type(PlanField.Weight, "62,5")
        assertEquals(62_500L, viewModel.draft.weightGrams)
        viewModel.type(PlanField.Weight, "2000")
        assertEquals(1_000_000L, viewModel.draft.weightGrams)
        viewModel.type(PlanField.Weight, "")
        assertNull(viewModel.draft.weightGrams)
        viewModel.type(PlanField.Sets, "")
        assertEquals(20, viewModel.draft.sets)
        assertEquals(viewModel.draft, playlists.plans.last())
    }

    @Test
    fun `closing the panel applies what was typed`() = test {
        val viewModel = opened()
        viewModel.openPanel("face-pull")
        viewModel.startTyping(PlanField.Weight, KG)
        viewModel.typed("40")

        viewModel.closePanel()

        assertNull(viewModel.state.panel)
        assertEquals(40_000L, playlists.plans.single().weightGrams)
    }

    @Test
    fun `a button applies what was typed first`() = test {
        val viewModel = opened()
        viewModel.openPanel("face-pull")
        viewModel.startTyping(PlanField.Weight, KG)
        viewModel.typed("40")

        viewModel.heavier(KG)

        assertEquals(42_500L, viewModel.draft.weightGrams)
    }

    @Test
    fun `tapping a number without typing saves nothing`() = test {
        val viewModel = opened()
        viewModel.openPanel("face-pull")

        viewModel.startTyping(PlanField.Weight, KG)
        viewModel.commitTyped()
        viewModel.closePanel()

        assertTrue(playlists.plans.isEmpty())
    }

    private val PlaylistViewModel.order get() = state.playlist!!.exercises.map { it.exerciseId }

    private fun PlaylistViewModel.drag() = moveExercise("face-pull", "pull-up")

    private val dragged = listOf("face-pull", "pull-up")
    private val undragged = listOf("pull-up", "face-pull")

    @Test
    fun `dragging shows the new order and saves nothing until released`() = test {
        val viewModel = opened()

        viewModel.drag()

        assertEquals(dragged, viewModel.order)
        assertTrue(playlists.orders.isEmpty())
    }

    @Test
    fun `releasing saves the order once`() = test {
        val viewModel = opened()
        viewModel.drag()

        viewModel.saveOrder()
        viewModel.saveOrder()

        assertEquals(listOf(dragged), playlists.orders)
        assertEquals(dragged, viewModel.order)
    }

    @Test
    fun `releasing without moving saves nothing`() = test {
        val viewModel = opened()

        viewModel.saveOrder()

        assertTrue(playlists.orders.isEmpty())
    }

    @Test
    fun `the new order stays until the saved one arrives`() = test {
        val viewModel = opened()
        val seen = mutableListOf<List<String>>()
        backgroundScope.launch(dispatcher) {
            viewModel.uiState.collect { state ->
                state.playlist?.let { page -> seen += page.exercises.map { it.exerciseId } }
            }
        }
        playlists.gate = CompletableDeferred()
        playlists.publishing = false
        viewModel.drag()

        viewModel.saveOrder()
        assertEquals(dragged, viewModel.order)
        playlists.gate?.complete(Unit)
        assertEquals(dragged, viewModel.order)
        playlists.showPage(page.copy(exercises = listOf(facePull, pullUp)))

        assertEquals(listOf(undragged, dragged), seen.distinct())
        assertEquals(dragged, seen.last())
    }

    @Test
    fun `an order saved earlier does not hide a later change`() = test {
        val viewModel = opened()
        viewModel.drag()
        viewModel.saveOrder()

        playlists.showPage(page)

        assertEquals(undragged, viewModel.order)
    }

    @Test
    fun `dragging back while a save is slow saves the last order`() = test {
        val viewModel = opened()
        playlists.gate = CompletableDeferred()
        viewModel.drag()
        viewModel.saveOrder()

        viewModel.moveExercise("pull-up", "face-pull")
        viewModel.saveOrder()
        assertEquals(undragged, viewModel.order)
        playlists.gate?.complete(Unit)

        assertEquals(listOf(dragged, undragged), playlists.orders)
        assertEquals(undragged, viewModel.order)
    }

    @Test
    fun `a failed order save shows the saved order and says so`() = test {
        val viewModel = opened()
        playlists.failing = true
        viewModel.drag()

        viewModel.saveOrder()

        assertEquals(undragged, viewModel.order)
        assertTrue(viewModel.state.saveFailed)

        playlists.failing = false
        viewModel.drag()

        assertFalse(viewModel.state.saveFailed)
    }

    @Test
    fun `leaving mid-save still saves the order`() = test {
        val viewModel = opened()
        val store = ViewModelStore()
        store.put("page", viewModel)
        playlists.gate = CompletableDeferred()
        viewModel.drag()
        viewModel.saveOrder()

        store.clear()
        playlists.gate?.complete(Unit)

        assertEquals(listOf(dragged), playlists.orders)
    }

    @Test
    fun `the move actions move one place and save`() = test {
        val viewModel = opened()

        viewModel.move("face-pull", up = true)
        assertEquals(dragged, viewModel.order)

        viewModel.move("face-pull", up = false)
        assertEquals(undragged, viewModel.order)

        viewModel.move("face-pull", up = false)
        assertEquals(listOf(dragged, undragged), playlists.orders)
    }

    @Test
    fun `removing asks first`() = test {
        val viewModel = opened()
        viewModel.openPanel("face-pull")

        viewModel.askRemove()
        viewModel.cancelRemove()
        assertTrue(playlists.removals.isEmpty())

        viewModel.askRemove()
        viewModel.remove()

        assertEquals(listOf("face-pull"), playlists.removals)
        assertNull(viewModel.state.panel)
        assertFalse(viewModel.state.askingToRemove)
    }

    @Test
    fun `an answered share is saved for the exercise`() = test {
        val viewModel = opened()
        viewModel.openPanel("pull-up")
        viewModel.askShare()

        viewModel.setShare(65)

        assertFalse(viewModel.state.askingShare)
        assertEquals(listOf("pull-up" to 65), exercises.shares)
    }

    @Test
    fun `cancelling the share question changes nothing`() = test {
        val viewModel = opened()
        viewModel.openPanel("pull-up")
        viewModel.askShare()

        viewModel.cancelShare()

        assertFalse(viewModel.state.askingShare)
        assertTrue(exercises.shares.isEmpty())
        assertTrue(playlists.plans.isEmpty())
        assertEquals(pullUp, viewModel.state.panel)
    }

    @Test
    fun `rename keeps a refused name and closes on a good one`() = test {
        playlists.show("Push day")
        val viewModel = opened()
        viewModel.askRename()
        assertEquals("Pull day", viewModel.state.nameForm?.name)

        viewModel.rename("push day")
        assertEquals(NameCheck.Taken("Push day"), viewModel.state.nameForm?.problem)

        viewModel.rename("Back day")
        assertNull(viewModel.state.nameForm)
        assertEquals("Back day", viewModel.state.playlist?.name)
    }

    @Test
    fun `a failed rename keeps the typed name`() = test {
        val viewModel = opened()
        viewModel.askRename()
        playlists.failing = true

        viewModel.rename("Back day")

        assertEquals(NameForm("Back day", failed = true), viewModel.state.nameForm)
        assertFalse(viewModel.state.saving)
    }

    @Test
    fun `delete closes the page once`() = test {
        val viewModel = opened()
        viewModel.askDelete()

        viewModel.delete()

        assertFalse(viewModel.state.askingToDelete)
        assertTrue(viewModel.state.goBack)

        viewModel.wentBack()
        playlists.showPage(null)

        assertFalse(viewModel.state.goBack)
    }

    @Test
    fun `a failed delete stays on the page`() = test {
        val viewModel = opened()
        viewModel.askDelete()
        playlists.failing = true

        viewModel.delete()

        assertFalse(viewModel.state.goBack)
        assertTrue(viewModel.state.saveFailed)
        assertEquals(page, viewModel.state.playlist)
    }

    @Test
    fun `a delete refused for an unfinished workout says so and stays`() = test {
        val viewModel = opened()
        playlists.workoutOpen = true
        viewModel.askDelete()

        viewModel.delete()

        assertFalse(viewModel.state.askingToDelete)
        assertTrue(viewModel.state.deleteRefused)
        assertFalse(viewModel.state.goBack)
        assertFalse(viewModel.state.saveFailed)

        viewModel.closeDeleteRefused()

        assertFalse(viewModel.state.deleteRefused)
        assertEquals(page, viewModel.state.playlist)
    }

    @Test
    fun `starting opens the workout once`() = test {
        val viewModel = opened()
        workouts.gate = CompletableDeferred()

        viewModel.start()
        viewModel.start()
        workouts.gate?.complete(Unit)

        assertEquals(listOf("start pull"), workouts.writes)
        assertEquals("workout", viewModel.state.start.openWorkout)

        viewModel.starter.opened()
        assertNull(viewModel.state.start.openWorkout)
    }

    @Test
    fun `a failed start says so and can be tried again`() = test {
        val viewModel = opened()
        workouts.failing = true

        viewModel.start()

        assertTrue(viewModel.state.start.failed)
        assertNull(viewModel.state.start.openWorkout)
        workouts.failing = false
        viewModel.start()
        assertEquals("workout", viewModel.state.start.openWorkout)
    }

    @Test
    fun `a start that did not happen opens nothing`() = test {
        val viewModel = opened()
        workouts.startResult = StartResult.CannotStart

        viewModel.start()

        assertNull(viewModel.state.start.openWorkout)
    }

    @Test
    fun `starting with another workout unfinished asks, naming this playlist`() = test {
        val viewModel = opened()
        workouts.startResult = StartResult.OtherOpen("old", "Push day")

        viewModel.start()

        val question = viewModel.state.start.question
        assertEquals("Push day", question?.workoutName)
        assertEquals("Pull day", question?.playlistName)
        assertNull(viewModel.state.start.openWorkout)
    }

    @Test
    fun `the page shows its record, from none to more than five`() = test {
        val viewModel = opened()
        assertNull(viewModel.state.record)

        listOf(2, 3, 9).forEach { count ->
            results.recordsByPlaylist.emit(mapOf("pull" to record(count)))

            assertEquals(record(count), viewModel.state.record)
        }

        results.recordsByPlaylist.emit(mapOf("push" to record(1)))
        assertNull(viewModel.state.record)
    }

    @Test
    fun `a failed read of the records leaves the page usable`() = test {
        results.recordsFailing = true

        val viewModel = opened()

        assertEquals(page, viewModel.state.playlist)
        assertNull(viewModel.state.record)
    }

    private fun TestScope.openedWeighing(grams: Long): PlaylistViewModel {
        val viewModel = opened()
        val weighted = facePull.copy(plan = Plan(weightGrams = grams))
        playlists.showPage(page.copy(exercises = listOf(pullUp, weighted)))
        viewModel.openPanel("face-pull")
        return viewModel
    }

    @Test
    fun `a planned weight tapped and left keeps its exact grams`() = test {
        listOf(
            Triple(62_500L, "137.8", LBS),
            Triple(63_503L, "63.5", KG)
        ).forEach { (grams, shown, unit) ->
            val viewModel = openedWeighing(grams)

            viewModel.startTyping(PlanField.Weight, unit)
            viewModel.typed(shown)
            viewModel.commitTyped()
            viewModel.closePanel()

            assertTrue(playlists.plans.isEmpty())
        }
    }

    @Test
    fun `a planned weight steps to the next 5 pounds, and typed pounds are saved`() = test {
        val viewModel = openedWeighing(62_500)

        viewModel.heavier(LBS)
        assertEquals(63_503L, viewModel.draft.weightGrams)
        viewModel.lighter(LBS)
        assertEquals("135", formatWeight(viewModel.draft.weightGrams!!, LBS))

        viewModel.startTyping(PlanField.Weight, LBS)
        viewModel.typed("140")
        viewModel.commitTyped()
        assertEquals(63_503L, playlists.plans.last().weightGrams)
    }

    @Test
    fun `a planned weight steps 2,5 kg from the number shown`() = test {
        val viewModel = openedWeighing(63_503)

        viewModel.heavier(KG)
        assertEquals(66_000L, viewModel.draft.weightGrams)

        playlists.showPage(page)
        val other = openedWeighing(63_503)
        other.lighter(KG)
        assertEquals(61_000L, other.draft.weightGrams)
    }

    @Test
    fun `the panel's note is written to its exercise, and the plan being edited stays`() = test {
        val viewModel = opened()
        viewModel.openPanel("face-pull")
        viewModel.startTyping(PlanField.Weight, KG)
        viewModel.typed("20")

        viewModel.editNote()
        val form = viewModel.state.note!!
        assertEquals("face-pull" to "Face Pull", form.id to form.name)
        assertEquals("", form.text)
        assertEquals(EXERCISE_NOTE_LENGTH, form.limit)
        val plan = viewModel.draft
        assertEquals(20_000L, plan.weightGrams)
        viewModel.notes.typed("Rope")
        viewModel.notes.save()

        assertEquals(listOf("face-pull" to "Rope"), exercises.notes)
        assertNull(viewModel.state.note)
        assertEquals(plan, viewModel.draft)
    }

    @Test
    fun `the panel's note starts as saved, and a failed save keeps the dialog`() = test {
        val viewModel = opened()
        playlists.showPage(page.copy(exercises = listOf(pullUp.copy(note = "Wide"), facePull)))
        viewModel.openPanel("pull-up")
        viewModel.editNote()
        assertEquals("Wide", viewModel.state.note?.text)
        viewModel.notes.typed("Narrow")
        exercises.failing = true

        viewModel.notes.save()

        assertEquals("Narrow", viewModel.state.note?.text)
        assertEquals(true, viewModel.state.note?.failed)
        assertEquals("Wide", viewModel.state.panel?.note)
    }

    @Test
    fun `the unit is saved for the panel's exercise, and set back`() = test {
        val viewModel = opened()
        viewModel.openPanel("face-pull")

        viewModel.setUnit(LBS)
        viewModel.setUnit(null)

        assertEquals(listOf("face-pull" to LBS, "face-pull" to null), exercises.units)
        assertFalse(viewModel.state.saveFailed)
    }

    @Test
    fun `a unit that can't be saved says so`() = test {
        val viewModel = opened()
        viewModel.openPanel("face-pull")
        exercises.failing = true

        viewModel.setUnit(LBS)

        assertTrue(viewModel.state.saveFailed)
    }

    @Test
    fun `a weight being typed is saved, in its own unit, when the unit changes`() = test {
        val viewModel = opened()
        viewModel.openPanel("face-pull")
        viewModel.startTyping(PlanField.Weight, KG)
        viewModel.typed("40")

        viewModel.setUnit(LBS)

        assertEquals(40_000L, playlists.plans.single().weightGrams)
        assertEquals(40_000L, viewModel.draft.weightGrams)
    }
}
