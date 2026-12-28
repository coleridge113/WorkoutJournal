package com.luna.workoutjournal.ui.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/** Choosing the playlist of a workout to add to a past day. */
@Serializable
data class ChoosePlaylistKey(val epochDay: Long) : NavKey

/**
 * The page that fills that workout in. [workoutId] is the id it is saved with,
 * made with the key so that it lasts as long as the page.
 */
@Serializable
data class FillInKey(val playlistId: String, val epochDay: Long, val workoutId: String) : NavKey
