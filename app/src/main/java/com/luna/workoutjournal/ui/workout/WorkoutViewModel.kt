package com.luna.workoutjournal.ui.workout

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.luna.workoutjournal.data.WorkoutRepository
import com.luna.workoutjournal.domain.BODY_WEIGHT_GRAMS
import com.luna.workoutjournal.domain.ExerciseProgress
import com.luna.workoutjournal.domain.FinishResult
import com.luna.workoutjournal.domain.Plan
import com.luna.workoutjournal.domain.PreFill
import com.luna.workoutjournal.domain.SetValues
import com.luna.workoutjournal.domain.VolumeGoal
import com.luna.workoutjournal.domain.WorkoutDetail
import com.luna.workoutjournal.domain.WorkoutExercise
import com.luna.workoutjournal.domain.WorkoutSet
import com.luna.workoutjournal.domain.isStale
import com.luna.workoutjournal.domain.nextUnfinished
import com.luna.workoutjournal.domain.preFill
import com.luna.workoutjournal.domain.setsLeft
import com.luna.workoutjournal.domain.volumeGoal
import com.luna.workoutjournal.ui.playlists.PlanField
import com.luna.workoutjournal.ui.playlists.typedPlan
import java.time.LocalDate
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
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

/** The numbers of the next set, each of which can be changed. */
enum class SetField { Weight, Reps }

data class WorkoutUiState(
    /** Null while loading. */
    val page: WorkoutPage? = null,
    /** The screen should close, then call [WorkoutViewModel.closed]. */
    val close: Boolean = false,
    /** With [close]: the workout was finished, so its result is what comes next. */
    val showResult: Boolean = false,
    val saveFailed: Boolean = false,
    /** What has to be answered before going on. */
    val question: WorkoutQuestion? = null,
    /** Set while asking for the body weight. */
    val bodyWeight: BodyWeightQuestion? = null,
    /** Set while a logged set is being corrected. */
    val correction: Correction? = null,
    /** Whole seconds of rest left; null when not resting. */
    val restLeft: Int? = null
)

sealed interface WorkoutQuestion {
    /** Finish was tapped with planned sets still to do. */
    data class SetsLeft(val count: Int) : WorkoutQuestion

    /** Whether to delete the workout and its [setCount] sets. */
    data class Discard(val setCount: Int) : WorkoutQuestion

    /** The workout was left for hours. [failed] if finishing or discarding it didn't save. */
    data class Stale(val playlistName: String, val date: LocalDate, val failed: Boolean = false) :
        WorkoutQuestion
}

data class BodyWeightQuestion(
    /** The saved one, when changing it. */
    val currentGrams: Long?,
    val saving: Boolean = false,
    val failed: Boolean = false
)

/** A logged set's numbers as they are being changed. A null one is blank. */
data class Correction(
    val setId: String,
    val setNumber: Int,
    val sharePercent: Int,
    val weightGrams: Long?,
    val reps: Int?,
    val saving: Boolean = false,
    val failed: Boolean = false
) {
    /** The weight to save: a blank one is nothing added to the body's. */
    val savedWeightGrams: Long? get() = weightGrams ?: 0L.takeIf { sharePercent > 0 }

    val canSave: Boolean get() = savedWeightGrams != null && reps != null && !saving
}

data class WorkoutPage(
    val playlistName: String,
    /** Null before the first set. */
    val volumeGrams: Long?,
    val volume: VolumeGoal,
    val tabs: List<ExerciseTab>,
    val exercise: ShownExercise,
    val canUndo: Boolean
)

data class ExerciseTab(
    val exerciseId: String,
    val name: String,
    val loggedSets: Int,
    val plannedSets: Int,
    val selected: Boolean
) {
    val done: Boolean get() = loggedSets >= plannedSets
}

data class ShownExercise(
    val id: String,
    val name: String,
    /** Its place in today's list, from 1. */
    val number: Int,
    val count: Int,
    val sharePercent: Int?,
    /** The saved body weight, only if this exercise counts it. */
    val bodyWeightGrams: Long?,
    val rows: List<SetRow>,
    /** What the next set will be logged with; null is blank. */
    val weightGrams: Long?,
    val reps: Int?,
    val button: MainButton,
    /** The planned sets are done and no extra row is open. */
    val canAddSet: Boolean,
    /** There are planned sets left to give another exercise. */
    val canSwap: Boolean,
    /** Nothing is logged for it and another exercise would be left. */
    val canRemove: Boolean
)

data class SetRow(
    val number: Int,
    val lastTime: SetValues?,
    val today: WorkoutSet?,
    val isNext: Boolean
)

