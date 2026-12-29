package com.luna.workoutjournal.ui.workout

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.luna.workoutjournal.data.ExerciseRepository
import com.luna.workoutjournal.data.WorkoutRepository
import com.luna.workoutjournal.domain.BAR_GRAMS
import com.luna.workoutjournal.domain.EXERCISE_NOTE_LENGTH
import com.luna.workoutjournal.domain.FinishResult
import com.luna.workoutjournal.domain.Loading
import com.luna.workoutjournal.domain.PreFill
import com.luna.workoutjournal.domain.Weight
import com.luna.workoutjournal.domain.WeightBox
import com.luna.workoutjournal.domain.WeightUnit
import com.luna.workoutjournal.domain.WorkoutDetail
import com.luna.workoutjournal.domain.WorkoutExercise
import com.luna.workoutjournal.domain.isStale
import com.luna.workoutjournal.domain.other
import com.luna.workoutjournal.domain.setsLeft
import com.luna.workoutjournal.domain.withBar
import com.luna.workoutjournal.domain.withPart
import com.luna.workoutjournal.ui.NoteEditing
import com.luna.workoutjournal.ui.Read
import com.luna.workoutjournal.ui.Reading
import com.luna.workoutjournal.ui.playlists.PlanField
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** How long after a save taps on the log button are still ignored. */
private const val SETTLE_MILLIS = 500L

/** The page without its note, and whether one being written is shown on it. */
private data class Built(val state: WorkoutUiState, val takesNote: Boolean)

