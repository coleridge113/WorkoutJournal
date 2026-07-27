package com.luna.workoutjournal.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Embedded
import com.luna.workoutjournal.domain.model.Weight
import kotlin.time.Duration

@Entity(tableName = "exercise_sets")
data class ExerciseSet(
    @PrimaryKey
    val id: Long,
    val setNumber: Int,
    @Embedded(prefix = "weight_")
    val weight: Weight,
    val reps: Int,
    val isCompleted: Boolean = false,
    val restDuration: Duration? = null
)

