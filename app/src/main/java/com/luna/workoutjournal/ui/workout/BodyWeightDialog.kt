package com.luna.workoutjournal.ui.workout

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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.luna.workoutjournal.R
import com.luna.workoutjournal.domain.BODY_WEIGHT_GRAMS
import com.luna.workoutjournal.domain.WeightUnit
import com.luna.workoutjournal.domain.formatWeight
import com.luna.workoutjournal.domain.readWeight
import com.luna.workoutjournal.ui.components.KeyboardSafeDialog
import com.luna.workoutjournal.ui.components.SaveFailed
import com.luna.workoutjournal.ui.components.bodyWeightRange
import com.luna.workoutjournal.ui.components.weightLabel

/** A typed body weight as grams, or null unless it is one; [currentGrams] as shown is itself. */
internal fun typedBodyWeight(text: String, unit: WeightUnit, currentGrams: Long?): Long? =
    readWeight(text, unit, currentGrams)?.takeIf { it in BODY_WEIGHT_GRAMS }

@Composable
fun BodyWeightDialog(
    question: BodyWeightQuestion,
    unit: WeightUnit,
    onSave: (grams: Long) -> Unit,
    onCancel: () -> Unit
) {
    // Filled anew if the unit changes, so a number is never read in another one.
    // Not saveable: the question is gone when the app comes back, and text saved for
    // it would fill the next one.
    val field = remember(unit) {
        TextFieldState(question.currentGrams?.let { formatWeight(it, unit) }.orEmpty())
    }
    val typed = typedBodyWeight(field.text.toString(), unit, question.currentGrams)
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
            label = { Text(stringResource(weightLabel(unit))) },
            isError = field.text.isNotEmpty() && typed == null,
            supportingText = { Text(stringResource(bodyWeightRange(unit))) },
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
