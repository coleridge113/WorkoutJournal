package com.luna.workoutjournal.data.db

import androidx.room3.Entity
import androidx.room3.PrimaryKey

@Entity(tableName = "playlist")
data class PlaylistEntity(@PrimaryKey val id: String, val name: String, val hiddenAt: Long? = null)