sealed interface MainButton {
    data class Log(val setNumber: Int, val enabled: Boolean) : MainButton

    /** A set can't be logged until the body weight it counts is known. */
    data object AddBodyWeight : MainButton

    data class Next(val exerciseId: String, val name: String) : MainButton

    data object Finish : MainButton
}

/** Numbers changed for one set and not yet logged. A null value is blank. */
private data class Draft(val setNumber: Int, val changed: Map<SetField, Long?>)

/** A number being typed. [text] is null until the field reports it. */
private data class Typing(val exerciseId: String, val field: SetField, val text: String? = null)

private data class Screen(
    val selected: String? = null,
    val drafts: Map<String, Draft> = emptyMap(),
    /** The number of the set each exercise got a row for, past its plan. */
    val extraSets: Map<String, Int> = emptyMap(),
    val typing: Typing? = null,
    /** Being finished or discarded. */
    val ending: Boolean = false,
    val left: Boolean = false,
    /** Left by finishing. */
    val finished: Boolean = false,
    val closed: Boolean = false,
    val saveFailed: Boolean = false,
    val asked: WorkoutQuestion? = null,
    val stale: Boolean = false,
    /** The body weight was asked for by a tap. */
    val bodyWeightOpen: Boolean = false,
    /** Given or cancelled once, so it isn't asked again unprompted. */
    val bodyWeightAnswered: Boolean = false,
    val bodyWeightSaving: Boolean = false,
    val bodyWeightFailed: Boolean = false,
    val correction: Correction? = null,
    /** Swapped in, to be shown once it is read. */
    val arriving: String? = null
)

