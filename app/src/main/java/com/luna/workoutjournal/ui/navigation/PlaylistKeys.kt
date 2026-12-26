package com.luna.workoutjournal.ui.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/** One playlist's page. */
@Serializable
data class PlaylistKey(val id: String) : NavKey

/** Choosing exercises to add to a playlist. */
@Serializable
data class PickerKey(val playlistId: String) : NavKey
