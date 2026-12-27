package com.luna.workoutjournal.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties

/** Choices stacked, as their words are too long to sit side by side. */
@Composable
internal fun Question(
    title: String,
    onDismiss: () -> Unit,
    message: String? = null,
    failed: Boolean = false,
    dismissOnOutsideTap: Boolean = true,
    choices: @Composable () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnClickOutside = dismissOnOutsideTap),
        title = { Text(text = title, style = MaterialTheme.typography.headlineSmall) },
        text = when {
            message != null -> {
                { Text(message) }
            }

            failed -> {
                { SaveFailed() }
            }

            else -> null
        },
        confirmButton = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) { choices() }
        }
    )
}

private val wide = Modifier
    .fillMaxWidth()
    .heightIn(min = 48.dp)

@Composable
internal fun MainChoice(label: String, onClick: () -> Unit) {
    Button(onClick = onClick, modifier = wide) {
        Text(label, textAlign = TextAlign.Center)
    }
}

@Composable
internal fun OtherChoice(label: String, onClick: () -> Unit) {
    // The default outline and text disappear into the dialog's grey.
    val colors = MaterialTheme.colorScheme
    OutlinedButton(
        onClick = onClick,
        modifier = wide,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.onSurface),
        border = BorderStroke(1.dp, colors.onSurfaceVariant)
    ) {
        Text(label, textAlign = TextAlign.Center)
    }
}

@Composable
internal fun PlainChoice(label: String, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = wide) {
        Text(label, textAlign = TextAlign.Center)
    }
}
