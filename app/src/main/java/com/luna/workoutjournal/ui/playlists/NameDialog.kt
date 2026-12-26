package com.luna.workoutjournal.ui.playlists

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import com.luna.workoutjournal.R
import com.luna.workoutjournal.domain.NameCheck

/** Asks for a name, and says why it couldn't be saved. */
@Composable
fun NameDialog(
    title: String,
    confirmLabel: String,
    form: NameForm,
    saving: Boolean,
    onNameChange: (String) -> Unit,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val field = rememberTextFieldState(form.name)
    val focus = remember { FocusRequester() }
    LaunchedEffect(field) {
        snapshotFlow { field.text.toString() }.collect(onNameChange)
    }
    LaunchedEffect(Unit) { focus.requestFocus() }

    val error = nameError(form.problem, form.failed, R.string.playlist_name_taken)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                state = field,
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .focusRequester(focus)
                    .semantics { if (error != null) error(error) },
                label = { Text(stringResource(R.string.name_label)) },
                isError = error != null,
                supportingText = error?.let { { Text(it) } },
                lineLimits = TextFieldLineLimits.SingleLine,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Done
                ),
                onKeyboardAction = { onSave(field.text.toString()) }
            )
        },
        confirmButton = {
            Button(onClick = { onSave(field.text.toString()) }, enabled = !saving) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !saving) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

/** Why a name wasn't saved, or null. [taken] is the message for a name already in use. */
@Composable
internal fun nameError(problem: NameCheck?, failed: Boolean, @StringRes taken: Int): String? =
    when {
        failed -> stringResource(R.string.save_failed)

        else -> when (problem) {
            NameCheck.Blank -> stringResource(R.string.name_blank)
            NameCheck.TooLong -> stringResource(R.string.name_too_long)
            is NameCheck.Taken -> stringResource(taken, problem.existing)
            is NameCheck.Ok, null -> null
        }
    }
