package com.luna.workoutjournal.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.NavDisplay
import com.luna.workoutjournal.R
import com.luna.workoutjournal.ui.components.EmptyTab
import com.luna.workoutjournal.ui.components.TabBar
import com.luna.workoutjournal.ui.components.TabBarMargin
import com.luna.workoutjournal.ui.components.tabSwitchSpec
import com.luna.workoutjournal.ui.home.HomeScreen
import com.luna.workoutjournal.ui.navigation.HistoryKey
import com.luna.workoutjournal.ui.navigation.HomeKey
import com.luna.workoutjournal.ui.navigation.Navigator
import com.luna.workoutjournal.ui.navigation.PickerKey
import com.luna.workoutjournal.ui.navigation.PlaylistKey
import com.luna.workoutjournal.ui.navigation.PlaylistsKey
import com.luna.workoutjournal.ui.navigation.TopTab
import com.luna.workoutjournal.ui.navigation.rememberNavigationState
import com.luna.workoutjournal.ui.playlists.PickerScreen
import com.luna.workoutjournal.ui.playlists.PlaylistScreen
import com.luna.workoutjournal.ui.playlists.PlaylistsScreen

/** The tabs' screens with the floating tab bar over them. */
@Composable
fun AppShell(modifier: Modifier = Modifier) {
    val state = rememberNavigationState(
        startTab = HomeKey,
        tabs = TopTab.entries.map { it.key }.toSet()
    )
    val navigator = remember(state) { Navigator(state) }

    Box(modifier.fillMaxSize()) {
        val openNewPlaylist = { id: String ->
            navigator.selectTab(PlaylistsKey)
            navigator.navigate(PlaylistKey(id))
        }
        // On the tab itself already, selecting it again would close the page just opened.
        val showPlaylists = {
            if (state.currentTab != PlaylistsKey) navigator.selectTab(PlaylistsKey)
        }
        NavDisplay(
            entries = state.toDecoratedEntries(
                entryProvider {
                    // A tab without a screen here does not compile.
                    TopTab.entries.forEach { tab ->
                        when (tab) {
                            TopTab.Home -> entry<HomeKey> {
                                HomeScreen(
                                    onShowPlaylists = showPlaylists,
                                    onOpenNewPlaylist = openNewPlaylist
                                )
                            }

                            TopTab.Playlists -> entry<PlaylistsKey> {
                                PlaylistsScreen(
                                    onOpenPlaylist = { navigator.navigate(PlaylistKey(it)) },
                                    onShowPlaylists = showPlaylists
                                )
                            }

                            TopTab.History -> entry<HistoryKey> {
                                EmptyTab(title = tab.label, message = R.string.history_empty)
                            }
                        }
                    }
                    entry<PlaylistKey> { key ->
                        PlaylistScreen(
                            playlistId = key.id,
                            onBack = navigator::goBack,
                            // A second tap, while the picker is opening, does nothing.
                            onAddExercise = {
                                if (state.currentStack.lastOrNull() == key) {
                                    navigator.navigate(PickerKey(key.id))
                                }
                            }
                        )
                    }
                    entry<PickerKey> { key ->
                        PickerScreen(
                            playlistId = key.playlistId,
                            // It can ask twice: the arrow, then a save finishing.
                            onBack = {
                                if (state.currentStack.lastOrNull() == key) navigator.goBack()
                            }
                        )
                    }
                }
            ),
            onBack = navigator::goBack,
            transitionSpec = { fadeIn(tabSwitchSpec()) togetherWith fadeOut(tabSwitchSpec()) },
            popTransitionSpec = { fadeIn(tabSwitchSpec()) togetherWith fadeOut(tabSwitchSpec()) }
        )
        // Only a tab's first screen has the bar. It floats, so nothing moves as it fades.
        AnimatedVisibility(
            visible = state.currentStack.size == 1,
            enter = fadeIn(tabSwitchSpec()),
            exit = fadeOut(tabSwitchSpec()),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            TabBar(
                currentTab = state.currentTab,
                onSelectTab = navigator::selectTab,
                modifier = Modifier
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(
                            WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal
                        )
                    )
                    .padding(start = TabBarMargin, end = TabBarMargin, bottom = TabBarMargin)
            )
        }
    }
}
