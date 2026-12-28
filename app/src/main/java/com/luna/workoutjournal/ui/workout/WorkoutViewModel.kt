package com.luna.workoutjournal.ui.workout

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.luna.workoutjournal.data.ExerciseRepository
import com.luna.workoutjournal.data.WorkoutRepository
import com.luna.workoutjournal.domain.EXERCISE_NOTE_LENGTH
import com.luna.workoutjournal.domain.FinishResult
import com.luna.workoutjournal.domain.PreFill
import com.luna.workoutjournal.domain.WeightUnit
import com.luna.workoutjournal.domain.WorkoutDetail
import com.luna.workoutjournal.domain.WorkoutExercise
import com.luna.workoutjournal.domain.isStale
import com.luna.workoutjournal.domain.setsLeft
import com.luna.workoutjournal.ui.NoteEditing
import com.luna.workoutjournal.ui.NoteForm
import com.luna.workoutjournal.ui.playlists.PlanField
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** How long after a save taps on the log button are still ignored. */
private const val SETTLE_MILLIS = 500L

private sealed interface Read {
    data class Loaded(val workout: WorkoutDetail?) : Read

    data object Failed : Read
}

/** One workout in progress. Writes go through [queue], so leaving doesn't stop them. */
class WorkoutViewModel(
    private val workoutId: String,
    private val workouts: WorkoutRepository,
    exercises: ExerciseRepository,
    private val queue: WorkoutQueue,
    private val rest: RestTimer,
    private val now: () -> Long = System::currentTimeMillis
) : ViewModel() {
    private val screen = MutableStateFlow(Screen())
    private val weight = BodyWeightAsking(viewModelScope, queue, workouts) { failed ->
        screen.update { it.copy(saveFailed = failed) }
    }
    private val notes = NoteEditing(viewModelScope, queue, exercises::setNote)

    /** Raised to read the workout again after a failure. */
    private val attempt = MutableStateFlow(0)

    /** The workout as last read. Kept once it is gone, so the screen leaves with it. */
    private var saved: WorkoutDetail? = null
    private var gone = false

    /** A set is being saved. */
    private var saving = false

    /** A set is being saved, or has only just been. */
    private var settling = false

    /** When Keep going was last answered. */
    private var keptAt = 0L

    /** Whole seconds of rest left, counted down; null when not resting. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val restLeft: Flow<Int?> = rest.endsAt.transformLatest {
        var millis = rest.millisLeft()
        while (millis > 0) {
            emit(((millis + 999) / 1_000).toInt())
            // To the next whole second, then read again: a locked phone delays this.
            delay((millis - 1) % 1_000 + 1)
            millis = rest.millisLeft()
        }
        emit(null)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val reads: Flow<Read> =
        attempt
            .flatMapLatest {
                workouts.workout(workoutId)
                    .map<WorkoutDetail?, Read> { Read.Loaded(it) }
                    .catch { emit(Read.Failed) }
            }
            .onEach { if (it is Read.Loaded) read(it.workout) }

    val uiState: StateFlow<WorkoutUiState> =
        combine(screen, reads, weight.state, notes.state) { screen, latest, asked, note ->
            state(screen, asked, note).copy(loadFailed = latest == Read.Failed)
        }
            // Added after, so the count doesn't build the page again each second.
            .combine(restLeft) { state, left -> state.copy(restLeft = left) }
            .stateIn(viewModelScope, SharingStarted.Lazily, WorkoutUiState())

    private fun state(screen: Screen, asked: BodyWeightAsk, note: NoteForm?): WorkoutUiState {
        val detail = saved
        val page = detail?.let { page(it, screen) }
        val staying = !gone && !screen.left
        val question = detail?.takeIf { staying }?.let { question(it, screen) }
        return WorkoutUiState(
            page = page,
            // Gone while ending is that write landing: its answer says where to go.
            close = (screen.left || (gone && !screen.ending)) && !screen.closed,
            showResult = screen.finished,
            saveFailed = screen.saveFailed,
            question = question,
            bodyWeight = page?.takeIf {
                staying
            }?.let { bodyWeight(it.exercise, screen, asked, detail.bodyWeightGrams) },
            correction = screen.correction.takeIf { staying },
            // A question goes on top; the text is still there after it.
            note = note.takeIf { staying && question == null }
        )
    }

    /** Reads the workout again, after that failed. */
    fun retry() = attempt.update { it + 1 }

    private fun read(detail: WorkoutDetail?) {
        gone = detail == null
        if (detail == null) return
        val before = saved
        val first = before == null
        saved = detail
        val swappedIn = before?.replacement(screen.value.selected, detail)
        if (swappedIn != null) {
            screen.update { it.showing(swappedIn) }
        } else if (screen.value.selected?.let { detail.lists(it) } != true) {
            screen.update { it.showing(detail.openingExercise()) }
        }
        if (first) {
            resumeRest(detail)
            checkStale()
        } else {
            detail.newestSetExercise()?.let { rest.upNext(detail.nextAfter(it)) }
        }
    }

    /** If the app was closed during a rest, what is left of it counts from the last set. */
    private fun resumeRest(detail: WorkoutDetail) {
        val last = detail.newestSetExercise() ?: return
        val next = detail.nextAfter(last) ?: return
        val loggedAt = last.logged().maxBy { it.sequence }.loggedAt
        // Skipped, or an undo since: that rest is not to come back.
        if (rest.stoppedSince(loggedAt)) return
        val ago = now() - loggedAt
        val length = last.restSeconds * 1_000L
        // A clock moved back since gives a time that can't be trusted.
        if (ago in 0 until length) rest.resume(length - ago, next)
    }

    /** The rest after a set that has just been saved. */
    private fun startRest(exercise: WorkoutExercise, set: MainButton.Log) {
        val next = saved?.restLeadsTo(
            exercise,
            set.warmUp,
            logged = set.setNumber.takeUnless { set.warmUp }
        )
        if (next == null) rest.stop() else rest.start(exercise.restSeconds, next)
    }

    /**
     * Asks before going on with a workout left for hours, and drops one that has
     * nothing in it. Called on opening and each time the screen comes back.
     */
    fun checkStale() {
        val detail = saved ?: return
        if (gone || screen.value.left || screen.value.ending) return
        if (!isStale(maxOf(detail.lastActivity, keptAt), now())) return
        if (detail.loggedCount == 0) {
            leave()
        } else {
            screen.update { it.copy(stale = true) }
        }
    }

    private fun selectedExercise(): WorkoutExercise? =
        saved?.exercises?.firstOrNull { it.exerciseId == screen.value.selected }

    fun select(exerciseId: String) {
        commitTyped()
        screen.update { it.showing(exerciseId).copy(saveFailed = false) }
    }

    /** Makes the next set of the shown exercise a warm-up, or not. */
    fun setWarmUp(on: Boolean) {
        commitTyped()
        if (settling || screen.value.ending || screen.value.left) return
        val exercise = selectedExercise() ?: return
        val warmUp = WarmUpOn(exercise.exerciseId, exercise.nextWarmUpNumber()).takeIf { on }
        screen.update { it.copy(warmUp = warmUp) }
    }

    /** The main button moving on, which a second tap on the log button must not reach. */
    fun nextTapped(exerciseId: String) {
        if (!settling) select(exerciseId)
    }

    /** Takes the shown exercise out of today's list. */
    fun removeExercise() {
        commitTyped()
        if (saving || screen.value.ending || screen.value.left) return
        val id = selectedExercise()?.exerciseId ?: return
        saving = true
        screen.update { it.copy(saveFailed = false) }
        val removed = queue.submit { workouts.removeExercise(workoutId, id) }
        viewModelScope.launch {
            val done = removed.await().getOrDefault(false)
            saving = false
            if (!done) screen.update { it.copy(saveFailed = true) }
        }
    }

    /** Opens one more row once the planned sets are done. */
    fun addSet() {
        val exercise = selectedExercise() ?: return
        if (!exercise.plannedDone()) return
        screen.update {
            it.copy(extraSets = it.extraSets + (exercise.exerciseId to exercise.nextNumber()))
        }
    }

    /** [unit] is the one the box shows, so what is typed in it is read in it. */
    fun startTyping(field: PlanField, unit: WeightUnit) {
        val id = screen.value.selected ?: return
        screen.update { it.copy(typing = Typing(id, field, unit)) }
    }

    fun typed(text: String) {
        screen.update { it.copy(typing = it.typing?.copy(text = text)) }
    }

    fun commitTyped() {
        val typing = screen.value.typing ?: return
        screen.update { it.copy(typing = null) }
        val text = typing.text ?: return
        val exercise = saved?.exercises?.firstOrNull { it.exerciseId == typing.exerciseId }
            ?: return
        // Read as last time's weight where it shows the same, as the boxes do.
        val earned = exercise.earnedBeforeFirstSet()
        change(exercise, typing.field) { it.typed(typing.field, text, typing.unit, earned) }
    }

    fun lighter(unit: WeightUnit) = stepWeight(unit) { it.lighter(unit) }

    fun heavier(unit: WeightUnit) = stepWeight(unit) { it.heavier(unit) }

    /**
     * A step that lands on what last time's earned weight shows as gives its exact
     * grams, which pounds would otherwise miss, and the hint with them.
     */
    private fun stepWeight(unit: WeightUnit, edit: (PreFill) -> PreFill) {
        commitTyped()
        val exercise = selectedExercise() ?: return
        val earned = exercise.earnedBeforeFirstSet()
        change(exercise, PlanField.Weight) { edit(it).readingAs(earned, unit) }
    }

    /** The hint's tap. It hides the hint, so a second one changes nothing. */
    fun goHeavier(unit: WeightUnit) {
        commitTyped()
        val exercise = selectedExercise() ?: return
        val from = exercise.heavierFrom(screen.value) ?: return
        change(exercise, PlanField.Weight) { it.copy(weightGrams = weightAbove(from, unit)) }
    }

    fun fewerReps() = stepReps(-1)

    fun moreReps() = stepReps(1)

    /** From blank, either button starts at today's previous set, or 1. */
    private fun stepReps(by: Int) {
        val previous = selectedExercise()?.sets?.maxByOrNull { it.setNumber }?.reps
        step(PlanField.Reps) { numbers ->
            numbers.withReps(numbers.reps?.let { it + by } ?: previous ?: 1)
        }
    }

    /** A button's tap, after whatever was being typed. */
    private fun step(field: PlanField, edit: (PreFill) -> PreFill) {
        commitTyped()
        change(selectedExercise() ?: return, field, edit)
    }

    private fun change(exercise: WorkoutExercise, field: PlanField, edit: (PreFill) -> PreFill) {
        val old = exercise.numbers(screen.value)
        val new = edit(old)
        if (new == old) return

        val value = when (field) {
            PlanField.Weight -> new.weightGrams
            PlanField.Reps -> new.reps?.toLong()
            PlanField.Sets -> return
        }
        val next = exercise.nextNumber()
        screen.update {
            val draft = it.drafts[exercise.exerciseId]?.takeIf { draft -> draft.setNumber == next }
            val changed = draft?.changed.orEmpty() + (field to value)
            it.copy(
                drafts = it.drafts + (exercise.exerciseId to Draft(next, changed)),
                saveFailed = false
            )
        }
    }

    fun log() {
        commitTyped()
        if (settling || screen.value.ending || screen.value.left) return
        val detail = saved ?: return
        val exercise = selectedExercise() ?: return
        val numbers = exercise.numbers(screen.value)
        val extra = exercise.extraOpen(screen.value)
        val warmUp = exercise.warmUpOn(screen.value)
        val button =
            button(detail, exercise, numbers, extra, warmUp) as? MainButton.Log ?: return
        if (!button.enabled) return
        val draft = screen.value.drafts[exercise.exerciseId]

        saving = true
        settling = true
        screen.update { it.copy(saveFailed = false) }
        val logged = queue.submit {
            workouts.logSet(
                workoutId = workoutId,
                exerciseId = exercise.exerciseId,
                setNumber = button.setNumber,
                weightGrams = numbers.weightGrams ?: 0,
                reps = checkNotNull(numbers.reps),
                warmUp = button.warmUp
            ).also { if (it) startRest(exercise, button) }
        }
        viewModelScope.launch {
            val result = logged.await()
            saving = false
            if (result.isFailure) screen.update { it.copy(saveFailed = true) }
            if (button.warmUp && result.getOrNull() == true) {
                warmUpLogged(exercise.exerciseId, draft)
            }
            delay(SETTLE_MILLIS)
            settling = false
        }
    }

    /**
     * The switch goes off, and the boxes return to the working set's numbers,
     * unless they were changed since the tap.
     */
    private fun warmUpLogged(exerciseId: String, draft: Draft?) {
        screen.update {
            val drafts =
                if (it.drafts[exerciseId] == draft) it.drafts - exerciseId else it.drafts
            it.copy(warmUp = null, drafts = drafts)
        }
    }

    /** Removes the newest set and shows its exercise. */
    fun undo() {
        commitTyped()
        if (saving || screen.value.ending) return
        val id = saved?.newestSetExercise()?.exerciseId ?: return
        saving = true
        screen.update { it.copy(saveFailed = false) }
        val undone = queue.submit {
            workouts.undoLastSet(workoutId)
            rest.stop()
        }
        viewModelScope.launch {
            val result = undone.await()
            saving = false
            screen.update {
                when {
                    result.isFailure -> it.copy(saveFailed = true)
                    it.selected == id -> it
                    else -> it.showing(id)
                }
            }
        }
    }

    /** By id, as a warm-up and a working set can share a number. */
    fun openCorrection(setId: String) {
        commitTyped()
        if (saving || screen.value.ending || screen.value.left) return
        val exercise = selectedExercise() ?: return
        val set = exercise.logged().firstOrNull { it.id == setId } ?: return
        val correction = set.toCorrection(warmUp = set in exercise.warmUps)
        screen.update { it.copy(correction = correction, saveFailed = false) }
    }

    fun correctionLighter(unit: WeightUnit) = correct { it.lighter(unit) }

    fun correctionHeavier(unit: WeightUnit) = correct { it.heavier(unit) }

    fun correctionFewerReps() = correct { it.fewerReps() }

    fun correctionMoreReps() = correct { it.moreReps() }

    fun correctionTyped(field: PlanField, text: String, unit: WeightUnit) =
        correct { it.typed(field, text, unit) }

    private fun correct(edit: (Correction) -> Correction) {
        screen.update { it.copy(correction = it.correction?.let(edit)) }
    }

    fun saveCorrection() {
        val correction = screen.value.correction?.takeIf { it.canSave } ?: return
        // Only a logged set is opened here.
        val setId = checkNotNull(correction.setId)
        val weight = checkNotNull(correction.savedWeightGrams)
        val reps = checkNotNull(correction.reps)
        screen.update { it.copy(correction = correction.copy(saving = true, failed = false)) }
        val saved = queue.submit { workouts.correctSet(setId, weight, reps) }
        viewModelScope.launch {
            val failed = saved.await().isFailure
            screen.update {
                // The panel may have been closed, or opened on another set, meanwhile.
                val open = it.correction?.takeIf { open -> open.setId == correction.setId }
                when {
                    open == null -> it.copy(saveFailed = failed)
                    failed -> it.copy(correction = open.copy(saving = false, failed = true))
                    else -> it.copy(correction = null)
                }
            }
        }
    }

    fun closeCorrection() {
        screen.update { it.copy(correction = null) }
    }

    /** Writes the note of the shown exercise, which the save keeps to. */
    fun editNote() {
        commitTyped()
        if (screen.value.ending || screen.value.left) return
        val exercise = selectedExercise() ?: return
        notes.open(exercise.exerciseId, exercise.name, EXERCISE_NOTE_LENGTH, exercise.note)
    }

    fun typedNote(text: String) = notes.typed(text)

    fun closeNote() = notes.close()

    fun saveNote() = notes.save()

    fun askBodyWeight() {
        commitTyped()
        weight.ask()
    }

    fun cancelBodyWeight() = weight.cancel()

    fun saveBodyWeight(grams: Long) = weight.save(grams)

    fun skipRest() = rest.stop()

    /** The rest already running can now be shown off screen. */
    fun notificationsAllowed() = rest.refresh()

    /** The Finish button: asks first if sets are left or nothing is logged. */
    fun finishTapped() {
        commitTyped()
        if (settling || saving || screen.value.ending || screen.value.left) return
        val detail = saved ?: return
        val left = setsLeft(detail.progress())
        when {
            detail.volumeGrams == null -> ask(discardQuestion(detail))
            left > 0 -> ask(WorkoutQuestion.SetsLeft(left))
            else -> finish()
        }
    }

    fun askDiscard() {
        commitTyped()
        ask(discardQuestion(saved ?: return))
    }

    private fun discardQuestion(detail: WorkoutDetail) =
        WorkoutQuestion.Discard(detail.loggedCount, onlyWarmUps = detail.onlyWarmUps)

    private fun ask(question: WorkoutQuestion) {
        screen.update { it.copy(asked = question, saveFailed = false) }
    }

    /** Cancels a question that was asked for by a tap. */
    fun closeQuestion() {
        screen.update { it.copy(asked = null) }
    }

    /** Goes on with a workout left for hours. */
    fun keepGoing() {
        keptAt = now()
        screen.update { it.copy(stale = false, saveFailed = false) }
    }

    fun finish() {
        commitTyped()
        end { workouts.finish(workoutId) }
    }

    fun discard() = end { workouts.discard(workoutId) }

    /** Finishes or discards, and leaves once that is saved. */
    private fun end(write: suspend () -> Any) {
        if (screen.value.ending || screen.value.left) return
        screen.update { it.copy(ending = true, asked = null, saveFailed = false) }
        // The rest timer stops by itself once the workout is no longer open.
        val ended: Deferred<Result<Any>> = queue.submit(write)
        viewModelScope.launch {
            val result = ended.await()
            screen.update {
                if (result.isFailure) {
                    it.copy(ending = false, saveFailed = true)
                } else if (result.getOrNull() == FinishResult.OnlyWarmUps && !it.left) {
                    // Only if a working set went since the tap: stay, and offer to discard.
                    // The screen may not have read that yet.
                    val asked = saved?.let(::discardQuestion)?.copy(onlyWarmUps = true)
                    it.copy(ending = false, asked = asked)
                } else {
                    // Left already, the screen has gone where it was going.
                    val finished = !it.left && result.getOrNull() is FinishResult.Finished
                    it.copy(left = true, finished = finished)
                }
            }
        }
    }

    /** Leaves the workout open, unless nothing was logged. */
    fun leave() {
        if (screen.value.left) return
        screen.update { it.copy(left = true) }
        queue.submit { workouts.discardIfEmpty(workoutId) }
    }

    fun closed() {
        screen.update { it.copy(closed = true) }
    }

    /**
     * The screen is on top. Reopened while still sliding away, it is the same one,
     * which has left and would otherwise ignore every tap.
     */
    fun shownAgain() {
        screen.update { if (it.closed) it.copy(left = false, closed = false) else it }
    }
}
