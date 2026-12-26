package com.luna.workoutjournal.domain

data class PlaylistSummary(
    val id: String,
    val name: String,
    val exerciseCount: Int,
    val inRotation: Boolean
)

/** One place in the rotation. */
data class RotationEntry(
    val itemId: String,
    val playlistName: String,
    val isNext: Boolean,
    val playlistId: String,
    val exerciseCount: Int
)
