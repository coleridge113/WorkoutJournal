package com.luna.workoutjournal.ui.past

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import com.luna.workoutjournal.domain.WorkoutSet
import com.luna.workoutjournal.domain.comparison
import com.luna.workoutjournal.ui.components.BackButton
import com.luna.workoutjournal.ui.components.Caption
import com.luna.workoutjournal.ui.components.Confirmation
import com.luna.workoutjournal.ui.components.LoadFailed
import com.luna.workoutjournal.ui.components.NoteDialog
import com.luna.workoutjournal.ui.components.NoteSection
import com.luna.workoutjournal.ui.components.SaveFailed
import com.luna.workoutjournal.ui.components.usualText
import com.luna.workoutjournal.ui.components.volumeWithUnit
import com.luna.workoutjournal.ui.components.withNewBest
import com.luna.workoutjournal.ui.components.workoutDate
import com.luna.workoutjournal.ui.theme.heatColor
import com.luna.workoutjournal.ui.workout.SetPanel
import com.luna.workoutjournal.ui.workout.setText
import java.time.LocalDate
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** One finished workout: every set in it, to be corrected, added to or deleted. */
@Composable
fun PastWorkoutScreen(
    workoutId: String,
    onBack: () -> Unit,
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
            workout.exercises.forEach {
                Exercise(it, onOpen = viewModel::openSet, onAdd = viewModel::addSet)
            }
        }
    }

    if (workout == null) return
    state.panel?.let {
        SetPanel(
            correction = it,
            onDismiss = viewModel::closePanel,
            onLighter = viewModel::lighter,
            onHeavier = viewModel::heavier,
            onFewerReps = viewModel::fewerReps,
            onMoreReps = viewModel::moreReps,
            onType = viewModel::typed,
            onSave = viewModel::save,
            onRemove = if (it.setId == null) null else viewModel::askRemove,
            onWarmUp = if (it.setId == null) null else viewModel::setWarmUp,
            onlyWorkingSet = state.onlyWorkingSet
        )
    }
    state.question?.let { Ask(it, viewModel) }
    state.note?.let {
        NoteDialog(
            form = it,
            onType = viewModel::typedNote,
            onSave = viewModel::saveNote,
            onDismiss = viewModel::closeNote
        )
    }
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
    var open by rememberSaveable { mutableStateOf(false) }
    Box(Modifier.offset(x = 12.dp)) {
        IconButton(onClick = { open = true }, modifier = Modifier.size(48.dp)) {
            Icon(
                painter = painterResource(R.drawable.ic_more),
                contentDescription = stringResource(R.string.workout_menu)
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.delete_workout)) },
                onClick = {
                    open = false
                    onDelete()
                }
            )
        }
    }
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
            Box(
                Modifier
                    .size(40.dp)
                    .background(heatColor(workout.level), RoundedCornerShape(10.dp))
            )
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
        Text(
            text = exercise.name,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier
                .padding(top = 14.dp, bottom = 4.dp)
                .semantics { heading() }
        )
        if (exercise.sets.isEmpty() && exercise.warmUps.isEmpty()) {
            Caption(stringResource(R.string.no_sets))
        }
        exercise.warmUps.forEach {
            SetLine(it, R.string.warm_up_number, onClick = { onOpen(it.id) })
        }
        exercise.sets.forEach { SetLine(it, R.string.set_number, onClick = { onOpen(it.id) }) }
        when {
            exercise.basis != null -> AddSetRow(onClick = { onAdd(exercise.exerciseId) })

            // It counts a body weight that isn't known. With an unknown share, nothing.
            exercise.sharePercent != null ->
                Caption(stringResource(R.string.set_needs_body_weight))
        }
    }
}

@Composable
private fun SetLine(set: WorkoutSet, label: Int, onClick: () -> Unit) {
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
        Text(
            text = setText(set.weightGrams, set.reps, set.sharePercent),
            style = MaterialTheme.typography.titleMedium
        )
    }
}

@Composable
private fun AddSetRow(onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(painter = painterResource(R.drawable.ic_add), contentDescription = null)
        Text(
            text = stringResource(R.string.add_set),
            style = MaterialTheme.typography.titleMedium
        )
    }
}
