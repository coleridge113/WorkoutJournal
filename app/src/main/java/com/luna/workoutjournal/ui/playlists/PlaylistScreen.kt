package com.luna.workoutjournal.ui.playlists

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.luna.workoutjournal.R
import com.luna.workoutjournal.data.PlaylistEntry
import com.luna.workoutjournal.ui.components.RecentTotals
import com.luna.workoutjournal.ui.theme.Background
import com.luna.workoutjournal.ui.theme.Destructive
import com.luna.workoutjournal.ui.workout.StartWorkoutHost
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import sh.calvin.reorderable.ReorderableCollectionItemScope
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

/** How far a lifted row's background reaches past its text on each side. */
private val LiftMargin = 8.dp

// List keys that no exercise id can be.
private const val HEADER_KEY = "#header"
private const val ADD_KEY = "#add"

@Composable
fun PlaylistScreen(
    playlistId: String,
    onBack: () -> Unit,
    onAddExercise: () -> Unit,
    onOpenWorkout: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PlaylistViewModel = koinViewModel { parametersOf(playlistId) }
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val playlist = state.playlist

    LaunchedEffect(state.goBack) {
        if (state.goBack) {
            viewModel.wentBack()
            onBack()
        }
    }

    StartWorkoutHost(state.start, viewModel.starter, onOpenWorkout)

    val navigationBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val listState = rememberLazyListState()
    val haptic = LocalHapticFeedback.current
    val reorderState = rememberReorderableLazyListState(
        lazyListState = listState,
        // Scrolling starts above the navigation bar, which the list runs under.
        scrollThresholdPadding = PaddingValues(bottom = navigationBar)
    ) { from, to ->
        viewModel.moveExercise(from.key as String, to.key as String)
    }

    // An empty playlist has nothing to start; its page offers adding instead.
    val canStart = playlist?.exercises?.isNotEmpty() == true
    Column(modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(
                        WindowInsetsSides.Top + WindowInsetsSides.Horizontal
                    )
                ),
            // Narrower than the text's margin, so a lifted row has room around it.
            contentPadding = PaddingValues(
                start = 20.dp - LiftMargin,
                top = 10.dp,
                end = 20.dp - LiftMargin,
                bottom = if (canStart) 0.dp else 20.dp + navigationBar
            )
        ) {
            item(key = HEADER_KEY) {
                Column(
                    modifier = Modifier.padding(
                        start = LiftMargin,
                        end = LiftMargin,
                        bottom = 4.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        // The arrow and the dots line up with the edges of the text below.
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
                        if (playlist != null) {
                            PlaylistMenu(
                                onRename = viewModel::askRename,
                                onDelete = viewModel::askDelete
                            )
                        }
                    }
                    if (playlist != null) {
                        val record = state.record
                        Text(
                            text = playlist.name,
                            style = MaterialTheme.typography.displaySmall,
                            modifier = Modifier
                                .padding(bottom = if (record == null) 14.dp else 0.dp)
                                .semantics { heading() }
                        )
                        record?.let {
                            RecentTotals(it, Modifier.padding(bottom = 14.dp))
                        }
                        val failed = state.saveFailed || state.start.failed
                        if (failed && state.panel == null) SaveFailed()
                    }
                }
            }
            if (playlist != null) {
                itemsIndexed(
                    playlist.exercises,
                    key = { _, it -> it.exerciseId }
                ) { index, exercise ->
                    ReorderableItem(
                        state = reorderState,
                        key = exercise.exerciseId,
                        // Rows slide aside, but appear and go at once.
                        animateItemModifier = Modifier.animateItem(
                            fadeInSpec = null,
                            fadeOutSpec = null
                        )
                    ) { isDragging ->
                        ExerciseRow(
                            exercise = exercise,
                            isFirst = index == 0,
                            isLast = index == playlist.exercises.lastIndex,
                            isDragging = isDragging,
                            onDragStarted = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            },
                            onDragStopped = viewModel::saveOrder,
                            onOpen = { viewModel.openPanel(exercise.exerciseId) },
                            onMove = { up -> viewModel.move(exercise.exerciseId, up) }
                        )
                    }
                }
                item(key = ADD_KEY) {
                    AddExerciseRow(onAddExercise, Modifier.padding(horizontal = LiftMargin))
                }
            }
        }
        if (canStart) StartButton(viewModel::start)
    }

    if (playlist == null) return
    state.panel?.let {
        ExercisePanel(it, state.defaultRestSeconds, state.saveFailed, viewModel)
    }
    if (state.askingShare) {
        ShareQuestion(onAnswer = viewModel::setShare, onCancel = viewModel::cancelShare)
    }
    state.panel?.takeIf { state.askingToRemove }?.let {
        Confirmation(
            question = stringResource(R.string.remove_question, it.name, playlist.name),
            confirmLabel = stringResource(R.string.remove),
            onConfirm = viewModel::remove,
            onCancel = viewModel::cancelRemove
        )
    }
    if (state.askingToDelete) {
        Confirmation(
            question = stringResource(R.string.delete_question, playlist.name),
            confirmLabel = stringResource(R.string.delete),
            onConfirm = viewModel::delete,
            onCancel = viewModel::cancelDelete
        )
    }
    if (state.deleteRefused) {
        AlertDialog(
            onDismissRequest = viewModel::closeDeleteRefused,
            text = {
                Text(
                    stringResource(R.string.delete_refused, playlist.name),
                    style = MaterialTheme.typography.bodyLarge
                )
            },
            confirmButton = {
                Button(onClick = viewModel::closeDeleteRefused) {
                    Text(stringResource(R.string.ok))
                }
            }
        )
    }
    state.nameForm?.let { form ->
        NameDialog(
            title = stringResource(R.string.rename_playlist),
            confirmLabel = stringResource(R.string.save),
            form = form,
            saving = state.saving,
            onNameChange = viewModel::nameChanged,
            onSave = viewModel::rename,
            onDismiss = viewModel::closeName
        )
    }
}

