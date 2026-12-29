package com.luna.workoutjournal.ui.finish

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.luna.workoutjournal.data.PastWorkoutRepository
import com.luna.workoutjournal.data.PlaylistRepository
import com.luna.workoutjournal.data.ResultRepository
import com.luna.workoutjournal.domain.ExerciseChange
import com.luna.workoutjournal.domain.HeatLevel
import com.luna.workoutjournal.domain.MonthGrid
import com.luna.workoutjournal.domain.ResultExercise
import com.luna.workoutjournal.domain.ResultLine
import com.luna.workoutjournal.domain.WORKOUT_NOTE_LENGTH
import com.luna.workoutjournal.domain.WeightUnit
import com.luna.workoutjournal.domain.exerciseChange
import com.luna.workoutjournal.domain.monthGrid
import com.luna.workoutjournal.domain.resultLine
import com.luna.workoutjournal.ui.NoteEditing
import com.luna.workoutjournal.ui.NoteForm
import com.luna.workoutjournal.ui.components.orApp
import com.luna.workoutjournal.ui.workout.WorkoutQueue
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface FinishUiState {
    data object Loading : FinishUiState

    /** The workout is saved, but reading it back failed. */
    data object Failed : FinishUiState

    /** There is no such finished workout: the screen closes. */
    data object Gone : FinishUiState

    data class Page(
        val playlistName: String,
        val date: LocalDate,
        val volumeGrams: Long,
        val line: ResultLine,
        val month: MonthGrid,
        /** The square's level from the day's other workouts; null with none. */
        val levelBefore: HeatLevel?,
        val level: HeatLevel,
        /** Null the first time a playlist is done. */
        val sinceLast: SinceLast?,
        /** Null with an empty rotation. */
        val nextPlaylistName: String?,
        val note: String? = null,
        /** Set while the note is being written. */
        val noteForm: NoteForm? = null
    ) : FinishUiState {
        /** Whether this workout raised its day's square. */
        val warmsUp: Boolean
            get() = levelBefore == null || level > levelBefore
    }
}

/**
 * What the workout is compared with. The differences are between the numbers
 * shown, so they are worked out for each exercise's unit.
 */
data class SinceLast(val previousVolumeGrams: Long, val exercises: List<ResultExercise>) {
    /** The exercises that differ from last time. */
    fun changes(appUnit: WeightUnit): List<ChangeRow> = exercises.mapNotNull { exercise ->
        exerciseChange(exercise.sets, exercise.lastTimeSets, exercise.unit.orApp(appUnit))
            ?.let { ChangeRow(exercise.exerciseId, exercise.name, it, exercise.unit) }
    }
}

data class ChangeRow(
    val exerciseId: String,
    val name: String,
    val change: ExerciseChange,
    /** The exercise's own, which [change] is in; null is the app's. */
    val unit: WeightUnit? = null
)

class FinishViewModel(
    private val workoutId: String,
    private val results: ResultRepository,
    private val playlists: PlaylistRepository,
    past: PastWorkoutRepository,
    queue: WorkoutQueue,
    private val now: () -> Instant,
    private val zone: () -> ZoneId
) : ViewModel() {
    private val state = MutableStateFlow<FinishUiState>(FinishUiState.Loading)

    val notes = NoteEditing(
        viewModelScope,
        queue,
        onSaved = { saved ->
            state.update { (it as? FinishUiState.Page)?.copy(note = saved) ?: it }
        },
        write = past::setNote
    )

    /** Read once: what is shown is the workout as it was finished, and its note. */
    val uiState: StateFlow<FinishUiState> =
        combine(state, notes.state) { read, form ->
            if (read is FinishUiState.Page) read.copy(noteForm = form) else read
        }.stateIn(viewModelScope, SharingStarted.Eagerly, FinishUiState.Loading)

    init {
        viewModelScope.launch {
            state.value =
                try {
                    load()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    FinishUiState.Failed
                }
        }
    }

    fun editNote() {
        val page = state.value as? FinishUiState.Page ?: return
        notes.open(workoutId, null, WORKOUT_NOTE_LENGTH, page.note)
    }

    private suspend fun load(): FinishUiState {
        val result = results.result(workoutId) ?: return FinishUiState.Gone
        val month = YearMonth.from(result.date)
        val workouts = results.month(month).first()
        val today = now().atZone(zone()).toLocalDate()
        return FinishUiState.Page(
            playlistName = result.playlistName,
            date = result.date,
            volumeGrams = result.volumeGrams,
            line = resultLine(result.volumeGrams, result.rating, result.earlierVolumes),
            month = monthGrid(month, today, workouts),
            levelBefore =
                workouts.filter { it.date == result.date && it.id != workoutId }
                    .maxOfOrNull { it.level },
            level = result.rating.level,
            sinceLast =
                result.previousVolumeGrams?.let { SinceLast(it, result.exercises) },
            nextPlaylistName =
                playlists.rotation.first().firstOrNull { it.isNext }?.playlistName,
            note = result.note
        )
    }
}
