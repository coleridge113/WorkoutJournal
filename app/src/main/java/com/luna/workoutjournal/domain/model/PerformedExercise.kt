package com.luna.workoutjournal.domain.model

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

