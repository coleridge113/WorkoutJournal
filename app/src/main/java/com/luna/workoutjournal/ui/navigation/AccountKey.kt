package com.luna.workoutjournal.ui.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/**
 * Log in, with Create account a link away. Pushed from Settings; at first launch the same pages
 * show in place of the tabs, with no key.
 */
@Serializable
data object AccountKey : NavKey
