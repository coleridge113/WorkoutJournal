package com.luna.workoutjournal.ui.playlists

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.luna.workoutjournal.R
import com.luna.workoutjournal.data.PlaylistEntry

/** An exercise's plan and share, edited in place: every change saves. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExercisePanel(exercise: PlaylistEntry, saveFailed: Boolean, viewModel: PlaylistViewModel) {
    val plan = exercise.plan
    ModalBottomSheet(
        onDismissRequest = viewModel::closePanel,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainer
    ) {
        // The sheet is its own window, so it has its own focus.
        val focus = LocalFocusManager.current

        /** Applies anything being typed before the button does its own change. */
        fun tap(action: () -> Unit): () -> Unit = {
            focus.clearFocus()
            action()
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = exercise.name,
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() }
            )
            if (saveFailed) SaveFailed()
            NumberRow(
                label = stringResource(R.string.sets),
                value = plan.sets.toString(),
                field = PlanField.Sets,
                fewerLabel = stringResource(R.string.fewer_sets),
                moreLabel = stringResource(R.string.more_sets),
                canLower = plan.withSets(plan.sets - 1) != plan,
                canRaise = plan.withSets(plan.sets + 1) != plan,
                onFewer = tap(viewModel::fewerSets),
                onMore = tap(viewModel::moreSets),
                viewModel = viewModel
            )
            NumberRow(
                label = stringResource(R.string.reps),
                value = plan.reps?.toString().orEmpty(),
                field = PlanField.Reps,
                fewerLabel = stringResource(R.string.fewer_reps),
                moreLabel = stringResource(R.string.more_reps),
                canLower = plan.reps?.let { plan.withReps(it - 1) != plan } ?: false,
                canRaise = plan.withReps((plan.reps ?: 0) + 1) != plan,
                onFewer = tap(viewModel::fewerReps),
                onMore = tap(viewModel::moreReps),
                viewModel = viewModel
            )
            NumberRow(
                label = stringResource(R.string.weight_kg),
                value = plan.weightGrams?.let(::formatKg).orEmpty(),
                field = PlanField.Weight,
                fewerLabel = stringResource(R.string.less_weight),
                moreLabel = stringResource(R.string.more_weight),
                canLower = plan.lighter() != plan,
                canRaise = plan.heavier() != plan,
                onFewer = tap(viewModel::lighter),
                onMore = tap(viewModel::heavier),
                viewModel = viewModel
            )
            Note(stringResource(R.string.plan_note))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = exercise.sharePercent
                        ?.let { stringResource(R.string.share_value, it) }
                        ?: stringResource(R.string.share_unknown),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f)
                )
                val change = stringResource(R.string.change_share)
                TextButton(
                    onClick = tap(viewModel::askShare),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .semantics { contentDescription = change }
                ) {
                    Text(stringResource(R.string.change))
                }
            }
            Note(stringResource(R.string.share_note))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            TextButton(
                onClick = tap(viewModel::askRemove),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
            ) {
                Text(stringResource(R.string.remove_from_playlist), textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun Note(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

/** A number with a button each side. Tapping the number types it. */
@Composable
private fun NumberRow(
    label: String,
    value: String,
    field: PlanField,
    fewerLabel: String,
    moreLabel: String,
    canLower: Boolean,
    canRaise: Boolean,
    onFewer: () -> Unit,
    onMore: () -> Unit,
    viewModel: PlaylistViewModel
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StepButton(R.drawable.ic_minus, fewerLabel, canLower, onFewer)
            NumberField(
                label = label,
                value = value,
                keyboard = if (field == PlanField.Weight) {
                    KeyboardType.Decimal
                } else {
                    KeyboardType.Number
                },
                onStart = { viewModel.startTyping(field) },
                onType = viewModel::typed,
                onCommit = viewModel::commitTyped,
                modifier = Modifier.weight(1f)
            )
            StepButton(R.drawable.ic_add, moreLabel, canRaise, onMore)
        }
    }
}

@Composable
private fun StepButton(icon: Int, label: String, enabled: Boolean, onClick: () -> Unit) {
    FilledIconButton(
        onClick = onClick,
        modifier = Modifier.size(52.dp),
        enabled = enabled,
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
        )
    ) {
        Icon(painter = painterResource(icon), contentDescription = label)
    }
}

/** Shows [value] until it is focused; what is typed applies on Done or on leaving. */
@Composable
private fun NumberField(
    label: String,
    value: String,
    keyboard: KeyboardType,
    onStart: () -> Unit,
    onType: (String) -> Unit,
    onCommit: () -> Unit,
    modifier: Modifier = Modifier
) {
    val field = rememberTextFieldState(value)
    var focused by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val commit by rememberUpdatedState(onCommit)

    LaunchedEffect(value, focused) {
        if (!focused) field.setTextAndPlaceCursorAtEnd(value)
    }
    LaunchedEffect(focused) {
        if (focused) {
            // So typing replaces the number.
            field.edit { selection = TextRange(0, length) }
            snapshotFlow { field.text.toString() }.collect(onType)
        }
    }
    DisposableEffect(Unit) { onDispose { commit() } }

    BasicTextField(
        state = field,
        modifier = modifier
            .onFocusChanged {
                if (it.isFocused != focused) {
                    focused = it.isFocused
                    if (it.isFocused) onStart() else onCommit()
                }
            }
            .semantics { contentDescription = label },
        textStyle = MaterialTheme.typography.headlineSmall.copy(
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        ),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.onSurface),
        lineLimits = TextFieldLineLimits.SingleLine,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard, imeAction = ImeAction.Done),
        onKeyboardAction = { focus.clearFocus() },
        decorator = { input ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .background(
                        MaterialTheme.colorScheme.secondaryContainer,
                        RoundedCornerShape(16.dp)
                    )
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                if (field.text.isEmpty() && !focused) {
                    Text(
                        text = stringResource(R.string.blank_value),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                input()
            }
        }
    )
}
