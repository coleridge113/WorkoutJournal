package com.luna.workoutjournal.ui.workout

import com.luna.workoutjournal.domain.BAR_GRAMS
import com.luna.workoutjournal.domain.Loading
import com.luna.workoutjournal.domain.PreFill
import com.luna.workoutjournal.domain.SetValues
import com.luna.workoutjournal.domain.VolumeGoal
import com.luna.workoutjournal.domain.Weight
import com.luna.workoutjournal.domain.WeightBox
import com.luna.workoutjournal.domain.WeightUnit
import com.luna.workoutjournal.domain.WorkoutSet
import com.luna.workoutjournal.domain.countsBodyWeight
import com.luna.workoutjournal.domain.holdingBar
import com.luna.workoutjournal.domain.isMixed
import com.luna.workoutjournal.domain.other
import com.luna.workoutjournal.domain.part
import com.luna.workoutjournal.domain.readableWeight
import com.luna.workoutjournal.domain.withBar
import com.luna.workoutjournal.domain.withPart
import com.luna.workoutjournal.ui.NoteForm
import com.luna.workoutjournal.ui.playlists.PlanField
import java.time.LocalDate

data class WorkoutUiState(
    /** Null while loading. */
    val page: WorkoutPage? = null,
    /** The workout couldn't be read; [page] is then as last read, if it was. */
    val loadFailed: Boolean = false,
    /** The screen should close, then call [WorkoutViewModel.closed]. */
    val close: Boolean = false,
    /** With [close]: the workout was finished, so its result is what comes next. */
    val showResult: Boolean = false,
    val saveFailed: Boolean = false,
    /** What has to be answered before going on. */
    val question: WorkoutQuestion? = null,
    /** Set while asking for the body weight. */
    val bodyWeight: BodyWeightQuestion? = null,
    /** Set while the bar of the shown exercise is being picked. */
    val bar: BarSheetState? = null,
    /** Set while a logged set is being corrected. */
    val correction: Correction? = null,
    /** Set while the shown exercise's note is being written. */
    val note: NoteForm? = null,
    /** Whole seconds of rest left; null when not resting. */
    val restLeft: Int? = null
)

sealed interface WorkoutQuestion {
    /** Finish was tapped with planned sets still to do. */
    data class SetsLeft(val count: Int) : WorkoutQuestion

    /** Whether to delete the workout and its [setCount] sets, of either kind. */
    data class Discard(val setCount: Int, val onlyWarmUps: Boolean = false) : WorkoutQuestion

    /** The workout was left for hours. [failed] if finishing or discarding it didn't save. */
    data class Stale(
        val playlistName: String,
        val date: LocalDate,
        val failed: Boolean = false,
        /** It can then only be discarded. */
        val onlyWarmUps: Boolean = false
    ) : WorkoutQuestion
}

/** The bar under the shown exercise, and the unit it is picked in. */
data class BarSheetState(val exerciseName: String, val barGrams: Long, val unit: WeightUnit)

data class BodyWeightQuestion(
    /** The saved one, when changing it. */
    val currentGrams: Long?,
    val saving: Boolean = false,
    val failed: Boolean = false
)

/** A weight with a box for each unit it can be typed in. */
sealed interface TwoBoxes {
    val weight: Weight?

    /** The other box was opened or changed here, so it stays while it is typed in. */
    val mixing: Boolean

    /** Whether the box in the other unit than [shown] is there. */
    fun showsOther(shown: WeightUnit): Boolean = mixing || weight?.isMixed(shown) == true
}

/** A set's numbers as they are being changed. A null one is blank. */
data class Correction(
    /** Null for a set that isn't saved yet. */
    val setId: String?,
    val setNumber: Int,
    val sharePercent: Int,
    override val weight: Weight?,
    val reps: Int?,
    /** The weight as the set started, which typing it back returns. */
    val loggedWeight: Weight?,
    val saving: Boolean = false,
    val failed: Boolean = false,
    /** What it is saved as, which its title goes by. */
    val savedAsWarmUp: Boolean = false,
    /** The switch: what it is to be saved as. */
    val warmUp: Boolean = false,
    /** The exercise's own when the panel opened; null is the app's. */
    val unit: WeightUnit? = null,
    override val mixing: Boolean = false,
    /** The exercise's when the panel opened, then what was chosen in it. */
    val loading: Loading = Loading(),
    /** The toggle or the bar was changed here, so [loading] is taken as it is. */
    val loadingChosen: Boolean = false,
    /** A weight box holds text that is no number, so there is no weight to save. */
    val unreadable: Boolean = false
) : TwoBoxes {
    /**
     * The bar the boxes are typed per side on; null where they hold totals. A set
     * that started below the bar holds totals, so that opening it never changes it.
     */
    fun barFor(shown: WeightUnit): Long? {
        val bar = loading.barFor(shown, sharePercent) ?: return null
        val start = loggedWeight
        val main = WeightBox(shown, shown, null)
        return bar.takeIf { loadingChosen || start == null || start.part(main) >= bar }
    }

    private fun closedOther(shown: WeightUnit): Correction {
        val box = WeightBox(shown.other, shown, barFor(shown))
        return copy(weight = weight.withPart(box, null), mixing = false, unreadable = false)
    }

    private fun typedPerSide(on: Boolean, shown: WeightUnit): Correction {
        val chosen = copy(loading = loading.copy(perSide = on), loadingChosen = true)
        return chosen.copy(weight = weight?.holdingBar(chosen.barFor(shown), shown))
    }

    private fun onBar(grams: Long, shown: WeightUnit): Correction {
        val from = barFor(shown) ?: return this
        val to = grams.coerceIn(BAR_GRAMS)
        return copy(
            loading = loading.copy(pickedBarGrams = to),
            loadingChosen = true,
            weight = weight?.withBar(from, to, shown)
        )
    }

    /** The weight to save: a blank one is nothing added to the body's. */
    val savedWeight: Weight? get() = weight ?: Weight(0).takeIf { sharePercent > 0 }

    val canSave: Boolean
        get() = savedWeight != null && reps != null && !saving && !unreadable

    private val numbers get() = PreFill(weight, reps)

    private fun withNumbers(new: PreFill) = copy(weight = new.weight, reps = new.reps)

    fun changed(change: SetChange): Correction {
        if (change is SetChange.CloseOther) return closedOther(change.shown)
        if (change is SetChange.PerSide) return typedPerSide(change.on, change.shown)
        if (change is SetChange.Bar) return onBar(change.grams, change.shown)
        val new = when (change) {
            is SetChange.Lighter -> numbers.lighter(change.box)

            is SetChange.Heavier -> numbers.heavier(change.box)

            SetChange.Mix, SetChange.LeftBox -> numbers

            SetChange.FewerReps -> numbers.withReps((reps ?: 2) - 1)

            SetChange.MoreReps -> numbers.withReps((reps ?: 0) + 1)

            is SetChange.TypedWeight ->
                numbers.typed(PlanField.Weight, change.text, change.box, loggedWeight)

            is SetChange.TypedReps -> numbers.typed(PlanField.Reps, change.text, box = null)

            is SetChange.PerSide, is SetChange.Bar, is SetChange.CloseOther -> numbers
        }
        val other = change == SetChange.Mix || change.box?.isMain == false
        val unread = change is SetChange.TypedWeight && !readableWeight(change.text)
        return withNumbers(new).copy(mixing = mixing || other, unreadable = unread)
    }
}