/** One workout in progress. Writes go through [queue], so leaving doesn't stop them. */
class WorkoutViewModel(
    private val workoutId: String,
    private val workouts: WorkoutRepository,
    private val exercises: ExerciseRepository,
    private val queue: WorkoutQueue,
    private val rest: RestTimer,
    private val now: () -> Long = System::currentTimeMillis
) : ViewModel() {
    private val screen = MutableStateFlow(Screen())
    private val weight = BodyWeightAsking(viewModelScope, queue, workouts) { failed ->
        screen.update { it.copy(saveFailed = failed) }
    }
    val notes = NoteEditing(viewModelScope, queue, write = exercises::setNote)

    /** The workout as last read. Kept once it is gone, so the screen leaves with it. */
    private var saved: WorkoutDetail? = null
    private var gone = false

    /** The exercises whose loading, as chosen here, failed to save. */
    private val unsaved = mutableSetOf<String>()

    /** A set is being saved. */
    private var saving = false

    /** A set is being saved, or has only just been. */
    private var settling = false

    /** Active for a moment after a typed weight was dropped. */
    private var dropped: Job? = null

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

    private val reading = Reading { workouts.workout(workoutId) }

    val uiState: StateFlow<WorkoutUiState> =
        combine(
            screen,
            reading.reads.onEach { if (it is Read.Loaded) read(it.value) },
            weight.state
        ) { screen, latest, asked ->
            val built = built(screen, asked)
            built.copy(state = built.state.copy(loadFailed = latest == Read.Failed))
        }
            // Added after, so that neither typing a note nor the count builds the
            // page again.
            .combine(notes.state) { built, note ->
                built.state.copy(note = note.takeIf { built.takesNote })
            }
            .combine(restLeft) { state, left -> state.copy(restLeft = left) }
            .stateIn(viewModelScope, SharingStarted.Lazily, WorkoutUiState())

    private fun built(screen: Screen, asked: BodyWeightAsk): Built {
        val detail = saved
        val page = detail?.let { page(it, screen) }
        val staying = !gone && !screen.left
        val question = detail?.takeIf { staying }?.let { question(it, screen) }
        val state = WorkoutUiState(
            page = page,
            // Gone while ending is that write landing: its answer says where to go.
            close = (screen.left || (gone && !screen.ending)) && !screen.closed,
            showResult = screen.finished,
            saveFailed = screen.saveFailed,
            question = question,
            bodyWeight = page?.takeIf {
                staying
            }?.let { bodyWeight(it.exercise, screen, asked, detail.bodyWeightGrams) },
            bar = barSheet(screen).takeIf { staying },
            correction = screen.correction.takeIf { staying }
        )
        // A question goes on top; the text is still there after it.
        return Built(state, takesNote = staying && question == null)
    }

    private fun barSheet(screen: Screen): BarSheetState? {
        val detail = saved ?: return null
        val id = screen.bar?.exerciseId ?: return null
        val exercise = detail.exercises.firstOrNull { it.exerciseId == id } ?: return null
        val unit = exercise.shownUnit(detail.unit)
        val bar = exercise.barOn(screen, detail.unit) ?: return null
        return BarSheetState(exercise.name, bar, unit)
    }

    /** Reads the workout again, after that failed. */
    fun retry() = reading.retry()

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

    /** What is typed in [box] is read in it, whatever the unit is by then. */
    fun startTyping(box: WeightBox) = startTyping(PlanField.Weight, box)

    fun startTypingReps() = startTyping(PlanField.Reps, box = null)

    private fun startTyping(field: PlanField, box: WeightBox?) {
        val id = screen.value.selected ?: return
        keepOpen(box)
        val share = saved?.exercises?.firstOrNull { it.exerciseId == id }?.sharePercent
        screen.update { it.copy(typing = Typing(id, field, box, share)) }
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
        if (exercise.outdated(typing)) return ignoreLogForAMoment()
        // Read as last time's weight where it shows the same, as the boxes do.
        val earned = exercise.earnedBeforeFirstSet()
        change(exercise, typing.field) {
            it.typed(typing.field, text, typing.box, earned)
        }
    }

    /**
     * What was dropped may still be in the box as Log is tapped, or tapped again,
     * so neither tap saves what is there now.
     */
    private fun ignoreLogForAMoment() {
        dropped?.cancel()
        dropped = viewModelScope.launch { delay(SETTLE_MILLIS) }
    }

    fun lighter(box: WeightBox) = stepWeight(box) { it.lighter(box) }

    fun heavier(box: WeightBox) = stepWeight(box) { it.heavier(box) }

    /** Opens the box in the other unit for the next set of the shown exercise. */
    fun mix() {
        commitTyped()
        openOtherBox()
    }

    /** Takes away the part typed in the box in the other unit than [shown], and the box. */
    fun closeOtherBox(shown: WeightUnit) {
        commitTyped()
        val exercise = selectedExercise() ?: return
        val bar = exercise.barOn(screen.value, appUnit())
        val box = WeightBox(shown.other, shown, bar)
        change(exercise, PlanField.Weight) { it.copy(weight = it.weight.withPart(box, null)) }
        screen.update { it.copy(otherBox = null) }
    }

    /** A box in the other unit stays while it is changed, down to 0 too. */
    private fun keepOpen(box: WeightBox?) {
        if (box?.isMain == false) openOtherBox()
    }

    private fun openOtherBox() {
        val exercise = selectedExercise() ?: return
        screen.update { it.copy(otherBox = exercise.otherBoxOn()) }
    }

    /**
     * A step that lands on what last time's earned weight shows as gives its exact
     * grams, which pounds would otherwise miss, and the hint with them.
     */
    private fun stepWeight(box: WeightBox, edit: (PreFill) -> PreFill) {
        commitTyped()
        keepOpen(box)
        val exercise = selectedExercise() ?: return
        val earned = exercise.earnedBeforeFirstSet()
        change(exercise, PlanField.Weight) { edit(it).readingAs(earned, box.shown) }
    }

    /** The hint's tap. It hides the hint, so a second one changes nothing. */
    fun goHeavier(main: WeightBox) {
        commitTyped()
        val exercise = selectedExercise() ?: return
        val from = exercise.heavierFrom(screen.value, appUnit()) ?: return
        change(exercise, PlanField.Weight) { it.copy(weight = weightAbove(from, main)) }
    }

    /** The app's unit, as last read. */
    private fun appUnit() = checkNotNull(saved).unit

    /** Types the shown exercise per side, or as totals, and remembers it. */
    fun setPerSide(on: Boolean) {
        commitTyped()
        if (screen.value.ending || screen.value.left) return
        val exercise = selectedExercise() ?: return
        val old = exercise.loadingOn(screen.value)
        if (old.perSide == on) return
        val shownBefore = exercise.numbers(screen.value, appUnit()).weight
        val new = old.copy(perSide = on)
        screen.update {
            it.copy(loadings = it.loadings + (exercise.exerciseId to new), saveFailed = false)
        }
        // Off, a weight that had been raised to the bar stays as it was shown.
        if (!on) change(exercise, PlanField.Weight) { it.copy(weight = shownBefore) }
        remember(exercise.exerciseId, new)
    }

    fun openBar() {
        commitTyped()
        if (screen.value.ending || screen.value.left) return
        val exercise = selectedExercise() ?: return
        if (exercise.barOn(screen.value, appUnit()) == null) return
        val picked = exercise.loadingOn(screen.value).pickedBarGrams
        screen.update { it.copy(bar = BarOpen(exercise.exerciseId, picked)) }
    }

    /** Another bar under the same plates, at once; it is saved when the sheet closes. */
    fun changeBar(grams: Long) {
        commitTyped()
        val id = screen.value.bar?.exerciseId ?: return
        val exercise = saved?.exercises?.firstOrNull { it.exerciseId == id } ?: return
        val from = exercise.barOn(screen.value, appUnit()) ?: return
        val to = grams.coerceIn(BAR_GRAMS)
        val shownBefore = exercise.numbers(screen.value, appUnit()).weight
        val loading = exercise.loadingOn(screen.value).copy(pickedBarGrams = to)
        screen.update {
            it.copy(loadings = it.loadings + (id to loading), saveFailed = false)
        }
        val moved = shownBefore?.withBar(from, to, exercise.shownUnit(appUnit()))
        if (moved != null) change(exercise, PlanField.Weight) { it.copy(weight = moved) }
    }

    fun closeBar() {
        val open = screen.value.bar ?: return
        screen.update { it.copy(bar = null) }
        val loading = screen.value.loadings[open.exerciseId] ?: return
        if (loading.pickedBarGrams != open.picked || open.exerciseId in unsaved) {
            remember(open.exerciseId, loading)
        }
    }

    /** A choice that can't be saved stays for this screen. */
    private fun remember(exerciseId: String, loading: Loading) {
        val saved = queue.submit {
            exercises.setLoading(exerciseId, loading.perSide, loading.pickedBarGrams)
        }
        viewModelScope.launch {
            if (saved.await().isFailure) {
                unsaved += exerciseId
                screen.update { it.copy(saveFailed = true) }
            } else {
                unsaved -= exerciseId
            }
        }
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
        val old = exercise.numbers(screen.value, appUnit())
        val new = edit(old)
        if (new == old) return

        val next = exercise.nextNumber()
        screen.update {
            val changed = exercise.changedNumbers(it) + field
            val draft = Draft(next, changed, new, exercise.sharePercent)
            it.copy(
                drafts = it.drafts + (exercise.exerciseId to draft),
                saveFailed = false
            )
        }
    }

    fun log() {
        // Read before the box is committed, which keeps the weight it replaced.
        val unread = selectedExercise()?.unreadable(screen.value) == true
        commitTyped()
        if (unread || settling || dropped?.isActive == true) return
        if (screen.value.ending || screen.value.left) return
        val detail = saved ?: return
        val exercise = selectedExercise() ?: return
        val numbers = exercise.numbers(screen.value, detail.unit)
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
                weight = numbers.weight ?: Weight(0),
                reps = checkNotNull(numbers.reps),
                warmUp = button.warmUp,
                sharePercent = exercise.sharePercent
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
        val correction = set.toCorrection(exercise.unit, exercise.loadingOn(screen.value))
        screen.update { it.copy(correction = correction, saveFailed = false) }
    }

    fun adjust(change: SetChange) {
        screen.update { it.copy(correction = it.correction?.changed(change)) }
    }

    fun saveCorrection() {
        val correction = screen.value.correction?.takeIf { it.canSave } ?: return
        // Only a logged set is opened here.
        val setId = checkNotNull(correction.setId)
        val weight = checkNotNull(correction.savedWeight)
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
        closeBar()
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
        closeBar()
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
