package com.luna.workoutjournal.ui.playlists

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.luna.workoutjournal.R
import com.luna.workoutjournal.domain.Exercise
import com.luna.workoutjournal.ui.navigation.PickerTarget
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** Ticks exercises to add to a list, or the one to swap in: [onSwapped] then names it. */
@Composable
fun PickerScreen(
    target: PickerTarget,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onSwapped: (String) -> Unit = {},
    viewModel: PickerViewModel = koinViewModel { parametersOf(target) }
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val query = rememberTextFieldState()
    val focus = LocalFocusManager.current
    val list = rememberLazyListState()
    val swapping = target is PickerTarget.Swap

    LaunchedEffect(query) {
        snapshotFlow { query.text.toString() }.collect(viewModel::search)
    }
    // A new search starts at its top.
    LaunchedEffect(state.searched) { list.scrollToItem(0) }
    LaunchedEffect(state.goBack) {
        if (state.goBack) {
            viewModel.wentBack()
            if (swapping) onSwapped(state.ticked.single())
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
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .offset(x = (-12).dp)
                    .size(48.dp)
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_back),
                    contentDescription = stringResource(R.string.back)
                )
            }
            Text(
                text = stringResource(
                    if (swapping) R.string.swap_for_today else R.string.add_exercise
                ),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() }
            )
        }
        OutlinedTextField(
            state = query,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            placeholder = { Text(stringResource(R.string.search_exercises)) },
            leadingIcon = {
                Icon(painter = painterResource(R.drawable.ic_search), contentDescription = null)
            },
            lineLimits = TextFieldLineLimits.SingleLine,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            onKeyboardAction = { focus.clearFocus() }
        )
        MuscleFilter(state.muscles, state.muscle, viewModel::filter)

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
                    items(state.results, key = { it.id }) { exercise ->
                        PickerRow(
                            exercise = exercise,
                            added = exercise.id in state.added,
                            ticked = exercise.id in state.ticked,
                            onToggle = { viewModel.toggle(exercise.id) }
                        )
                    }
                }
            }
        }

        if (state.saveFailed) SaveFailed(Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
        val count = state.ticked.size
        if (count > 0) {
            Button(
                onClick = viewModel::add,
                enabled = !state.saving,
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

    state.own?.let { OwnExerciseSheet(it, state.muscles, state.saving, viewModel) }
    if (state.askingShareFor != null || state.askingOwnShare) {
        ShareQuestion(onAnswer = viewModel::answerShare, onCancel = viewModel::cancelShare)
    }
}

/** A muscle's name as the list has it, with a capital. */
fun muscleLabel(muscle: String): String = muscle.replaceFirstChar { it.uppercase() }

/** One at a time; tapping the chosen one again shows every muscle. */
@Composable
private fun MuscleFilter(muscles: List<String>, chosen: String?, onChoose: (String?) -> Unit) {
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 20.dp)
    ) {
        items(muscles, key = { it }) { muscle ->
            MuscleChip(muscle, muscle == chosen) {
                onChoose(if (muscle == chosen) null else muscle)
            }
        }
    }
}

@Composable
fun MuscleChip(
    muscle: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(muscleLabel(muscle)) },
        modifier = modifier.heightIn(min = 40.dp),
        colors = chipColors()
    )
}

/** A chip that is filled while selected. */
@Composable
internal fun chipColors() = FilterChipDefaults.filterChipColors(
    selectedContainerColor = MaterialTheme.colorScheme.primary,
    selectedLabelColor = MaterialTheme.colorScheme.onPrimary
)

@Composable
private fun PickerRow(exercise: Exercise, added: Boolean, ticked: Boolean, onToggle: () -> Unit) {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(
                value = added || ticked,
                enabled = !added,
                role = Role.Checkbox,
                onValueChange = { onToggle() }
            )
            .heightIn(min = 60.dp)
            .padding(horizontal = 20.dp, vertical = 8.dp),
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
