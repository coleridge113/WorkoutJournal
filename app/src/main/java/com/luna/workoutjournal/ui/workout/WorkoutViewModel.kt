package com.luna.workoutjournal.ui.workout

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.luna.workoutjournal.data.WorkoutRepository
import com.luna.workoutjournal.domain.ExerciseProgress
import com.luna.workoutjournal.domain.Plan
import com.luna.workoutjournal.domain.PreFill
import com.luna.workoutjournal.domain.SetValues
import com.luna.workoutjournal.domain.VolumeGoal
import com.luna.workoutjournal.domain.WorkoutDetail
import com.luna.workoutjournal.domain.WorkoutExercise
import com.luna.workoutjournal.domain.WorkoutSet
import com.luna.workoutjournal.domain.nextUnfinished
import com.luna.workoutjournal.domain.preFill
import com.luna.workoutjournal.domain.volumeGoal
import com.luna.workoutjournal.ui.playlists.PlanField
import com.luna.workoutjournal.ui.playlists.typedPlan
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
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
    val saveFailed: Boolean = false
)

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
    val button: MainButton
)

data class SetRow(
    val number: Int,
    val lastTime: SetValues?,
    val today: WorkoutSet?,
    val isNext: Boolean
)

sealed interface MainButton {
    data class Log(val setNumber: Int, val enabled: Boolean) : MainButton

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
    val typing: Typing? = null,
    val finishing: Boolean = false,
    val left: Boolean = false,
    val closed: Boolean = false,
    val saveFailed: Boolean = false
)

/** One workout in progress. Writes go through [queue], so leaving doesn't stop them. */
class WorkoutViewModel(
    private val workoutId: String,
    private val workouts: WorkoutRepository,
    private val queue: WorkoutQueue
) : ViewModel() {
    private val screen = MutableStateFlow(Screen())

    /** The workout as last read. Kept once it is gone, so the screen leaves with it. */
    private var saved: WorkoutDetail? = null
    private var gone = false

    /** A set is being saved. */
    private var saving = false

    /** A set is being saved, or has only just been. */
    private var settling = false

    val uiState: StateFlow<WorkoutUiState> =
        combine(screen, workouts.workout(workoutId).onEach(::read)) { screen, _ ->
            WorkoutUiState(
                page = saved?.let { page(it, screen) },
                close = (gone || screen.left) && !screen.closed,
                saveFailed = screen.saveFailed
            )
        }.stateIn(viewModelScope, SharingStarted.Lazily, WorkoutUiState())

    private fun read(detail: WorkoutDetail?) {
        gone = detail == null
        if (detail == null) return
        saved = detail
        if (detail.exercises.none { it.exerciseId == screen.value.selected }) {
            screen.update { it.copy(selected = detail.openingExercise()) }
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

    private fun WorkoutExercise.nextSetNumber() = (sets.maxOfOrNull { it.setNumber } ?: 0) + 1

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
        val button = button(detail, exercise, numbers)
        val rowCount = maxOf(exercise.plan.sets, next - 1)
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
                    isNext = button is MainButton.Log && number == next
                )
            },
            weightGrams = numbers.weightGrams,
            reps = numbers.reps,
            button = button
        )
    }

    private fun button(
        detail: WorkoutDetail,
        exercise: WorkoutExercise,
        numbers: PreFill
    ): MainButton {
        if (exercise.sets.size >= exercise.plan.sets) {
            val next = nextUnfinished(detail.progress(), exercise.exerciseId)
                ?: return MainButton.Finish
            return MainButton.Next(next, detail.exercises.first { it.exerciseId == next }.name)
        }
        val share = exercise.sharePercent
        val enabled = share != null &&
            numbers.reps != null &&
            // A blank weight is nothing added to the body's.
            (numbers.weightGrams != null || share > 0) &&
            (share == 0 || detail.bodyWeightGrams != null)
        return MainButton.Log(exercise.nextSetNumber(), enabled)
    }

    private fun selectedExercise(): WorkoutExercise? =
        saved?.exercises?.firstOrNull { it.exerciseId == screen.value.selected }

    fun select(exerciseId: String) {
        commitTyped()
        screen.update { it.copy(selected = exerciseId, saveFailed = false) }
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
        if (settling || screen.value.finishing || screen.value.left) return
        val detail = saved ?: return
        val exercise = selectedExercise() ?: return
        val numbers = exercise.numbers(screen.value)
        val button = button(detail, exercise, numbers) as? MainButton.Log ?: return
        if (!button.enabled) return

        saving = true
        settling = true
        screen.update { it.copy(saveFailed = false) }
        val saved = queue.submit {
            workouts.logSet(
                workoutId = workoutId,
                exerciseId = exercise.exerciseId,
                setNumber = button.setNumber,
                weightGrams = numbers.weightGrams ?: 0,
                reps = checkNotNull(numbers.reps)
            )
        }
        viewModelScope.launch {
            val result = saved.await()
            saving = false
            if (result.isFailure) screen.update { it.copy(saveFailed = true) }
            delay(SETTLE_MILLIS)
            settling = false
        }
    }

    /** Removes the newest set and shows its exercise. */
    fun undo() {
        commitTyped()
        if (saving || screen.value.finishing) return
        val id = saved?.newestSetExercise()?.exerciseId ?: return
        saving = true
        screen.update { it.copy(saveFailed = false) }
        val undone = queue.submit { workouts.undoLastSet(workoutId) }
        viewModelScope.launch {
            val result = undone.await()
            saving = false
            screen.update {
                if (result.isFailure) it.copy(saveFailed = true) else it.copy(selected = id)
            }
        }
    }

    fun finish() {
        commitTyped()
        if (screen.value.finishing || screen.value.left) return
        screen.update { it.copy(finishing = true, saveFailed = false) }
        val finished = queue.submit { workouts.finish(workoutId) }
        viewModelScope.launch {
            val failed = finished.await().isFailure
            screen.update {
                if (failed) it.copy(finishing = false, saveFailed = true) else it.copy(left = true)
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
