package com.luna.workoutjournal.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties

/**
 * A tall dialog with a text field. An ordinary one is pushed under the keyboard,
 * buttons and all; with the insets as padding this one shrinks instead, and its
 * [content] scrolls.
 */
@Composable
internal fun KeyboardSafeDialog(
    title: String,
    onDismiss: () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null,
    spacing: Dp = 12.dp,
    dismissOnClickOutside: Boolean = true,
    content: @Composable () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier
            .safeDrawingPadding()
            .padding(vertical = 8.dp),
        properties = DialogProperties(
            dismissOnClickOutside = dismissOnClickOutside,
            decorFitsSystemWindows = false
        ),
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(spacing)
            ) {
                // Not the title slot, which never scrolls: large text would leave no room.
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics { heading() }
                )
                content()
            }
        },
        confirmButton = confirmButton,
        dismissButton = dismissButton
    )
}
