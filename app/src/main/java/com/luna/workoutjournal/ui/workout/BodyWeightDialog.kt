package com.luna.workoutjournal.ui.workout

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.luna.workoutjournal.R
import com.luna.workoutjournal.domain.BODY_WEIGHT_GRAMS
import com.luna.workoutjournal.domain.formatKg
import com.luna.workoutjournal.domain.parseKg
import com.luna.workoutjournal.ui.components.KeyboardSafeDialog
import com.luna.workoutjournal.ui.components.SaveFailed

@Composable
fun BodyWeightDialog(
    question: BodyWeightQuestion,
    onSave: (grams: Long) -> Unit,
    onCancel: () -> Unit
) {
    val field = rememberTextFieldState(question.currentGrams?.let(::formatKg).orEmpty())
    val typed = parseKg(field.text.toString())?.takeIf { it in BODY_WEIGHT_GRAMS }
    val save = { typed?.takeUnless { question.saving }?.let(onSave) }
    val focus = remember { FocusRequester() }

    KeyboardSafeDialog(
        title = stringResource(R.string.body_weight_question),
        onDismiss = onCancel,
        confirmButton = {
            TextButton(
                onClick = { save() },
                enabled = typed != null && !question.saving,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.cancel))
            }
        }
    ) {
        OutlinedTextField(
            state = field,
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focus),
            label = { Text(stringResource(R.string.weight_kg)) },
            isError = field.text.isNotEmpty() && typed == null,
            supportingText = { Text(stringResource(R.string.body_weight_range)) },
            lineLimits = TextFieldLineLimits.SingleLine,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Decimal,
                imeAction = ImeAction.Done
            ),
            onKeyboardAction = { save() }
        )
        if (question.failed) SaveFailed()
        // Inside the dialog's window, where the field is.
        LaunchedEffect(Unit) { focus.requestFocus() }
    }
}
