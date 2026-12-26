package com.luna.workoutjournal.data.db

import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey

@Entity(
    tableName = "rotation_item",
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
data class RotationItemEntity(@PrimaryKey val id: String, val playlistId: String, val position: Int)
