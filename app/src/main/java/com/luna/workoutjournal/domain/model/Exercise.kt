package com.luna.workoutjournal.domain.model

import kotlin.time.Duration
import kotlin.time.Instant

enum class MassUnit { KG, LBS }
data class Weight(val value: Double, val unit: MassUnit)

enum class ExerciseCategory { STRENGTH, CARDIO, CALISTHENICS }
enum class MuscleGroup { CHEST, BACK, LEGS, SHOULDERS, ARMS, CORE }

data class Exercise(
    val id: Long,
    val name: String,
    val category: ExerciseCategory,
    val primaryMuscle: MuscleGroup
)

data class ExerciseSet(
    val id: Long,
    val setNumber: Int,
    val weight: Weight,
    val reps: Int,
    val isCompleted: Boolean = false,
    val restDuration: Duration? = null
)

data class PerformedExercise(
    val exercise: Exercise,
    val sets: List<ExerciseSet>
) {
    val totalVolumeKg: Double
        get() = sets.filter { it.isCompleted }.sumOf { set ->
            when (set.weight.unit) {
                MassUnit.KG -> set.weight.value * set.reps
                MassUnit.LBS -> (set.weight.value * 0.453592) * set.reps
            }
        }
}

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

data class WorkoutTemplate(
    val id: Long,
    val title: String,
    val exercises: List<ExerciseSet>
)