package com.luna.workoutjournal.ui.finish

import com.luna.workoutjournal.data.FakePastWorkoutRepository
import com.luna.workoutjournal.data.FakePlaylistRepository
import com.luna.workoutjournal.data.FakeResultRepository
import com.luna.workoutjournal.domain.DayWorkout
import com.luna.workoutjournal.domain.ExerciseChange
import com.luna.workoutjournal.domain.FinishedWorkout
import com.luna.workoutjournal.domain.HeatLevel
import com.luna.workoutjournal.domain.Rating
import com.luna.workoutjournal.domain.ResultExercise
import com.luna.workoutjournal.domain.ResultLine
import com.luna.workoutjournal.domain.RotationEntry
import com.luna.workoutjournal.domain.SetValues
import com.luna.workoutjournal.domain.WORKOUT_NOTE_LENGTH
import com.luna.workoutjournal.domain.Weight
import com.luna.workoutjournal.domain.WeightUnit
import com.luna.workoutjournal.ui.workout.WorkoutQueue
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FinishViewModelTest {
    private val results = FakeResultRepository()
    private val playlists = FakePlaylistRepository()
    private val date = LocalDate.parse("2026-12-26")

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        playlists.rotation.tryEmit(
            listOf(RotationEntry("item", "Leg day", true, "legs", 3))
        )
        results.monthWorkouts.tryEmit(listOf(day("this", HeatLevel.FOUR)))
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun day(id: String, level: HeatLevel, on: LocalDate = date) =
        DayWorkout(id, on, "Pull day", 6_830_000, level)

    private fun finished(
        earlier: List<Long> = listOf(6_690_000, 6_300_000, 6_200_000),
        on: LocalDate = date
    ) = FinishedWorkout(
        playlistName = "Pull day",
        date = on,
        volumeGrams = 6_830_000,
        rating = Rating(6_396_667, HeatLevel.FOUR),
        earlierVolumes = earlier,
        exercises = listOf(
            ResultExercise(
                "row",
                "Barbell row",
                listOf(SetValues(1, Weight(42_500), 8, 0)),
                listOf(SetValues(1, Weight(40_000), 8, 0))
            ),
            ResultExercise(
                "curl",
                "Curl",
                listOf(SetValues(1, Weight(10_000), 8, 0)),
                listOf(SetValues(1, Weight(10_000), 8, 0))
            )
        )
    )

    private val past = FakePastWorkoutRepository()
    private val queue = WorkoutQueue(CoroutineScope(UnconfinedTestDispatcher()))

    private fun viewModel() = FinishViewModel(
        "this",
        results,
        playlists,
        past,
        queue,
        { Instant.parse("2026-12-27T10:00:00Z") },
        { ZoneOffset.UTC }
    )

    private fun state() = viewModel().uiState.value

    private val FinishViewModel.form get() = (uiState.value as? FinishUiState.Page)?.noteForm

    private fun page() = state() as FinishUiState.Page

    @Test
    fun `a page from a full result`() {
        results.finished = finished()

        val page = page()

        assertEquals("Pull day", page.playlistName)
        assertEquals(date, page.date)
        assertEquals(6_830_000L, page.volumeGrams)
        assertEquals(ResultLine.AboveUsual(7), page.line)
        assertEquals(31, page.month.days.size)
        assertEquals(HeatLevel.FOUR, page.month.days[25].level)
        assertEquals(HeatLevel.FOUR, page.level)
        assertNull(page.levelBefore)
        assertEquals(true, page.warmsUp)
        assertEquals(
            SinceLast(6_690_000, finished().exercises),
            page.sinceLast
        )
        assertEquals(
            listOf(ChangeRow("row", "Barbell row", ExerciseChange.Weight(250))),
            page.sinceLast!!.changes(WeightUnit.KG)
        )
        // 2.5 kg is 5.5 lb, and the exercise left as it was still isn't listed.
        assertEquals(
            listOf(ChangeRow("row", "Barbell row", ExerciseChange.Weight(55))),
            page.sinceLast!!.changes(WeightUnit.LBS)
        )
        assertEquals("Leg day", page.nextPlaylistName)
    }

    @Test
    fun `the first time has nothing since last`() {
        results.finished = finished(earlier = emptyList())

        assertNull(page().sinceLast)
    }

    @Test
    fun `a second workout on a day warms up only if it is higher`() {
        results.finished = finished()

        results.monthWorkouts.tryEmit(
            listOf(day("other", HeatLevel.TWO), day("this", HeatLevel.FOUR))
        )
        assertEquals(HeatLevel.TWO, page().levelBefore)
        assertEquals(true, page().warmsUp)

        results.monthWorkouts.tryEmit(
            listOf(day("other", HeatLevel.NEW_BEST), day("this", HeatLevel.FOUR))
        )
        assertEquals(HeatLevel.NEW_BEST, page().levelBefore)
        assertEquals(false, page().warmsUp)
        assertEquals(HeatLevel.NEW_BEST, page().month.days[25].level)
    }

    @Test
    fun `no next with an empty rotation`() {
        results.finished = finished()
        playlists.rotation.tryEmit(emptyList())

        assertNull(page().nextPlaylistName)
    }

    @Test
    fun `an old workout uses its own month`() {
        results.finished = finished(on = LocalDate.parse("2026-11-30"))

        assertEquals(30, page().month.days.size)
        assertEquals(listOf(YearMonth.of(2026, 11)), results.months)
    }

    @Test
    fun `a saved note shows, and nothing else changes`() {
        results.finished = finished()
        val viewModel = viewModel()
        val before = viewModel.uiState.value as FinishUiState.Page
        assertNull(before.note)

        viewModel.editNote()
        assertNull(viewModel.form?.name)
        assertEquals(WORKOUT_NOTE_LENGTH, viewModel.form?.limit)
        viewModel.notes.typed(" Slept badly ")
        viewModel.notes.save()

        assertEquals(listOf("note this  Slept badly "), past.changes)
        assertNull(viewModel.form)
        assertEquals(before.copy(note = "Slept badly"), viewModel.uiState.value)
    }

    @Test
    fun `a page read again shows the saved note, and the dialog starts with it`() {
        results.finished = finished().copy(note = "Slept badly")
        val viewModel = viewModel()

        viewModel.editNote()

        assertEquals("Slept badly", (viewModel.uiState.value as FinishUiState.Page).note)
        assertEquals("Slept badly", viewModel.form?.text)
    }

    @Test
    fun `an emptied note goes, and a failed save leaves the page as it was`() {
        results.finished = finished().copy(note = "Slept badly")
        val viewModel = viewModel()
        viewModel.editNote()
        viewModel.notes.typed("")

        past.failing = true
        viewModel.notes.save()
        assertEquals(true, viewModel.form?.failed)
        assertEquals("Slept badly", (viewModel.uiState.value as FinishUiState.Page).note)

        past.failing = false
        viewModel.notes.save()
        assertNull((viewModel.uiState.value as FinishUiState.Page).note)
    }

    @Test
    fun `a page that couldn't be read offers no note`() {
        results.failing = true
        val viewModel = viewModel()

        viewModel.editNote()

        assertNull(viewModel.form)
    }

    @Test
    fun `a failed read`() {
        results.failing = true

        assertEquals(FinishUiState.Failed, state())
    }

    @Test
    fun `a missing workout`() {
        assertEquals(FinishUiState.Gone, state())
    }

    @Test
    fun `an exercise with its own unit is compared and written in it`() {
        val exercises = finished().exercises.map { it.copy(unit = WeightUnit.LBS) }
        results.finished = finished().copy(exercises = exercises)

        val row = ChangeRow("row", "Barbell row", ExerciseChange.Weight(55), WeightUnit.LBS)
        assertEquals(listOf(row), page().sinceLast!!.changes(WeightUnit.KG))
    }
}
