package com.luna.workoutjournal.data.db

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey
import com.luna.workoutjournal.domain.Weight
import com.luna.workoutjournal.domain.weightOf

@Entity(
    tableName = "logged_set",
    foreignKeys = [
        ForeignKey(
            entity = WorkoutEntity::class,
            parentColumns = ["id"],
            childColumns = ["workoutId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = ExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["exerciseId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["workoutId", "exerciseId", "isWarmUp", "setNumber"], unique = true),
        Index("exerciseId")
    ]
)
data class LoggedSetEntity(
    @PrimaryKey val id: String,
    val workoutId: String,
    val exerciseId: String,
    val setNumber: Int,
    val weightGrams: Long,
    val reps: Int,
    /** Body weight and share as they were when the set was logged. */
    val bodyWeightGrams: Long,
    val sharePercent: Int,
    val loggedAt: Long,
    /** The order the sets of a workout were logged in, from 1. The clock can move back. */
    @ColumnInfo(defaultValue = "0") val sequence: Int = 0,
    /** A warm-up is saved and shown, and counts in no figure. It is numbered apart. */
    @ColumnInfo(defaultValue = "0") val isWarmUp: Boolean = false,
    /** The grams of the lb part of [weightGrams]; null without parts, as in `Weight`. */
    val lbPartGrams: Long? = null
)

/** The set's weight, read so that a part that doesn't fit its total is dropped. */
val LoggedSetEntity.weight: Weight get() = weightOf(weightGrams, lbPartGrams)
