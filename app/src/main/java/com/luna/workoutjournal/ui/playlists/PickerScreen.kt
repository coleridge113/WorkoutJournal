package com.luna.workoutjournal.ui.playlists

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.luna.workoutjournal.R
import com.luna.workoutjournal.domain.Exercise
import com.luna.workoutjournal.domain.Movement
import com.luna.workoutjournal.ui.components.BackButton
import com.luna.workoutjournal.ui.components.Confirmation
import com.luna.workoutjournal.ui.components.MenuAction
import com.luna.workoutjournal.ui.components.OverflowMenu
import com.luna.workoutjournal.ui.components.SaveFailed
import com.luna.workoutjournal.ui.components.muscleLabel
import com.luna.workoutjournal.ui.components.reportText
import com.luna.workoutjournal.ui.navigation.PickerTarget
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** Ticks exercises to add to a list, or the one to swap in. */
@Composable
fun PickerScreen(
    target: PickerTarget,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PickerViewModel = koinViewModel { parametersOf(target) }
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val query = rememberTextFieldState()
    val focus = LocalFocusManager.current
    val list = rememberLazyListState()
    val swapping = target is PickerTarget.Swap
    var filtering by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(query) {
        query.reportText(viewModel::search)
    }
    // A new search starts at its top.
    LaunchedEffect(state.searched) { list.scrollToItem(0) }
    LaunchedEffect(state.goBack) {
        if (state.goBack) {
            viewModel.wentBack()
            onBack()
        }
    }

    // Safe drawing includes the keyboard, so the button stays above it.
    Column(
        modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(top = 10.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BackButton(onBack, Modifier.offset(x = (-12).dp))
            Text(
                text = stringResource(
                    if (swapping) R.string.swap_for_today else R.string.add_exercise
                ),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() }
            )
        }
        Row(
            modifier = Modifier.padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                state = query,
                modifier = Modifier.weight(1f),
                placeholder = { Text(stringResource(R.string.search_exercises)) },
                leadingIcon = {
                    Icon(painter = painterResource(R.drawable.ic_search), contentDescription = null)
                },
                lineLimits = TextFieldLineLimits.SingleLine,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                onKeyboardAction = { focus.clearFocus() }
            )
            FilterButton(state.muscles.size) {
                focus.clearFocus()
                filtering = true
            }
        }
        if (state.muscles.isNotEmpty()) ChosenMuscles(state.muscles, viewModel::toggleMuscle)

        LazyColumn(
            state = list,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            when {
                state.loading -> Unit

                state.listEmpty -> item(key = "empty") {
                    EmptyList(state.loadFailed, viewModel::loadList)
                }

                else -> {
                    if (state.results.isEmpty()) {
                        item(key = "none") { Message(stringResource(R.string.no_match)) }
                    }
                    if (state.canCreate) {
                        item(key = "create") { CreateRow(viewModel::newExercise) }
                    }
                    state.results.forEach { exercise ->
                        state.headings[exercise.id]?.let { heading ->
                            item(key = "above ${exercise.id}") { ListHeading(heading) }
                        }
                        item(key = exercise.id) {
                            PickerRow(
                                exercise = exercise,
                                added = exercise.id in state.added,
                                ticked = exercise.id in state.ticked,
                                onToggle = { viewModel.toggle(exercise.id) },
                                onEdit = {
                                    focus.clearFocus()
                                    viewModel.editOwn(exercise.id)
                                }.takeIf { state.canChangeOwn && exercise.isCustom },
                                onDelete = {
                                    focus.clearFocus()
                                    viewModel.askDelete(exercise.id)
                                }
                            )
                        }
                    }
                }
            }
        }

        if (state.saveFailed) SaveFailed(Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
        if (state.askFailed) {
            Text(
                text = stringResource(R.string.playlists_load_failed),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite }
            )
        }
        val count = state.ticked.size
        if (count > 0) {
            Button(
                onClick = viewModel::add,
                enabled = !state.saving && !state.removing,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .heightIn(min = 56.dp)
            ) {
                Text(
                    if (swapping) {
                        stringResource(R.string.swap_exercise)
                    } else {
                        pluralStringResource(R.plurals.add_exercises, count, count)
                    }
                )
            }
        }
    }

    if (filtering) {
        MuscleFilterSheet(
            chosen = state.muscles,
            shown = state.results.size,
            onToggle = viewModel::toggleMuscle,
            onClear = viewModel::clearMuscles,
            onDismiss = { filtering = false }
        )
    }
    state.own?.let { OwnExerciseSheet(it, state.saving, viewModel) }
    state.deleting?.let { DeleteExercise(it, viewModel::delete, viewModel::cancelDelete) }
    if (state.askingShareFor != null || state.askingOwnShare) {
        ShareQuestion(onAnswer = viewModel::answerShare, onCancel = viewModel::cancelShare)
    }
}

