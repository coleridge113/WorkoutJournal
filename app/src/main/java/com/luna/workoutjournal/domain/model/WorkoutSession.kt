package com.luna.workoutjournal.domain.model

import kotlin.time.Duration
import kotlin.time.Instant

data class WorkoutSession(
    val id: Long,
    val title: String,
    val startTime: Instant,
    val endTime: Instant? = null,
    val exercises: List<PerformedExercise> = emptyList()
) {
    val duration: Duration?
        get() = endTime?.minus(startTime)

    val totalVolumeKg: Double
        get() = exercises.sumOf { it.totalVolumeKg }
}
