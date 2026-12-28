package com.luna.workoutjournal.ui.workout

import com.luna.workoutjournal.domain.PreFill
import com.luna.workoutjournal.domain.WeightUnit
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
    /** What a typed weight is read in; null for reps. */
    val unit: WeightUnit?,
    val sharePercent: Int?,
    val text: String? = null
)

/** The warm-up switch: on for this exercise's warm-up of this number only. */
internal data class WarmUpOn(val exerciseId: String, val number: Int)

internal data class Screen(
    val selected: String? = null,
    val drafts: Map<String, Draft> = emptyMap(),
    /** The number of the set each exercise got a row for, past its plan. */
    val extraSets: Map<String, Int> = emptyMap(),
    val warmUp: WarmUpOn? = null,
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
