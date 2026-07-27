package com.luna.workoutjournal.domain.model

import kotlin.time.Duration

data class ExerciseSet(
    val id: Long,
    val setNumber: Int,
    val weight: Weight,
    val reps: Int,
    val isCompleted: Boolean = false,
    val restDuration: Duration? = null
)
