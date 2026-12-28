package com.luna.workoutjournal.ui.account

import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import com.luna.workoutjournal.R
import com.luna.workoutjournal.ui.components.KeyboardSafeDialog

/** Takes an email and has a reset link sent to it. */
@Composable
internal fun ResetPassword(
    reset: ResetState,
    onEmailChange: (String) -> Unit,
    onSend: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val email = rememberTextFieldState(reset.email)
    val focus = remember { FocusRequester() }
    LaunchedEffect(email) {
        snapshotFlow { email.text.toString() }.collect(onEmailChange)
    }
    val send = { onSend(email.text.toString()) }

    KeyboardSafeDialog(
        title = stringResource(R.string.reset_title),
        onDismiss = onDismiss,
        confirmButton = {
            if (reset.sent) {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.ok)) }
            } else {
                TextButton(onClick = send, enabled = !reset.sending) {
                    Text(
                        stringResource(
                            if (reset.sending) R.string.reset_sending else R.string.reset_send
                        )
                    )
                }
            }
        },
        dismissButton = if (reset.sent) {
            null
        } else {
            { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
        }
    ) {
        if (reset.sent) {
            Text(stringResource(R.string.reset_sent), style = MaterialTheme.typography.bodyLarge)
        } else {
            EmailField(
                field = email,
                error = reset.emailError,
                enabled = !reset.sending,
                focus = focus,
                imeAction = ImeAction.Send,
                onImeAction = send
            )
            reset.error?.let { MistakeLine(stringResource(formMessage(it))) }
        }
    }
}
