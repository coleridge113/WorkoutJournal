package com.luna.workoutjournal.ui.playlists

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.luna.workoutjournal.R
import com.luna.workoutjournal.ui.components.AppSheet
import com.luna.workoutjournal.ui.components.Caption
import com.luna.workoutjournal.ui.components.chipColors
import com.luna.workoutjournal.ui.components.nameError
import com.luna.workoutjournal.ui.components.reportText

/** Your own exercise: name, main muscle, and whether it uses your body weight. */
@Composable
fun OwnExerciseSheet(
    form: OwnForm,
    muscles: List<String>,
    saving: Boolean,
    viewModel: PickerViewModel
) {
    AppSheet(title = stringResource(R.string.create_exercise), onDismiss = viewModel::closeOwn) {
        // The sheet is its own window, so it has its own focus.
        val focus = LocalFocusManager.current
        // Not saveable: text saved for a sheet that was gone when the app came back
        // would fill the next one. The view model holds the text.
        val name = remember { TextFieldState(form.name) }
        LaunchedEffect(name) {
            name.reportText(viewModel::ownName)
        }

        val error = nameError(form.problem, form.failed, R.string.exercise_name_taken)

        OutlinedTextField(
            state = name,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { if (error != null) error(error) },
            label = { Text(stringResource(R.string.name_label)) },
            isError = error != null,
            supportingText = error?.let { { Text(it) } },
            lineLimits = TextFieldLineLimits.SingleLine,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Done
            ),
            onKeyboardAction = { focus.clearFocus() }
        )
        Caption(stringResource(R.string.main_muscle))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            muscles.forEach { muscle ->
                MuscleChip(muscle, muscle == form.muscle) {
                    focus.clearFocus()
                    viewModel.ownMuscle(muscle)
                }
            }
        }
        Caption(stringResource(R.string.uses_body_weight))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(true to R.string.yes, false to R.string.no).forEach { (uses, label) ->
                FilterChip(
                    selected = form.usesBodyWeight == uses,
                    onClick = {
                        focus.clearFocus()
                        viewModel.ownUsesBodyWeight(uses)
                    },
                    label = { Text(stringResource(label)) },
                    modifier = Modifier.heightIn(min = 40.dp),
                    colors = chipColors()
                )
            }
        }
        if (form.usesBodyWeight == true && form.sharePercent != null) {
            Caption(stringResource(R.string.share_value, form.sharePercent))
        }
        Button(
            onClick = { viewModel.saveOwn(name.text.toString()) },
            enabled = !saving && form.muscle != null && form.sharePercent != null,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
        ) {
            Text(stringResource(R.string.create))
        }
    }
}
