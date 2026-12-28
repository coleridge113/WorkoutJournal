package com.luna.workoutjournal.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.luna.workoutjournal.R
import com.luna.workoutjournal.ui.NoteEditing
import com.luna.workoutjournal.ui.NoteForm

/** The note dialog of a page, while one is being written. */
@Composable
fun NoteDialogHost(form: NoteForm?, notes: NoteEditing) {
    if (form == null) return
    NoteDialog(form, onType = notes::typed, onSave = notes::save, onDismiss = notes::close)
}

/** Writes a note. Tapping outside does nothing, so a long one isn't lost. */
@Composable
private fun NoteDialog(
    form: NoteForm,
    onType: (String) -> Unit,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    // Not saveable: text saved for a dialog that was gone when the app came back
    // would fill the next one, for another note. The view model holds the text.
    val field = remember(form.id) { TextFieldState(form.text) }
    val focus = remember { FocusRequester() }
    // Started again after a save, so a character the save missed is reported then.
    LaunchedEffect(field, form.saving) {
        if (!form.saving) field.reportText(onType)
    }

    KeyboardSafeDialog(
        title = form.name?.let { stringResource(R.string.note_on, it) }
            ?: stringResource(R.string.note_on_workout),
        onDismiss = onDismiss,
        confirmButton = {
            TextButton(
                onClick = { onSave(field.text.toString()) },
                enabled = form.canSave,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !form.saving,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(stringResource(R.string.cancel))
            }
        },
        dismissOnClickOutside = false
    ) {
        OutlinedTextField(
            state = field,
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focus),
            // The dialog closes on what was saved, so typing now would be lost.
            readOnly = form.saving,
            isError = form.length > form.limit,
            supportingText = {
                Text(stringResource(R.string.note_counter, form.length, form.limit))
            },
            lineLimits = TextFieldLineLimits.MultiLine(
                minHeightInLines = 3,
                maxHeightInLines = 8
            ),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
        )
        if (form.failed) SaveFailed()
        // Inside the dialog's window, where the field is.
        LaunchedEffect(Unit) { focus.requestFocus() }
    }
}