/** A step or typing in the panel of a [Correction]. */
sealed interface SetChange {
    /** The weight box it is made in; null for the rest. */
    val box: WeightBox? get() = null

    data class Lighter(override val box: WeightBox) : SetChange

    data class Heavier(override val box: WeightBox) : SetChange

    /** Opens the box in the other unit. */
    data object Mix : SetChange

    /** Closes the box in the other unit than [shown], without its part. */
    data class CloseOther(val shown: WeightUnit) : SetChange

    /** The panel's own toggle; [shown] is the unit its main box is in. */
    data class PerSide(val on: Boolean, val shown: WeightUnit) : SetChange

    /** The panel's own bar, with the same plates on it. */
    data class Bar(val grams: Long, val shown: WeightUnit) : SetChange

    data object FewerReps : SetChange

    data object MoreReps : SetChange

    data class TypedWeight(val text: String, override val box: WeightBox) : SetChange

    data class TypedReps(val text: String) : SetChange

    /** A weight box was left, so it shows the weight again. */
    data object LeftBox : SetChange
}

/** A saved set's numbers, as a correction of it starts. */
internal fun WorkoutSet.toCorrection(unit: WeightUnit?, loading: Loading) = Correction(
    setId = id,
    setNumber = setNumber,
    sharePercent = sharePercent,
    weight = weight,
    reps = reps,
    loggedWeight = weight,
    savedAsWarmUp = isWarmUp,
    warmUp = isWarmUp,
    unit = unit,
    loading = loading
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
    /**
     * Its planned sets are done. One swapped out after only warm-ups has none
     * planned, and warm-ups don't tick it.
     */
    val done: Boolean get() = loggedSets >= plannedSets && loggedSets > 0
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
    override val weight: Weight?,
    val reps: Int?,
    val button: MainButton,
    /** The planned sets are done and no extra row is open. */
    val canAddSet: Boolean,
    /** There are planned sets left to give another exercise. */
    val canSwap: Boolean,
    /** Nothing is logged for it and another exercise would be left. */
    val canRemove: Boolean,
    /** Today's warm-ups, shown above the sets. */
    val warmUps: List<WorkoutSet> = emptyList(),
    /** The switch: the set logged next is a warm-up. */
    val warmUp: Boolean = false,
    val note: String? = null,
    /** The weight the "go heavier" hint steps up from; null hides the line. */
    val heavierFrom: Weight? = null,
    /** The exercise's own; null is the app's. */
    val unit: WeightUnit? = null,
    /** The one the boxes are in: its own, else the app's as read with the workout. */
    val shownUnit: WeightUnit,
    /** The other box was opened or changed here, so it stays until a set is logged. */
    override val mixing: Boolean = false,
    /** The bar the boxes are typed per side on; null where they hold totals. */
    val barGrams: Long? = null,
    /** Whether it can be typed per side: not where it uses body weight. */
    val offersPerSide: Boolean = true
) : TwoBoxes {
    val countsBodyWeight: Boolean get() = countsBodyWeight(sharePercent)
}

data class SetRow(
    val number: Int,
    val lastTime: SetValues?,
    val today: WorkoutSet?,
    val isNext: Boolean
)

sealed interface MainButton {
    /** A warm-up is numbered apart from the working sets. */
    data class Log(val setNumber: Int, val enabled: Boolean, val warmUp: Boolean = false) :
        MainButton

    /** A set can't be logged until the body weight it counts is known. */
    data object AddBodyWeight : MainButton

    data class Next(val exerciseId: String, val name: String) : MainButton

    data object Finish : MainButton
}
