package com.luna.workoutjournal.data.db

import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey

@Entity(
    tableName = "playlist_exercise",
    foreignKeys = [
        ForeignKey(
            entity = PlaylistEntity::class,
            parentColumns = ["id"],
            childColumns = ["playlistId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = ExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["exerciseId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["playlistId", "exerciseId"], unique = true),
        Index("playlistId"),
        Index("exerciseId")
    ]
)
data class PlaylistExerciseEntity(
    @PrimaryKey val id: String,
    val playlistId: String,
    val exerciseId: String,
    val position: Int,
    val plannedSets: Int,
    val plannedReps: Int? = null,
    val plannedWeightGrams: Long? = null,
    val restSeconds: Int? = null
)
