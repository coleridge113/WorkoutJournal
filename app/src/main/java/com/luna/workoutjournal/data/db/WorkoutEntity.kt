package com.luna.workoutjournal.data.db

import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey
import com.luna.workoutjournal.domain.HeatLevel
import java.time.LocalDate

@Entity(
    tableName = "workout",
    foreignKeys = [
        ForeignKey(
            entity = PlaylistEntity::class,
            parentColumns = ["id"],
            childColumns = ["playlistId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index("playlistId")]
)
data class WorkoutEntity(
    @PrimaryKey val id: String,
    val playlistId: String,
    /** The local date the workout started on. */
    val date: LocalDate,
    val startedAt: Long,
    /** Null while the workout is unfinished, as are the three results below. */
    val finishedAt: Long? = null,
    val volumeGrams: Long? = null,
    /** Stays null after finishing when there were too few earlier workouts. */
    val usualGrams: Long? = null,
    val level: HeatLevel? = null,
    /** A few words about that day. */
    val note: String? = null
)
