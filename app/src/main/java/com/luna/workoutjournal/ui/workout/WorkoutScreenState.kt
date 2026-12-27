package com.luna.workoutjournal.ui.workout

import com.luna.workoutjournal.domain.WeightUnit
import com.luna.workoutjournal.ui.playlists.PlanField

/** Numbers changed for one set and not yet logged. A null value is blank. */
internal data class Draft(val setNumber: Int, val changed: Map<PlanField, Long?>)

/** A number being typed. [text] is null until the field reports it. */
internal data class Typing(
    val exerciseId: String,
    val field: PlanField,
    val unit: WeightUnit,
    val text: String? = null
)

internal data class Screen(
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
    val correction: Correction? = null
)
