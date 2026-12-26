/*
 * Copyright 2025 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 * Adapted from the multiplestacks recipe in github.com/android/nav3-recipes.
 */

package com.luna.workoutjournal.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSerializable
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.runtime.serialization.NavKeySerializer

/**
 * The current tab and every tab's stack, saved across configuration changes and process death.
 * [onStartTab] is a page to begin with over the start tab; saved stacks take its place.
 */
@Composable
fun rememberNavigationState(
    startTab: NavKey,
    tabs: Set<NavKey>,
    onStartTab: NavKey? = null
): NavigationState {
    val currentTab = rememberSerializable(stateSerializer = NavKeySerializer()) {
        mutableStateOf(startTab)
    }
    val backStacks = tabs.associateWith { tab ->
        val pages = listOfNotNull(tab, onStartTab.takeIf { tab == startTab })
        rememberNavBackStack(*pages.toTypedArray())
    }
    return remember(startTab, tabs) { NavigationState(startTab, currentTab, backStacks) }
}

/** Holds the navigation state. Only [Navigator] changes it. */
class NavigationState(
    val startTab: NavKey,
    currentTab: MutableState<NavKey>,
    val backStacks: Map<NavKey, NavBackStack<NavKey>>
) {
    var currentTab: NavKey by currentTab

    val currentStack: NavBackStack<NavKey>
        get() = backStacks.getValue(currentTab)

    /**
     * The entries to show: the start tab's stack, then the current tab's on top of it, so the app
     * is always left through the start tab. Each stack keeps its own saved state and ViewModels.
     */
    @Composable
    fun toDecoratedEntries(entryProvider: (NavKey) -> NavEntry<NavKey>): List<NavEntry<NavKey>> {
        val decoratedEntries = backStacks.mapValues { (_, stack) ->
            rememberDecoratedNavEntries(
                backStack = stack,
                entryDecorators = listOf(
                    rememberSaveableStateHolderNavEntryDecorator<NavKey>(),
                    rememberViewModelStoreNavEntryDecorator<NavKey>()
                ),
                entryProvider = entryProvider
            )
        }
        return listOf(startTab, currentTab).distinct().flatMap { decoratedEntries.getValue(it) }
    }
}