@Composable
private fun StartButton(onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(
                    WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal
                )
            )
            .padding(start = 20.dp, top = 8.dp, end = 20.dp, bottom = 16.dp)
            .fillMaxWidth()
            .heightIn(min = 60.dp)
    ) {
        Text(stringResource(R.string.start_workout))
    }
}

@Composable
fun SaveFailed(modifier: Modifier = Modifier) {
    Text(
        text = stringResource(R.string.save_failed),
        style = MaterialTheme.typography.bodyLarge,
        modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite }
    )
}

@Composable
private fun PlaylistMenu(onRename: () -> Unit, onDelete: () -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    Box(Modifier.offset(x = 12.dp)) {
        IconButton(onClick = { open = true }, modifier = Modifier.size(48.dp)) {
            Icon(
                painter = painterResource(R.drawable.ic_more),
                contentDescription = stringResource(R.string.playlist_menu)
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.rename)) },
                onClick = {
                    open = false
                    onRename()
                }
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.delete)) },
                onClick = {
                    open = false
                    onDelete()
                }
            )
        }
    }
}

@Composable
private fun ReorderableCollectionItemScope.ExerciseRow(
    exercise: PlaylistEntry,
    isFirst: Boolean,
    isLast: Boolean,
    isDragging: Boolean,
    onDragStarted: () -> Unit,
    onDragStopped: () -> Unit,
    onOpen: () -> Unit,
    onMove: (up: Boolean) -> Unit
) {
    val elevation by animateDpAsState(if (isDragging) 6.dp else 0.dp, label = "lift")
    val up = stringResource(R.string.move_up, exercise.name)
    val down = stringResource(R.string.move_down, exercise.name)
    Surface(
        color = if (isDragging) {
            MaterialTheme.colorScheme.surfaceContainerHigh
        } else {
            MaterialTheme.colorScheme.surface
        },
        shape = RoundedCornerShape(if (isDragging) 8.dp else 0.dp),
        shadowElevation = elevation
    ) {
        Column(Modifier.padding(horizontal = LiftMargin)) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 60.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(onClick = onOpen)
                        .semantics {
                            customActions = listOfNotNull(
                                CustomAccessibilityAction(up) {
                                    onMove(true)
                                    true
                                }.takeUnless { isFirst },
                                CustomAccessibilityAction(down) {
                                    onMove(false)
                                    true
                                }.takeUnless { isLast }
                            )
                        }
                        .padding(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    Text(text = exercise.name, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = planText(exercise.plan, exercise.sharePercent),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Box(
                    modifier = Modifier
                        .draggableHandle(
                            onDragStarted = { onDragStarted() },
                            onDragStopped = onDragStopped
                        )
                        .size(48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    // Screen readers move rows with the actions above instead.
                    Icon(
                        painter = painterResource(R.drawable.ic_drag),
                        contentDescription = null
                    )
                }
            }
        }
    }
}

@Composable
private fun AddExerciseRow(onClick: () -> Unit, modifier: Modifier = Modifier) = Column(modifier) {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 52.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(painter = painterResource(R.drawable.ic_add), contentDescription = null)
        Text(
            text = stringResource(R.string.add_exercise),
            style = MaterialTheme.typography.titleMedium
        )
    }
}

@Composable
private fun Confirmation(
    question: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onCancel: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onCancel,
        text = { Text(question, style = MaterialTheme.typography.bodyLarge) },
        confirmButton = {
            val colors = ButtonDefaults.buttonColors(
                containerColor = Destructive,
                contentColor = Background
            )
            Button(onClick = onConfirm, colors = colors) { Text(confirmLabel) }
        },
        dismissButton = {
            TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) }
        }
    )
}
