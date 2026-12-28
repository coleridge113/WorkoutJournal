package com.luna.workoutjournal.ui.past

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.luna.workoutjournal.R
import com.luna.workoutjournal.domain.DayWorkout
import com.luna.workoutjournal.domain.HeatLevel
import com.luna.workoutjournal.domain.PastExercise
import com.luna.workoutjournal.domain.WeightUnit
import com.luna.workoutjournal.domain.WorkoutSet
import com.luna.workoutjournal.domain.comparison
import com.luna.workoutjournal.ui.components.AppSheet
import com.luna.workoutjournal.ui.components.BackButton
import com.luna.workoutjournal.ui.components.Caption
import com.luna.workoutjournal.ui.components.Confirmation
import com.luna.workoutjournal.ui.components.HeatSquare
import com.luna.workoutjournal.ui.components.LoadFailed
import com.luna.workoutjournal.ui.components.MenuAction
import com.luna.workoutjournal.ui.components.NoteDialogHost
import com.luna.workoutjournal.ui.components.NoteSection
import com.luna.workoutjournal.ui.components.OverflowMenu
import com.luna.workoutjournal.ui.components.SaveFailed
import com.luna.workoutjournal.ui.components.readsMixed
import com.luna.workoutjournal.ui.components.usualText
import com.luna.workoutjournal.ui.components.volumeWithUnit
import com.luna.workoutjournal.ui.components.withNewBest
import com.luna.workoutjournal.ui.components.workoutDate
import com.luna.workoutjournal.ui.workout.SetPanel
import com.luna.workoutjournal.ui.workout.setText
import java.time.LocalDate
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

private val QuietPlus = Color(0xFF8F8F8F)

/** One finished workout: every set in it, to be corrected, added to or deleted. */
@Composable
fun PastWorkoutScreen(
    workoutId: String,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PastWorkoutViewModel = koinViewModel { parametersOf(workoutId) }
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val workout = state.workout.takeUnless { state.failed }

    LaunchedEffect(state.goBack) {
        if (state.goBack) {
            viewModel.wentBack()
            onBack()
        }
    }

    // The failure is said near the top, which may be scrolled away.
    val scroll = rememberScrollState()
    // Saved, so that turning the phone doesn't scroll there again.
    var scrolledToFailure by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(state.saveFailed) {
        if (!state.saveFailed) {
            scrolledToFailure = false
        } else if (!scrolledToFailure) {
            scrolledToFailure = true
            scroll.animateScrollTo(0)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(scroll)
            .padding(start = 20.dp, top = 10.dp, end = 20.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            // The arrow and the dots line up with the edges of the text below.
            BackButton(onBack, Modifier.offset(x = (-12).dp))
            // Nothing unseen is offered for deleting.
            if (workout != null) WorkoutMenu(onDelete = viewModel::askDelete)
        }
        if (state.failed) LoadFailed(viewModel::retry)
        val today = state.today
        if (workout != null && today != null) {
            Summary(workout.workout, today)
            if (state.saveFailed) SaveFailed()
            NoteSection(workout.note, viewModel::editNote)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                workout.exercises.forEach {
                    Exercise(it, onOpen = viewModel::openSet, onAdd = viewModel::addSet)
                }
            }
        }
    }

    if (workout == null) return
    state.panel?.let {
        SetPanel(
            correction = it,
            onDismiss = viewModel::closePanel,
            onChange = viewModel::adjust,
            onSave = viewModel::save,
            onRemove = if (it.setId == null) null else viewModel::askRemove,
            onWarmUp = if (it.setId == null) null else viewModel::setWarmUp,
            onlyWorkingSet = state.onlyWorkingSet,
            exerciseName = state.panelExercise
        )
    }
    state.needsBodyWeight?.let {
        NeedsBodyWeight(
            missed = it,
            onDismiss = viewModel::closePanel,
            onOpenSettings = {
                viewModel.closePanel()
                onOpenSettings()
            }
        )
    }
    state.question?.let { Ask(it, viewModel) }
    NoteDialogHost(state.note, viewModel.notes)
}

