package com.luna.workoutjournal.ui.components

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.luna.workoutjournal.R
import com.luna.workoutjournal.ui.theme.Background
import com.luna.workoutjournal.ui.theme.Destructive

/** Asks before something is taken away. [message] says more, under the question. */
@Composable
internal fun Confirmation(
    question: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    message: String? = null,
    cancelLabel: String = stringResource(R.string.cancel)
) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = message?.let {
            { Text(question, style = MaterialTheme.typography.headlineSmall) }
        },
        text = { Text(message ?: question, style = MaterialTheme.typography.bodyLarge) },
        confirmButton = {
            val colors = ButtonDefaults.buttonColors(
                containerColor = Destructive,
                contentColor = Background
            )
            Button(onClick = onConfirm, colors = colors) { Text(confirmLabel) }
        },
        dismissButton = {
            TextButton(onClick = onCancel) { Text(cancelLabel) }
        }
    )
}
