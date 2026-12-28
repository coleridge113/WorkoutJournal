package com.luna.workoutjournal.ui.workout

import com.luna.workoutjournal.domain.PreFill
import com.luna.workoutjournal.domain.SetValues
import com.luna.workoutjournal.domain.VolumeGoal
import com.luna.workoutjournal.domain.WeightUnit
import com.luna.workoutjournal.domain.WorkoutSet
import com.luna.workoutjournal.ui.playlists.PlanField
import java.time.LocalDate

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

/** A set's numbers as they are being changed. A null one is blank. */
data class Correction(
    /** Null for a set that isn't saved yet. */
    val setId: String?,
    val setNumber: Int,
    val sharePercent: Int,
    val weightGrams: Long?,
    val reps: Int?,
    /** The weight as the set started, which typing it back returns. */
    val loggedWeightGrams: Long?,
    val saving: Boolean = false,
    val failed: Boolean = false
) {
    /** The weight to save: a blank one is nothing added to the body's. */
    val savedWeightGrams: Long? get() = weightGrams ?: 0L.takeIf { sharePercent > 0 }

    val canSave: Boolean get() = savedWeightGrams != null && reps != null && !saving

    private val numbers get() = PreFill(weightGrams, reps)

    private fun withNumbers(new: PreFill) = copy(weightGrams = new.weightGrams, reps = new.reps)

    fun lighter(unit: WeightUnit) = withNumbers(numbers.lighter(unit))

    fun heavier(unit: WeightUnit) = withNumbers(numbers.heavier(unit))

    fun fewerReps() = withNumbers(numbers.withReps((reps ?: 2) - 1))

    fun moreReps() = withNumbers(numbers.withReps((reps ?: 0) + 1))

    fun typed(field: PlanField, text: String, unit: WeightUnit) =
        withNumbers(numbers.typed(field, text, unit, loggedWeightGrams))
}

/** A saved set's numbers, as a correction of it starts. */
internal fun WorkoutSet.toCorrection() = Correction(
    setId = id,
    setNumber = setNumber,
    sharePercent = sharePercent,
    weightGrams = weightGrams,
    reps = reps,
    loggedWeightGrams = weightGrams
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