@Composable
private fun Ask(question: PastQuestion, viewModel: PastWorkoutViewModel) {
    when (question) {
        is PastQuestion.RemoveSet -> Confirmation(
            question = stringResource(
                if (question.warmUp) {
                    R.string.remove_warm_up_question
                } else {
                    R.string.remove_set_question
                },
                question.setNumber
            ),
            confirmLabel = stringResource(R.string.remove),
            onConfirm = viewModel::remove,
            onCancel = viewModel::closeQuestion
        )

        is PastQuestion.OnlySet -> Confirmation(
            question = stringResource(
                if (question.warmUpsLeft) {
                    R.string.only_working_set_question
                } else {
                    R.string.only_set_question
                }
            ),
            confirmLabel = stringResource(R.string.delete),
            onConfirm = viewModel::delete,
            onCancel = viewModel::closeQuestion
        )

        is PastQuestion.DeleteWorkout -> Confirmation(
            question = stringResource(R.string.delete_workout_question),
            message = pluralStringResource(
                R.plurals.delete_workout_sets,
                question.setCount,
                question.setCount
            ),
            confirmLabel = stringResource(R.string.delete),
            onConfirm = viewModel::delete,
            onCancel = viewModel::closeQuestion
        )
    }
}

@Composable
private fun WorkoutMenu(onDelete: () -> Unit) {
    OverflowMenu(
        description = stringResource(R.string.workout_menu),
        actions = listOf(MenuAction(R.string.delete_workout, onDelete)),
        modifier = Modifier.offset(x = 12.dp)
    )
}

/** The playlist, the date, and the total as it compares with the usual saved with it. */
@Composable
private fun Summary(workout: DayWorkout, today: LocalDate) {
    val date = workoutDate(workout.date, today)
    val compared = usualText(workout.comparison)?.let {
        withNewBest(it, workout.level == HeatLevel.NEW_BEST)
    }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = workout.playlistName,
                style = MaterialTheme.typography.displaySmall,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                text = date,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Row(
            modifier = Modifier.semantics(mergeDescendants = true) {},
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            HeatSquare(workout.level)
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = volumeWithUnit(workout.volumeGrams),
                    style = MaterialTheme.typography.headlineSmall
                )
                compared?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun Exercise(exercise: PastExercise, onOpen: (String) -> Unit, onAdd: (String) -> Unit) {
    Column {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(Modifier.heightIn(min = 48.dp)) {
            Text(
                text = exercise.name,
                style = MaterialTheme.typography.titleMedium,
                // Centers one line in the row, level with the +.
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 12.5.dp)
                    .semantics { heading() }
            )
            // Nothing can be counted for an unknown share.
            if (exercise.basis != null || exercise.sharePercent != null) {
                AddSetButton(exercise.name) { onAdd(exercise.exerciseId) }
            }
        }
        if (exercise.sets.isEmpty() && exercise.warmUps.isEmpty()) {
            Caption(stringResource(R.string.no_sets))
        }
        exercise.warmUps.forEach {
            SetLine(it, exercise.unit, R.string.warm_up_number, onClick = { onOpen(it.id) })
        }
        exercise.sets.forEach {
            SetLine(it, exercise.unit, R.string.set_number, onClick = { onOpen(it.id) })
        }
    }
}

@Composable
private fun AddSetButton(exercise: String, onClick: () -> Unit) {
    // Past the text's edge, so that the plus itself lines up with the set values,
    // and up, level with the name's capitals.
    IconButton(onClick, Modifier.offset(x = 15.dp, y = (-3).dp)) {
        Icon(
            painter = painterResource(R.drawable.ic_add_thin),
            contentDescription = stringResource(R.string.add_set_to, exercise),
            tint = QuietPlus
        )
    }
}

@Composable
private fun NeedsBodyWeight(missed: MissedSet, onDismiss: () -> Unit, onOpenSettings: () -> Unit) {
    AppSheet(
        title = stringResource(R.string.set_number, missed.setNumber),
        onDismiss = onDismiss,
        overline = missed.exerciseName
    ) {
        Text(
            text = stringResource(R.string.set_needs_body_weight),
            style = MaterialTheme.typography.bodyLarge
        )
        Button(
            onClick = onOpenSettings,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
        ) {
            Text(stringResource(R.string.open_settings))
        }
    }
}

@Composable
private fun SetLine(set: WorkoutSet, unit: WeightUnit?, label: Int, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                onClickLabel = stringResource(R.string.correct_set),
                role = Role.Button,
                onClick = onClick
            )
            .heightIn(min = 48.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(label, set.setNumber),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        val text = setText(set.weight, set.reps, set.sharePercent, unit)
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.readsMixed(text)
        )
    }
}
