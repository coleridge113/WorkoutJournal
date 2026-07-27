package com.luna.workoutjournal.domain.model

data class WorkoutTemplate(
    val id: Long,
    val title: String,
    val exercises: List<ExerciseSet>
)
