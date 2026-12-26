package com.luna.workoutjournal.ui.navigation

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.navigation3.runtime.NavKey
import com.luna.workoutjournal.R
import kotlinx.serialization.Serializable

@Serializable
data object HomeKey : NavKey

@Serializable
data object PlaylistsKey : NavKey

@Serializable
data object HistoryKey : NavKey

/** The tabs, in the order the bar shows them. */
enum class TopTab(val key: NavKey, @StringRes val label: Int, @DrawableRes val icon: Int) {
    Home(HomeKey, R.string.tab_home, R.drawable.ic_tab_home),
    Playlists(PlaylistsKey, R.string.tab_playlists, R.drawable.ic_tab_playlists),
    History(HistoryKey, R.string.tab_history, R.drawable.ic_tab_history)
}
