package com.luna.workoutjournal.ui.playlists

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.luna.workoutjournal.R
import com.luna.workoutjournal.domain.NameCheck

/** Your own exercise: name, main muscle, and whether it uses your body weight. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OwnExerciseSheet(
    form: OwnForm,
    muscles: List<String>,
    saving: Boolean,
    viewModel: PickerViewModel
) {
    ModalBottomSheet(
        onDismissRequest = viewModel::closeOwn,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainer
    ) {
        // The sheet is its own window, so it has its own focus.
        val focus = LocalFocusManager.current
        val name = rememberTextFieldState(form.name)
        LaunchedEffect(name) {
            snapshotFlow { name.text.toString() }.collect(viewModel::ownName)
        }

        val error = when {
            form.failed -> stringResource(R.string.save_failed)

            else -> when (val problem = form.problem) {
                NameCheck.Blank -> stringResource(R.string.name_blank)

                NameCheck.TooLong -> stringResource(R.string.name_too_long)

                is NameCheck.Taken ->
                    stringResource(R.string.exercise_name_taken, problem.existing)

                is NameCheck.Ok, null -> null
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.create_exercise),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() }
            )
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
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                        )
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
}

@Composable
private fun Caption(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}
