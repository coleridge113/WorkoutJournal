package com.luna.workoutjournal.ui.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/** One playlist's page. */
@Serializable
data class PlaylistKey(val id: String) : NavKey

/** The list the picker's exercises go to. */
@Serializable
sealed interface PickerTarget {
    @Serializable
    data class Playlist(val playlistId: String) : PickerTarget

    /** The end of a workout's list, for today only. */
    @Serializable
    data class Today(val workoutId: String) : PickerTarget

    /** The place of one exercise in a workout's list, for today only. */
    @Serializable
    data class Swap(val workoutId: String, val exerciseId: String) : PickerTarget

    /**
     * The end of a workout being added to a past day, which isn't saved yet;
     * [added] are the exercises it holds.
     */
    @Serializable
    data class Past(val workoutId: String, val epochDay: Long, val added: Set<String>) :
        PickerTarget
}

/** Choosing exercises to add to a list. */
@Serializable
data class PickerKey(val target: PickerTarget) : NavKey
