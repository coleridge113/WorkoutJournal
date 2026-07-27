package com.luna.workoutjournal.domain.model

import kotlin.time.Duration
import kotlin.time.Instant

data class Exercise(
    val id: Long,
    val name: String,
    val category: ExerciseCategory,
    val primaryMuscle: MuscleGroup
)