@Composable
private fun DeleteExercise(question: DeleteQuestion, onDelete: () -> Unit, onCancel: () -> Unit) {
    val message = if (question.playlists.isEmpty()) {
        stringResource(R.string.delete_exercise_kept)
    } else {
        val names = playlistNames(
            question.playlists,
            and = stringResource(R.string.names_and),
            more = stringResource(R.string.names_more)
        )
        pluralStringResource(R.plurals.delete_exercise_playlists, question.playlists.size, names)
    }
    Confirmation(
        question = stringResource(R.string.delete_exercise_question, question.name),
        confirmLabel = stringResource(R.string.delete),
        onConfirm = onDelete,
        onCancel = onCancel,
        message = message
    )
}

private const val NAMES_SHOWN = 5

/** "A", "A and B", "A, B and C"; past five, the rest are counted. */
internal fun playlistNames(names: List<String>, and: String, more: String): String = when {
    names.size > NAMES_SHOWN ->
        more.format(names.take(NAMES_SHOWN).joinToString(), names.size - NAMES_SHOWN)

    names.size > 1 -> and.format(names.dropLast(1).joinToString(), names.last())

    else -> names.joinToString()
}

@Composable
private fun ListHeading(divider: PickerHeading) {
    val text = when (divider) {
        is PickerHeading.Others -> stringResource(
            when (divider.movement) {
                Movement.Row -> R.string.other_rows
                Movement.Press -> R.string.other_presses
                Movement.Curl -> R.string.other_curls
                Movement.Raise -> R.string.other_raises
                Movement.Pulldown -> R.string.other_pulldowns
                Movement.Fly -> R.string.other_flyes
            }
        )

        is PickerHeading.Rest ->
            divider.muscle
                ?.let { stringResource(R.string.other_muscle_exercises, it) }
                ?: stringResource(R.string.other_exercises)
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 8.dp)
            .semantics { heading() }
    )
}

/** [onEdit] is null for an exercise that can't be changed here, which has no menu. */
@Composable
private fun PickerRow(
    exercise: Exercise,
    added: Boolean,
    ticked: Boolean,
    onToggle: () -> Unit,
    onEdit: (() -> Unit)?,
    onDelete: () -> Unit
) {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Row(
            modifier = Modifier
                .weight(1f)
                .toggleable(
                    value = added || ticked,
                    enabled = !added,
                    role = Role.Checkbox,
                    onValueChange = { onToggle() }
                )
                .heightIn(min = 60.dp)
                .padding(
                    start = 20.dp,
                    top = 8.dp,
                    end = if (onEdit == null) 20.dp else 4.dp,
                    bottom = 8.dp
                ),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(text = exercise.name, style = MaterialTheme.typography.titleMedium)
                val muscle = muscleLabel(exercise.muscle)
                Text(
                    text = if (added) stringResource(R.string.already_added, muscle) else muscle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            // The whole row is the control.
            Checkbox(checked = added || ticked, onCheckedChange = null, enabled = !added)
        }
        // Beside the row's control, so it works on an added one and is read on its own.
        if (onEdit != null) {
            OverflowMenu(
                description = stringResource(R.string.exercise_options, exercise.name),
                actions = listOf(
                    MenuAction(R.string.edit, onEdit),
                    MenuAction(R.string.delete, onDelete)
                ),
                modifier = Modifier.padding(end = 8.dp)
            )
        }
    }
}

@Composable
private fun CreateRow(onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .heightIn(min = 52.dp)
    ) {
        Icon(painter = painterResource(R.drawable.ic_add), contentDescription = null)
        Text(
            text = stringResource(R.string.create_exercise),
            modifier = Modifier
                .weight(1f)
                .padding(start = 10.dp)
        )
    }
}

@Composable
private fun EmptyList(failed: Boolean, onRetry: () -> Unit) {
    Column {
        Message(
            stringResource(if (failed) R.string.list_load_failed else R.string.list_missing)
        )
        Button(
            onClick = onRetry,
            modifier = Modifier
                .padding(horizontal = 20.dp)
                .heightIn(min = 48.dp)
        ) {
            Text(stringResource(R.string.try_again))
        }
    }
}

@Composable
private fun Message(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)
    )
}
