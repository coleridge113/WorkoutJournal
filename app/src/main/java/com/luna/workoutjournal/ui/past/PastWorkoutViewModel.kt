package com.luna.workoutjournal.ui.past

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.luna.workoutjournal.data.PastWorkoutRepository
import com.luna.workoutjournal.domain.PastExercise
import com.luna.workoutjournal.domain.PastWorkout
import com.luna.workoutjournal.domain.Today
import com.luna.workoutjournal.domain.WORKOUT_NOTE_LENGTH
import com.luna.workoutjournal.domain.Weight
import com.luna.workoutjournal.domain.sameWeightMeaning
import com.luna.workoutjournal.ui.NoteEditing
import com.luna.workoutjournal.ui.NoteForm
import com.luna.workoutjournal.ui.workout.Correction
import com.luna.workoutjournal.ui.workout.SetChange
import com.luna.workoutjournal.ui.workout.WorkoutQueue
import com.luna.workoutjournal.ui.workout.nextNumber
import com.luna.workoutjournal.ui.workout.setCount
import com.luna.workoutjournal.ui.workout.toCorrection
import java.time.LocalDate
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PastWorkoutUiState(
    /** Null while loading. Kept once it is gone, so the page leaves with it. */
    val workout: PastWorkout? = null,
    /** The workout couldn't be read. */
    val failed: Boolean = false,
    /** The workout is gone: close the page, then call [PastWorkoutViewModel.wentBack]. */
    val goBack: Boolean = false,
    /** Set while a set is being corrected or added. */
    val panel: Correction? = null,
    /** The name of the exercise the panel's set belongs to. */
    val panelExercise: String? = null,
    /** A set was asked for that can't be counted until the body weight is known. */
    val needsBodyWeight: MissedSet? = null,
    /** The panel's set is the workout's only working one. */
    val onlyWorkingSet: Boolean = false,
    /** What has to be answered before going on. */
    val question: PastQuestion? = null,
    /** Set while the note is being written. */
    val note: NoteForm? = null,
    /** A change didn't save, with no panel open to say so. */
    val saveFailed: Boolean = false,
    /** Null while loading. */
    val today: LocalDate? = null
)

data class MissedSet(val exerciseName: String, val setNumber: Int)

sealed interface PastQuestion {
    data class RemoveSet(val setId: String, val setNumber: Int, val warmUp: Boolean = false) :
        PastQuestion

    /**
     * The set to remove is the workout's only working one, so the workout would
     * go, and any [warmUpsLeft] with it.
     */
    data class OnlySet(val warmUpsLeft: Boolean = false) : PastQuestion

    /** Whether to delete the workout and its [setCount] sets. */
    data class DeleteWorkout(val setCount: Int) : PastQuestion
}

private sealed interface Read {
    data object Failed : Read

    /** A null workout is gone. */
    data class Loaded(val workout: PastWorkout?) : Read
}

private data class Panel(val exerciseId: String, val correction: Correction)

private data class Screen(
    val panel: Panel? = null,
    /** The exercise a set was asked for, if it may need the body weight. */
    val blocked: String? = null,
    val question: PastQuestion? = null,
    val saveFailed: Boolean = false,
    val wentBack: Boolean = false
)

