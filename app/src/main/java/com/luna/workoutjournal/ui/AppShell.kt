package com.luna.workoutjournal.ui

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
import com.luna.workoutjournal.ui.navigation.HistoryKey
import com.luna.workoutjournal.ui.navigation.HomeKey
import com.luna.workoutjournal.ui.navigation.Navigator
import com.luna.workoutjournal.ui.navigation.PlaylistsKey
import com.luna.workoutjournal.ui.navigation.TopTab
import com.luna.workoutjournal.ui.navigation.rememberNavigationState

/** The tabs' screens with the floating tab bar over them. */
@Composable
fun AppShell(modifier: Modifier = Modifier) {
    val state = rememberNavigationState(
        startTab = HomeKey,
        tabs = TopTab.entries.map { it.key }.toSet()
    )
    val navigator = remember(state) { Navigator(state) }

    Box(modifier.fillMaxSize()) {
        NavDisplay(
            entries = state.toDecoratedEntries(
                entryProvider {
                    // A tab without a screen here does not compile.
                    TopTab.entries.forEach { tab ->
                        when (tab) {
                            TopTab.Home -> entry<HomeKey> {
                                EmptyTab(title = tab.label, message = R.string.home_empty)
                            }

                            TopTab.Playlists -> entry<PlaylistsKey> {
                                EmptyTab(title = tab.label, message = R.string.playlists_empty)
                            }

                            TopTab.History -> entry<HistoryKey> {
                                EmptyTab(title = tab.label, message = R.string.history_empty)
                            }
                        }
                    }
                }
            ),
            onBack = navigator::goBack,
            transitionSpec = { fadeIn(tabSwitchSpec()) togetherWith fadeOut(tabSwitchSpec()) },
            popTransitionSpec = { fadeIn(tabSwitchSpec()) togetherWith fadeOut(tabSwitchSpec()) }
        )
        TabBar(
            currentTab = state.currentTab,
            onSelectTab = navigator::selectTab,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(
                        WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal
                    )
                )
                .padding(start = TabBarMargin, end = TabBarMargin, bottom = TabBarMargin)
        )
    }
}
