package com.luna.workoutjournal.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.luna.workoutjournal.domain.model.ExerciseCategory
import com.luna.workoutjournal.domain.model.MuscleGroup

@Entity(tableName = "exercises")
data class ExerciseEntity(
    @PrimaryKey 
    val id: Long,
    val name: String,
    val category: ExerciseCategory,
    val primaryMuscle: MuscleGroup
)