/**
 * One finished workout's page. Writes go through [queue], so leaving doesn't
 * stop them.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PastWorkoutViewModel(
    private val workoutId: String,
    private val past: PastWorkoutRepository,
    private val queue: WorkoutQueue,
    today: Today
) : ViewModel() {
    private val screen = MutableStateFlow(Screen())
    private val attempt = MutableStateFlow(0)

    /** The workout as last read. */
    private var saved: PastWorkout? = null

    /** A change is being saved, and no other is taken. */
    private var writing = false

    val notes = NoteEditing(viewModelScope, queue, write = past::setNote)

    val uiState: StateFlow<PastWorkoutUiState> =
        combine(
            attempt.flatMapLatest { read() }
                .onEach { if (it is Read.Loaded && it.workout != null) saved = it.workout },
            screen,
            today.date,
            ::state
        )
            // Added after, so typing a note doesn't build the page again.
            .combine(notes.state) { (state, gone), note ->
                state.copy(note = note.takeUnless { gone })
            }
            .stateIn(viewModelScope, SharingStarted.Lazily, PastWorkoutUiState())

    private fun read(): Flow<Read> = past.workout(workoutId)
        .map<PastWorkout?, Read> { Read.Loaded(it) }
        .catch { emit(Read.Failed) }

    private fun state(
        read: Read,
        screen: Screen,
        today: LocalDate
    ): Pair<PastWorkoutUiState, Boolean> {
        val gone = read is Read.Loaded && read.workout == null
        val state = PastWorkoutUiState(
            workout = saved,
            failed = read == Read.Failed,
            goBack = gone && !screen.wentBack,
            panel = screen.panel?.correction.takeUnless { gone },
            panelExercise = screen.panel?.let { exercise(it.exerciseId)?.name },
            // Gone by itself once the body weight is known.
            needsBodyWeight = screen.blocked
                ?.let { exercise(it) }
                ?.takeIf { it.basis == null && !gone }
                ?.let { MissedSet(it.name, it.sets.nextNumber()) },
            onlyWorkingSet = screen.panel?.correction?.let(::isOnlyWorkingSet) == true,
            question = screen.question.takeUnless { gone },
            saveFailed = screen.saveFailed,
            today = today
        )
        return state to gone
    }

    fun openSet(setId: String) {
        if (writing) return
        saved?.exercises?.forEach { exercise ->
            val set =
                (exercise.sets + exercise.warmUps).firstOrNull { it.id == setId }
                    ?: return@forEach
            open(exercise, set.toCorrection(exercise.unit, exercise.loading))
        }
    }

    /** A missed set starts with the numbers of the exercise's previous one, else its plan. */
    fun addSet(exerciseId: String) {
        if (writing) return
        val exercise = exercise(exerciseId) ?: return
        val basis = exercise.basis
        if (basis == null) {
            // With an unknown share nothing can be counted, whatever the body weight.
            if (exercise.sharePercent != null) screen.update { it.copy(blocked = exerciseId) }
            return
        }
        val previous = exercise.sets.maxByOrNull { it.setNumber }
        val weight = if (previous == null) {
            exercise.plan.weightGrams?.let(::Weight)
        } else {
            previous.weight.takeIf {
                sameWeightMeaning(previous.sharePercent, basis.sharePercent)
            }
        }
        open(
            exercise,
            Correction(
                setId = null,
                setNumber = exercise.sets.nextNumber(),
                sharePercent = basis.sharePercent,
                weight = weight,
                reps = previous?.reps ?: exercise.plan.reps,
                loggedWeight = weight,
                unit = exercise.unit,
                loading = exercise.loading
            )
        )
    }

    private fun open(exercise: PastExercise, correction: Correction) {
        screen.update {
            it.copy(
                panel = Panel(exercise.exerciseId, correction),
                blocked = null,
                saveFailed = false
            )
        }
    }

    fun closePanel() {
        screen.update { it.copy(panel = null, blocked = null, question = null) }
    }

    fun adjust(change: SetChange) = edit { it.changed(change) }

    /** For a saved set only, and not while it is being saved. */
    fun setWarmUp(on: Boolean) =
        edit { if (it.setId == null || it.saving) it else it.copy(warmUp = on) }

    private fun edit(change: (Correction) -> Correction) {
        screen.update { state ->
            state.copy(panel = state.panel?.let { it.copy(correction = change(it.correction)) })
        }
    }

    fun save() {
        if (writing) return
        val panel = screen.value.panel ?: return
        val correction = panel.correction.takeIf { it.canSave } ?: return
        val weight = checkNotNull(correction.savedWeight)
        val reps = checkNotNull(correction.reps)
        edit { it.copy(saving = true, failed = false) }
        screen.update { it.copy(saveFailed = false) }
        write({
            val setId = correction.setId
            if (setId == null) {
                past.addSet(
                    workoutId,
                    panel.exerciseId,
                    correction.setNumber,
                    weight,
                    reps,
                    correction.sharePercent
                )
            } else {
                past.correctSet(setId, weight, reps, correction.warmUp)
            }
        }) { result ->
            val taken = result.getOrNull()
            // The panel may have been closed meanwhile; no other can have opened.
            if (screen.value.panel == null) {
                screen.update { it.copy(saveFailed = taken != true) }
            } else if (taken == true) {
                screen.update { it.copy(panel = null) }
            } else {
                // A new set is refused for its number: the next try takes the one
                // that is free now. A saved set keeps its own.
                val refusedNew = taken == false && correction.setId == null
                val number =
                    if (refusedNew) exercise(panel.exerciseId)?.sets?.nextNumber() else null
                edit {
                    it.copy(setNumber = number ?: it.setNumber, saving = false, failed = true)
                }
            }
        }
    }

    fun askRemove() {
        if (writing) return
        val correction = screen.value.panel?.correction ?: return
        val setId = correction.setId ?: return
        val question =
            if (isOnlyWorkingSet(correction)) {
                onlySet()
            } else {
                PastQuestion.RemoveSet(setId, correction.setNumber, correction.savedAsWarmUp)
            }
        ask(question)
    }

    fun remove() {
        if (writing) return
        val question = screen.value.question as? PastQuestion.RemoveSet ?: return
        closeQuestion()
        screen.update { it.copy(saveFailed = false) }
        // The panel is still up, and mustn't save the set that is going.
        edit { it.copy(saving = true, failed = false) }
        write({ past.removeSet(question.setId) }) { result ->
            when (result.getOrNull()) {
                true -> screen.update { it.copy(panel = null) }

                // It has become the only working set.
                false -> {
                    edit { it.copy(saving = false) }
                    screen.update { it.copy(question = onlySet()) }
                }

                // Said in the panel, which covers the page, unless it was closed.
                null ->
                    if (screen.value.panel == null) {
                        screen.update { it.copy(saveFailed = true) }
                    } else {
                        edit { it.copy(saving = false, failed = true) }
                    }
            }
        }
    }

    /** Does nothing until the workout is read: nothing unseen is deleted. */
    fun askDelete() {
        if (writing || saved == null) return
        ask(PastQuestion.DeleteWorkout(workingCount() + warmUpCount()))
    }

    /** Answers either question about the whole workout. */
    fun delete() {
        if (writing || saved == null) return
        val question = screen.value.question
        if (question !is PastQuestion.DeleteWorkout && question !is PastQuestion.OnlySet) return
        closeQuestion()
        screen.update { it.copy(saveFailed = false) }
        edit { it.copy(saving = true, failed = false) }
        write({ past.delete(workoutId) }) { result ->
            screen.update { it.copy(panel = null, saveFailed = result.isFailure) }
        }
    }

    private fun ask(question: PastQuestion) {
        screen.update { it.copy(question = question, saveFailed = false) }
    }

    fun closeQuestion() {
        screen.update { it.copy(question = null) }
    }

    /** Does nothing until the workout is read. */
    fun editNote() {
        val workout = saved ?: return
        notes.open(workoutId, null, WORKOUT_NOTE_LENGTH, workout.note)
    }

    fun retry() = attempt.update { it + 1 }

    fun wentBack() {
        screen.update { it.copy(wentBack = true) }
    }

    private fun <T> write(change: suspend () -> T, done: (Result<T>) -> Unit) {
        writing = true
        val written = queue.submit(change)
        viewModelScope.launch {
            val result = written.await()
            readBack()
            writing = false
            done(result)
        }
    }

    /**
     * Reads the workout again, so that nothing starts from the numbers of before
     * a change. A workout that is gone stays as it was, for the page to leave with.
     */
    private suspend fun readBack() {
        try {
            past.workout(workoutId).first()?.let { saved = it }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Old numbers must not be saved again: forget them, and read the page anew.
            saved = null
            retry()
        }
    }

    private fun exercise(id: String) = saved?.exercises?.firstOrNull { it.exerciseId == id }

    private fun workingCount(): Int = saved?.exercises.orEmpty().map { it.sets }.setCount()

    private fun warmUpCount(): Int = saved?.exercises.orEmpty().map { it.warmUps }.setCount()

    private fun isOnlyWorkingSet(correction: Correction) =
        correction.setId != null && !correction.savedAsWarmUp && workingCount() <= 1

    private fun onlySet() = PastQuestion.OnlySet(warmUpsLeft = warmUpCount() > 0)
}
