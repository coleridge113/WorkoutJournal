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

import androidx.navigation3.runtime.NavKey

/** Every change to [NavigationState] goes through here. */
class Navigator(private val state: NavigationState) {
    /** Puts a screen on top of the current tab. To change tabs, use [selectTab]. */
    fun navigate(key: NavKey) {
        state.currentStack.add(key)
    }

    /**
     * As [navigate], but only while [page] is on top, so a second tap while the next
     * page is opening does nothing.
     */
    fun navigateFrom(page: NavKey, next: NavKey) {
        if (state.currentStack.lastOrNull() == page) navigate(next)
    }

    /** Selecting the current tab again returns it to its first screen. */
    fun selectTab(tab: NavKey) {
        if (tab == state.currentTab) {
            val stack = state.currentStack
            while (stack.size > 1) stack.removeAt(stack.lastIndex)
        } else {
            state.currentTab = tab
        }
    }

    /**
     * Goes back only while [page] is on top. A page stays tappable as it slides away, so it
     * can ask twice, and the second time must not leave its tab.
     */
    fun goBackFrom(page: NavKey) {
        if (state.currentStack.lastOrNull() == page) goBack()
    }

    /**
     * Returns the current tab to its first screen and shows the start tab, only
     * while [page] is on top, as in [goBackFrom]. False if it wasn't.
     */
    fun goHomeFrom(page: NavKey): Boolean {
        if (state.currentStack.lastOrNull() != page) return false
        selectTab(state.currentTab)
        state.currentTab = state.startTab
        return true
    }

    /** Switches to [tab] and returns it to its first screen. */
    fun showFirst(tab: NavKey) {
        state.currentTab = tab
        selectTab(tab)
    }

    /**
     * Leaves [page] as [goHomeFrom] does, then shows [tab]'s first screen. Does
     * nothing unless [page] is on top.
     */
    fun showFirstFrom(page: NavKey, tab: NavKey) {
        if (goHomeFrom(page)) showFirst(tab)
    }

    /** Switches to [tab] with [page] alone over its first screen. */
    fun showOn(tab: NavKey, page: NavKey) {
        showFirst(tab)
        navigate(page)
    }

    /** Does nothing if a workout is already on top. */
    fun openWorkout(workoutId: String) {
        if (state.currentStack.lastOrNull() !is WorkoutKey) navigate(WorkoutKey(workoutId))
    }

    /** Removes the workout from every tab's stack and shows the start tab. */
    fun closeWorkout() {
        state.backStacks.values.forEach { stack -> stack.removeAll { it is WorkoutKey } }
        state.currentTab = state.startTab
    }

    /**
     * Puts a finished workout's result alone over the start tab, in the workout's place. Does
     * nothing if a result is already on top.
     */
    fun showResult(workoutId: String) {
        if (state.currentStack.lastOrNull() is FinishKey) return
        closeWorkout()
        showOn(state.startTab, FinishKey(workoutId))
    }

    /** At a tab's first screen, goes to the start tab. At the start tab's, does nothing. */
    fun goBack() {
        val stack = state.currentStack
        if (stack.size > 1) {
            stack.removeAt(stack.lastIndex)
        } else {
            state.currentTab = state.startTab
        }
    }
}
