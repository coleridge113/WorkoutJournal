package com.luna.workoutjournal.ui.components

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.snapshotFlow

/** Passes on what the field holds, now and after each change, until cancelled. */
suspend fun TextFieldState.reportText(onChange: (String) -> Unit) {
    snapshotFlow { text.toString() }.collect { onChange(it) }
}