/** One workout in progress. Writes go through [queue], so leaving doesn't stop them. */
class WorkoutViewModel(
    private val workoutId: String,
    private val workouts: WorkoutRepository,
    private val queue: WorkoutQueue,
    private val rest: RestTimer,
    private val now: () -> Long = System::currentTimeMillis
) : ViewModel() {
    private val screen = MutableStateFlow(Screen())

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

    val uiState: StateFlow<WorkoutUiState> =
        combine(screen, workouts.workout(workoutId).onEach(::read), restLeft) { screen, _, left ->
            state(screen).copy(restLeft = left)
        }.stateIn(viewModelScope, SharingStarted.Lazily, WorkoutUiState())

    private fun state(screen: Screen): WorkoutUiState {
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
            bodyWeight = page?.takeIf { staying }?.let { bodyWeight(it.exercise, screen) },
            correction = screen.correction.takeIf { staying }
        )
    }

    private fun question(detail: WorkoutDetail, screen: Screen): WorkoutQuestion? = screen.asked
        ?: WorkoutQuestion.Stale(detail.playlistName, detail.date, screen.saveFailed)
            .takeIf { screen.stale }

    private fun bodyWeight(exercise: ShownExercise, screen: Screen): BodyWeightQuestion? {
        val current = saved?.bodyWeightGrams
        val unprompted = !screen.bodyWeightAnswered &&
            current == null &&
            (exercise.sharePercent ?: 0) > 0 &&
            !screen.stale &&
            screen.asked == null
        if (!screen.bodyWeightOpen && !unprompted) return null
        return BodyWeightQuestion(current, screen.bodyWeightSaving, screen.bodyWeightFailed)
    }

    private fun read(detail: WorkoutDetail?) {
        gone = detail == null
        if (detail == null) return
        val first = saved == null
        saved = detail
        val arriving = screen.value.arriving?.takeIf { detail.lists(it) }
        if (arriving != null) {
            screen.update { it.copy(selected = arriving, arriving = null) }
        } else if (screen.value.selected?.let { detail.lists(it) } != true) {
            screen.update { it.copy(selected = detail.openingExercise()) }
        }
        if (first) {
            resumeRest(detail)
            checkStale()
        } else {
            detail.newestSetExercise()?.let { rest.upNext(detail.nextSet(it.exerciseId)) }
        }
    }

    /** If the app was closed during a rest, what is left of it counts from the last set. */
    private fun resumeRest(detail: WorkoutDetail) {
        val last = detail.newestSetExercise() ?: return
        val next = detail.nextSet(last.exerciseId) ?: return
        val ago = now() - last.sets.maxBy { it.sequence }.loggedAt
        val length = last.restSeconds * 1_000L
        // A clock moved back since gives a time that can't be trusted.
        if (ago in 0 until length) rest.resume(length - ago, next)
    }

    /**
     * What comes after a set of [exerciseId], by today's list; null with every
     * planned set done. [logged] is a set just saved, which may not be read yet.
     */
    private fun WorkoutDetail.nextSet(exerciseId: String, logged: Int? = null): NextSet? {
        val numbers = exercises.associate { exercise ->
            val read = exercise.sets.map { it.setNumber }
            val unread = logged?.takeIf { exercise.exerciseId == exerciseId }
            exercise.exerciseId to (read + listOfNotNull(unread)).toSet()
        }
        val progress = exercises.map {
            ExerciseProgress(it.exerciseId, it.plan.sets, numbers.getValue(it.exerciseId).size)
        }
        if (setsLeft(progress) == 0) return null

        val here = progress.firstOrNull { it.id == exerciseId }
        val id = here?.takeIf { it.setsLeft > 0 }?.id
            ?: nextUnfinished(progress, exerciseId)
        val exercise = exercises.firstOrNull { it.exerciseId == id } ?: return null
        return NextSet(exercise.name, (numbers.getValue(exercise.exerciseId).maxOrNull() ?: 0) + 1)
    }

    /** The rest after a set that has just been saved. */
    private fun startRest(exercise: WorkoutExercise, setNumber: Int) {
        val next = saved?.nextSet(exercise.exerciseId, setNumber)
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
        if (detail.volumeGrams == null) {
            leave()
        } else {
            screen.update { it.copy(stale = true) }
        }
    }

    /** The exercise of the last set, or the next unfinished one if that is done. */
    private fun WorkoutDetail.openingExercise(): String? {
        val last = newestSetExercise()
            ?: return nextUnfinished(progress(), "") ?: exercises.firstOrNull()?.exerciseId
        return if (last.sets.size < last.plan.sets) {
            last.exerciseId
        } else {
            nextUnfinished(progress(), last.exerciseId) ?: last.exerciseId
        }
    }

    private fun WorkoutDetail.newestSetExercise(): WorkoutExercise? = exercises
        .filter { it.sets.isNotEmpty() }
        .maxByOrNull { exercise -> exercise.sets.maxOf { it.sequence } }

    private fun WorkoutDetail.progress() =
        exercises.map { ExerciseProgress(it.exerciseId, it.plan.sets, it.sets.size) }

    private fun WorkoutDetail.setCount() = exercises.sumOf { it.sets.size }

    private fun WorkoutDetail.lists(exerciseId: String) =
        exercises.any { it.exerciseId == exerciseId }

    private fun WorkoutExercise.nextSetNumber() = (sets.maxOfOrNull { it.setNumber } ?: 0) + 1

    private fun WorkoutExercise.plannedDone() = sets.size >= plan.sets

    private fun WorkoutExercise.extraOpen(screen: Screen) =
        plannedDone() && screen.extraSets[exerciseId] == nextSetNumber()

    /** The next set's numbers: what was changed here, over the pre-fill. */
    private fun WorkoutExercise.numbers(screen: Screen): PreFill {
        val next = nextSetNumber()
        val filled = preFill(
            setNumber = next,
            lastTimeSets = lastTimeSets,
            todaySets = sets.map { SetValues(it.setNumber, it.weightGrams, it.reps) },
            planned = PreFill(plan.weightGrams, plan.reps)
        )
        val changed = screen.drafts[exerciseId]?.takeIf { it.setNumber == next }?.changed.orEmpty()
        val numbers = PreFill(
            weightGrams = if (SetField.Weight in changed) {
                changed[SetField.Weight]
            } else {
                filled.weightGrams
            },
            reps = if (SetField.Reps in changed) changed[SetField.Reps]?.toInt() else filled.reps
        )
        // What is in a box being typed counts already, so the log button follows it.
        val typing = screen.typing?.takeIf { it.exerciseId == exerciseId }
        return typing?.text?.let { numbers.typed(typing.field, it) } ?: numbers
    }

    /** A plan stands in for the set, as it keeps weight and reps to the same limits. */
    private fun PreFill.typed(field: SetField, text: String): PreFill {
        val planField = when (field) {
            SetField.Weight -> PlanField.Weight
            SetField.Reps -> PlanField.Reps
        }
        val plan = typedPlan(Plan(reps = reps, weightGrams = weightGrams), planField, text)
        return PreFill(plan.weightGrams, plan.reps)
    }

    private fun page(detail: WorkoutDetail, screen: Screen): WorkoutPage? {
        val index = detail.exercises.indexOfFirst { it.exerciseId == screen.selected }
        val exercise = detail.exercises.getOrNull(index) ?: return null
        val volume = detail.volumeGrams
        return WorkoutPage(
            playlistName = detail.playlistName,
            volumeGrams = volume,
            volume = volumeGoal(volume, detail.earlierVolumes),
            tabs = detail.exercises.map {
                ExerciseTab(
                    exerciseId = it.exerciseId,
                    name = it.name,
                    loggedSets = it.sets.size,
                    plannedSets = it.plan.sets,
                    selected = it === exercise
                )
            },
            exercise = shown(detail, exercise, index, screen),
            canUndo = volume != null
        )
    }

    private fun shown(
        detail: WorkoutDetail,
        exercise: WorkoutExercise,
        index: Int,
        screen: Screen
    ): ShownExercise {
        val next = exercise.nextSetNumber()
        val numbers = exercise.numbers(screen)
        val extra = exercise.extraOpen(screen)
        val button = button(detail, exercise, numbers, extra)
        val logging = button is MainButton.Log || button == MainButton.AddBodyWeight
        val rowCount = maxOf(exercise.plan.sets, if (extra) next else next - 1)
        return ShownExercise(
            id = exercise.exerciseId,
            name = exercise.name,
            number = index + 1,
            count = detail.exercises.size,
            sharePercent = exercise.sharePercent,
            bodyWeightGrams =
                detail.bodyWeightGrams.takeIf { (exercise.sharePercent ?: 0) > 0 },
            rows = (1..rowCount).map { number ->
                SetRow(
                    number = number,
                    lastTime = exercise.lastTimeSets.firstOrNull { it.setNumber == number },
                    today = exercise.sets.firstOrNull { it.setNumber == number },
                    isNext = logging && number == next
                )
            },
            weightGrams = numbers.weightGrams,
            reps = numbers.reps,
            button = button,
            canAddSet = exercise.plannedDone() && !extra,
            canSwap = !exercise.plannedDone(),
            canRemove = exercise.sets.isEmpty() && detail.exercises.size > 1
        )
    }

    private fun button(
        detail: WorkoutDetail,
        exercise: WorkoutExercise,
        numbers: PreFill,
        extra: Boolean
    ): MainButton {
        if (exercise.plannedDone() && !extra) {
            val next = nextUnfinished(detail.progress(), exercise.exerciseId)
                ?: return MainButton.Finish
            return MainButton.Next(next, detail.exercises.first { it.exerciseId == next }.name)
        }
        val share = exercise.sharePercent
        if (share != null && share > 0 && detail.bodyWeightGrams == null) {
            return MainButton.AddBodyWeight
        }
        val enabled = share != null &&
            numbers.reps != null &&
            // A blank weight is nothing added to the body's.
            (numbers.weightGrams != null || share > 0)
        return MainButton.Log(exercise.nextSetNumber(), enabled)
    }

    private fun selectedExercise(): WorkoutExercise? =
        saved?.exercises?.firstOrNull { it.exerciseId == screen.value.selected }

    fun select(exerciseId: String) {
        commitTyped()
        screen.update { it.copy(selected = exerciseId, saveFailed = false) }
    }

    /** The main button moving on, which a second tap on the log button must not reach. */
    fun nextTapped(exerciseId: String) {
        if (!settling) select(exerciseId)
    }

    /** Shows an exercise just swapped in, which may not have been read yet. */
    fun swappedIn(exerciseId: String) {
        if (saved?.lists(exerciseId) == true) {
            select(exerciseId)
        } else {
            screen.update { it.copy(arriving = exerciseId) }
        }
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
            it.copy(extraSets = it.extraSets + (exercise.exerciseId to exercise.nextSetNumber()))
        }
    }

    fun startTyping(field: SetField) {
        val id = screen.value.selected ?: return
        screen.update { it.copy(typing = Typing(id, field)) }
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
        change(exercise, typing.field) { plan ->
            val typed = PreFill(plan.weightGrams, plan.reps).typed(typing.field, text)
            plan.copy(weightGrams = typed.weightGrams, reps = typed.reps)
        }
    }

    fun lighter() = step(SetField.Weight, Plan::lighter)

    fun heavier() = step(SetField.Weight, Plan::heavier)

    fun fewerReps() = stepReps(-1)

    fun moreReps() = stepReps(1)

    /** From blank, either button starts at today's previous set, or 1. */
    private fun stepReps(by: Int) {
        val previous = selectedExercise()?.sets?.maxByOrNull { it.setNumber }?.reps
        step(SetField.Reps) { plan ->
            plan.withReps(plan.reps?.let { it + by } ?: previous ?: 1)
        }
    }

    /** A button's tap, after whatever was being typed. */
    private fun step(field: SetField, edit: (Plan) -> Plan) {
        commitTyped()
        change(selectedExercise() ?: return, field, edit)
    }

    private fun change(exercise: WorkoutExercise, field: SetField, edit: (Plan) -> Plan) {
        val numbers = exercise.numbers(screen.value)
        val old = Plan(reps = numbers.reps, weightGrams = numbers.weightGrams)
        val new = edit(old)
        if (new == old) return

        val value = when (field) {
            SetField.Weight -> new.weightGrams
            SetField.Reps -> new.reps?.toLong()
        }
        val next = exercise.nextSetNumber()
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
        val button = button(detail, exercise, numbers, extra) as? MainButton.Log ?: return
        if (!button.enabled) return

        saving = true
        settling = true
        screen.update { it.copy(saveFailed = false) }
        val logged = queue.submit {
            workouts.logSet(
                workoutId = workoutId,
                exerciseId = exercise.exerciseId,
                setNumber = button.setNumber,
                weightGrams = numbers.weightGrams ?: 0,
                reps = checkNotNull(numbers.reps)
            ).also { if (it) startRest(exercise, button.setNumber) }
        }
        viewModelScope.launch {
            val result = logged.await()
            saving = false
            if (result.isFailure) screen.update { it.copy(saveFailed = true) }
            delay(SETTLE_MILLIS)
            settling = false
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
                if (result.isFailure) it.copy(saveFailed = true) else it.copy(selected = id)
            }
        }
    }

    fun openCorrection(setNumber: Int) {
        commitTyped()
        if (saving || screen.value.ending || screen.value.left) return
        val set = selectedExercise()?.sets?.firstOrNull { it.setNumber == setNumber } ?: return
        screen.update {
            it.copy(
                correction = Correction(
                    set.id,
                    set.setNumber,
                    set.sharePercent,
                    set.weightGrams,
                    set.reps
                ),
                saveFailed = false
            )
        }
    }

    fun correctionLighter() = correct(Plan::lighter)

    fun correctionHeavier() = correct(Plan::heavier)

    fun correctionFewerReps() = correct { it.withReps((it.reps ?: 2) - 1) }

    fun correctionMoreReps() = correct { it.withReps((it.reps ?: 0) + 1) }

    fun correctionTyped(field: SetField, text: String) = correct {
        val typed = PreFill(it.weightGrams, it.reps).typed(field, text)
        it.copy(weightGrams = typed.weightGrams, reps = typed.reps)
    }

    private fun correct(edit: (Plan) -> Plan) {
        screen.update {
            val correction = it.correction ?: return@update it
            val new = edit(Plan(reps = correction.reps, weightGrams = correction.weightGrams))
            it.copy(correction = correction.copy(weightGrams = new.weightGrams, reps = new.reps))
        }
    }

    fun saveCorrection() {
        val correction = screen.value.correction?.takeIf { it.canSave } ?: return
        val weight = checkNotNull(correction.savedWeightGrams)
        val reps = checkNotNull(correction.reps)
        screen.update { it.copy(correction = correction.copy(saving = true, failed = false)) }
        val saved = queue.submit { workouts.correctSet(correction.setId, weight, reps) }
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

    fun askBodyWeight() {
        commitTyped()
        screen.update { it.copy(bodyWeightOpen = true, bodyWeightFailed = false) }
    }

    fun cancelBodyWeight() {
        screen.update {
            it.copy(bodyWeightOpen = false, bodyWeightAnswered = true, bodyWeightFailed = false)
        }
    }

    fun saveBodyWeight(grams: Long) {
        if (screen.value.bodyWeightSaving || grams !in BODY_WEIGHT_GRAMS) return
        // Held open until the save is done, so a failed one can be tried again.
        screen.update {
            it.copy(bodyWeightOpen = true, bodyWeightSaving = true, bodyWeightFailed = false)
        }
        val saved = queue.submit { workouts.setBodyWeight(grams) }
        viewModelScope.launch {
            val failed = saved.await().isFailure
            screen.update {
                it.copy(
                    bodyWeightSaving = false,
                    bodyWeightFailed = failed,
                    bodyWeightOpen = failed && it.bodyWeightOpen,
                    bodyWeightAnswered = it.bodyWeightAnswered || !failed
                )
            }
        }
    }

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
            detail.setCount() == 0 -> ask(WorkoutQuestion.Discard(0))
            left > 0 -> ask(WorkoutQuestion.SetsLeft(left))
            else -> finish()
        }
    }

    fun askDiscard() {
        commitTyped()
        ask(WorkoutQuestion.Discard(saved?.setCount() ?: return))
    }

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
        val ended: Deferred<Result<Any>> = queue.submit { write().also { rest.stop() } }
        viewModelScope.launch {
            val result = ended.await()
            screen.update {
                if (result.isFailure) {
                    it.copy(ending = false, saveFailed = true)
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
}
