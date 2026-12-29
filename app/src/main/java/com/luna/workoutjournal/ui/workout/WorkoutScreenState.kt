package com.luna.workoutjournal.ui.workout

import com.luna.workoutjournal.domain.Loading
import com.luna.workoutjournal.domain.PreFill
import com.luna.workoutjournal.domain.WeightBox
import com.luna.workoutjournal.ui.playlists.PlanField

/** Numbers changed for one set and not yet logged. A null one is blank. */
internal data class Draft(
    val setNumber: Int,
    /** Which of [numbers] were changed. */
    val changed: Set<PlanField>,
    val numbers: PreFill,
    /** The exercise's when they were changed, which the weight was meant for. */
    val sharePercent: Int?
)

/** A number being typed. [text] is null until the field reports it. */
internal data class Typing(
    val exerciseId: String,
    val field: PlanField,
    /** The box a typed weight goes into, as it was when tapped; null for reps. */
    val box: WeightBox?,
    val sharePercent: Int?,
    val text: String? = null
)

/** The warm-up switch: on for this exercise's warm-up of this number only. */
internal data class WarmUpOn(val exerciseId: String, val number: Int)

/** The other weight box: open for this exercise until it has another logged set. */
internal data class OtherBoxOn(val exerciseId: String, val logged: Int)

/** The bar sheet, open for this exercise. [picked] is the bar picked when it opened. */
internal data class BarOpen(val exerciseId: String, val picked: Long?)

internal data class Screen(
    val selected: String? = null,
    val drafts: Map<String, Draft> = emptyMap(),
    /** The number of the set each exercise got a row for, past its plan. */
    val extraSets: Map<String, Int> = emptyMap(),
    val warmUp: WarmUpOn? = null,
    val otherBox: OtherBoxOn? = null,
    /**
     * How each exercise is loaded, as chosen here: used over what is saved, until
     * the screen closes.
     */
    val loadings: Map<String, Loading> = emptyMap(),
    val bar: BarOpen? = null,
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
    val correction: Correction? = null
) {
    /** Shows [exerciseId]. The warm-up switch is for the one it was turned on for. */
    fun showing(exerciseId: String?) = copy(selected = exerciseId, warmUp = null)
}
