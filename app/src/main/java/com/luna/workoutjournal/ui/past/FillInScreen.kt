package com.luna.workoutjournal.ui.past

import android.content.res.Resources
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.luna.workoutjournal.R
import com.luna.workoutjournal.domain.DraftExercise
import com.luna.workoutjournal.domain.DraftSet
import com.luna.workoutjournal.domain.HeatLevel
import com.luna.workoutjournal.domain.SaveState
import com.luna.workoutjournal.domain.WeightUnit
import com.luna.workoutjournal.domain.formatWeight
import com.luna.workoutjournal.domain.heavierBody
import com.luna.workoutjournal.domain.lighterBody
import com.luna.workoutjournal.ui.components.AppSheet
import com.luna.workoutjournal.ui.components.BackButton
import com.luna.workoutjournal.ui.components.Confirmation
import com.luna.workoutjournal.ui.components.LoadFailed
import com.luna.workoutjournal.ui.components.LocalWeightUnit
import com.luna.workoutjournal.ui.components.NumberRow
import com.luna.workoutjournal.ui.components.PerUnit
import com.luna.workoutjournal.ui.components.SaveFailed
import com.luna.workoutjournal.ui.components.amountString
import com.luna.workoutjournal.ui.components.dayBodyWeightLabel
import com.luna.workoutjournal.ui.components.tap
import com.luna.workoutjournal.ui.components.volumeWithUnit
import com.luna.workoutjournal.ui.components.weightWithUnit
import com.luna.workoutjournal.ui.components.workoutDate
import com.luna.workoutjournal.ui.playlists.ShareQuestion
import com.luna.workoutjournal.ui.theme.Control
import com.luna.workoutjournal.ui.theme.Destructive
import com.luna.workoutjournal.ui.theme.FieldOutline
import com.luna.workoutjournal.ui.theme.Outline
import com.luna.workoutjournal.ui.theme.Raised
import com.luna.workoutjournal.ui.theme.TextSecondary
import com.luna.workoutjournal.ui.theme.heatColor
import com.luna.workoutjournal.ui.workout.SetPanel

private const val TILES_ACROSS = 3

/** Fills in a workout for a past day, to be checked, ticked and saved. */
@Composable
fun FillInScreen(
    viewModel: FillInViewModel,
    onBack: () -> Unit,
    onHome: () -> Unit,
    onAddExercise: (added: Set<String>) -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val page = state.page

    LaunchedEffect(state.goHome) {
        if (state.goHome) {
            viewModel.wentHome()
            onHome()
        }
    }

    Column(
        modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        TopBar(onBack)
        if (state.failed) LoadFailed(viewModel::retry, Modifier.padding(20.dp))
        if (page == null) return@Column
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, top = 8.dp, end = 20.dp, bottom = 16.dp)
        ) {
            Heading(page)
            Column(
                modifier = Modifier.padding(top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                page.draft.exercises.forEach {
                    Exercise(it, page.draft.bodyWeightGrams, viewModel)
                }
                AddExerciseRow {
                    onAddExercise(page.draft.exercises.map { it.exerciseId }.toSet())
                }
            }
        }
        SaveBar(page.draft.left, state.saving, state.saveFailed, viewModel::save)
    }

    if (page == null) return
    state.panel?.let { Panel(it, viewModel) }
    state.bodyWeightPanel?.let { BodyWeightPanel(it, viewModel) }
    if (state.askingShareFor != null) {
        ShareQuestion(onAnswer = viewModel::answerShare, onCancel = viewModel::cancelShare)
    }
    if (state.askingLeave) {
        Confirmation(
            question = stringResource(R.string.past_leave_question),
            message = stringResource(
                R.string.past_leave_message,
                page.playlistName,
                workoutDate(page.date, page.today)
            ),
            confirmLabel = stringResource(R.string.past_leave),
            cancelLabel = stringResource(R.string.past_keep_editing),
            onConfirm = viewModel::leave,
            onCancel = viewModel::keepEditing
        )
    }
}

@Composable
private fun TopBar(onBack: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 10.dp)
    ) {
        BackButton(onBack, Modifier.align(Alignment.CenterStart))
        Text(
            text = stringResource(R.string.past_add_title),
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.align(Alignment.Center)
        )
    }
}

@Composable
private fun Heading(page: FillInPage) {
    Text(
        text = page.playlistName,
        style = MaterialTheme.typography.headlineLarge,
        modifier = Modifier.semantics { heading() }
    )
    Text(
        text = workoutDate(page.date, page.today),
        style = MaterialTheme.typography.bodyMedium,
        color = TextSecondary,
        modifier = Modifier.padding(top = 4.dp)
    )
    Row(
        modifier = Modifier.padding(top = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Square(page.level)
        Text(
            text = volumeWithUnit(page.draft.volumeGrams),
            style = MaterialTheme.typography.headlineSmall,
            // Said after each change.
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
        )
    }
    Text(
        text = page.lastDate
            ?.let { stringResource(R.string.past_filled_from, workoutDate(it, page.today)) }
            ?: stringResource(R.string.past_never_done),
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.padding(top = 12.dp)
    )
}

/** The color the day would get, or an empty outline with nothing lifted. */
@Composable
private fun Square(level: HeatLevel?) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        Modifier
            .size(40.dp)
            .then(
                if (level == null) {
                    Modifier.border(1.dp, Outline, shape)
                } else {
                    Modifier.background(heatColor(level), shape)
                }
            )
    )
}

@Composable
private fun Exercise(exercise: DraftExercise, bodyWeightGrams: Long?, viewModel: FillInViewModel) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(Raised, RoundedCornerShape(16.dp))
            .padding(bottom = if (exercise.countsBodyWeight) 0.dp else 12.dp)
    ) {
        Row(Modifier.padding(top = 4.dp, bottom = 4.dp)) {
            Tick(exercise, onClick = { viewModel.tick(exercise.exerciseId) })
            Text(
                text = exercise.name,
                style = MaterialTheme.typography.titleMedium,
                // Level with the middle of the tick while it is one line.
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 12.dp)
                    .semantics { heading() }
            )
            Menu(
                name = exercise.name,
                onAddSet = { viewModel.addSet(exercise.exerciseId) },
                onRemove = { viewModel.removeExercise(exercise.exerciseId) }
            )
        }
        Column(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            exercise.sets.withIndex().chunked(TILES_ACROSS).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEach { (index, set) ->
                        Tile(
                            exercise,
                            index,
                            set,
                            onClick = { viewModel.openSet(exercise.exerciseId, index) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    repeat(TILES_ACROSS - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        if (exercise.countsBodyWeight) {
            BodyWeightRow(bodyWeightGrams, viewModel::openBodyWeight)
        }
    }
}

@Composable
private fun Tick(exercise: DraftExercise, onClick: () -> Unit) {
    val blanks = exercise.sets.count { it.weightGrams == null }
    val label =
        if (blanks > 0) {
            pluralStringResource(R.plurals.past_blank_label, blanks, exercise.name, blanks)
        } else {
            stringResource(R.string.past_tick_label, exercise.name)
        }
    val color = if (exercise.ticked) MaterialTheme.colorScheme.primary else TextSecondary
    Box(
        modifier = Modifier
            .size(48.dp)
            .toggleable(
                value = exercise.ticked,
                role = Role.Checkbox,
                onValueChange = { onClick() }
            )
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .then(
                    if (exercise.ticked) {
                        Modifier.background(color, CircleShape)
                    } else {
                        Modifier.drawBehind {
                            val width = 2.dp.toPx()
                            val dashes =
                                PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))
                            drawCircle(
                                color = color,
                                radius = (size.minDimension - width) / 2,
                                style = Stroke(width, pathEffect = dashes.takeIf { blanks > 0 })
                            )
                        }
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            if (exercise.ticked) {
                Icon(
                    painter = painterResource(R.drawable.ic_check),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun Menu(name: String, onAddSet: () -> Unit, onRemove: () -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }, modifier = Modifier.size(48.dp)) {
            Icon(
                painter = painterResource(R.drawable.ic_more),
                contentDescription = stringResource(R.string.past_options, name),
                tint = TextSecondary
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.add_set)) },
                onClick = {
                    open = false
                    onAddSet()
                }
            )
            DropdownMenuItem(
                text = {
                    Text(stringResource(R.string.past_remove_exercise), color = Destructive)
                },
                onClick = {
                    open = false
                    onRemove()
                }
            )
        }
    }
}

@Composable
private fun Tile(
    exercise: DraftExercise,
    index: Int,
    set: DraftSet,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val unit = LocalWeightUnit.current
    val weight =
        tileWeight(
            set.weightGrams,
            exercise.sharePercent,
            unit,
            ResourceTileWords(LocalResources.current)
        )
    val reps = pluralStringResource(R.plurals.lift_reps, set.reps, set.reps)
    val label =
        stringResource(R.string.past_tile_label, exercise.name, index + 1, weight, set.reps)
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier = modifier
            .heightIn(min = 54.dp)
            .then(
                // A weight still to fill in has an edge and no fill.
                if (set.weightGrams == null) {
                    Modifier.border(1.5.dp, FieldOutline, shape)
                } else {
                    Modifier.background(Control, shape)
                }
            )
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label }
            .padding(horizontal = 4.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = weight,
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = 16.sp,
                lineHeight = 21.sp
            ),
            textAlign = TextAlign.Center,
            modifier = Modifier.clearAndSetSemantics {}
        )
        Text(
            text = reps,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.clearAndSetSemantics {}
        )
    }
}

private class ResourceTileWords(private val resources: Resources) : TileWords {
    override fun weighted(weight: String, unit: WeightUnit) =
        resources.getString(amountString(unit), weight)

    override fun body() = resources.getString(R.string.body)

    override fun bodyAdded(weight: String) = resources.getString(R.string.body_added, weight)

    override fun blank() = resources.getString(R.string.blank_value)
}

@Composable
private fun BodyWeightRow(grams: Long?, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(R.string.past_body_weight),
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary
        )
        Text(
            text = grams?.let { weightWithUnit(it) } ?: stringResource(R.string.not_set),
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold)
        )
    }
}

@Composable
private fun AddExerciseRow(onClick: () -> Unit) {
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
            text = stringResource(R.string.past_add_exercise),
            style = MaterialTheme.typography.titleMedium
        )
    }
}

@Composable
private fun SaveBar(left: SaveState, saving: Boolean, failed: Boolean, onSave: () -> Unit) {
    HorizontalDivider(color = Control)
    Column(
        modifier = Modifier.padding(start = 20.dp, top = 12.dp, end = 20.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (failed) SaveFailed()
        Button(
            onClick = onSave,
            enabled = left == SaveState.Ready && !saving,
            colors = ButtonDefaults.buttonColors(
                disabledContainerColor = Control,
                disabledContentColor = TextSecondary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
        ) {
            Text(saveText(left))
        }
    }
}

@Composable
private fun saveText(left: SaveState): String = when (left) {
    SaveState.NoExercises -> stringResource(R.string.past_exercise_first)

    is SaveState.BlankWeights ->
        pluralStringResource(R.plurals.past_fill_weights, left.count, left.count)

    SaveState.BodyWeightNeeded -> stringResource(R.string.past_body_weight_needed)

    is SaveState.TickAll -> stringResource(R.string.past_tick_all, left.count)

    is SaveState.TickMore ->
        pluralStringResource(R.plurals.past_tick_more, left.count, left.count)

    SaveState.Ready -> stringResource(R.string.past_save)
}

@Composable
private fun Panel(edit: SetEdit, viewModel: FillInViewModel) {
    SetPanel(
        correction = edit.correction,
        onDismiss = viewModel::closePanel,
        onLighter = viewModel::lighter,
        onHeavier = viewModel::heavier,
        onFewerReps = viewModel::fewerReps,
        onMoreReps = viewModel::moreReps,
        onType = viewModel::typed,
        onSave = viewModel::done,
        onRemove = if (edit.index == null) null else viewModel::removeSet,
        exerciseName = edit.name,
        saveLabel = R.string.past_done,
        canSave = edit.canDone
    )
}

@Composable
private fun BodyWeightPanel(edit: BodyWeightEdit, viewModel: FillInViewModel) {
    val unit = LocalWeightUnit.current
    val grams = edit.grams
    AppSheet(
        title = stringResource(R.string.past_body_weight),
        onDismiss = viewModel::closeBodyWeight
    ) {
        // The sheet is its own window, so it has its own focus.
        val focus = LocalFocusManager.current

        PerUnit(unit) {
            NumberRow(
                label = stringResource(dayBodyWeightLabel(unit)),
                value = grams?.let { formatWeight(it, unit) }.orEmpty(),
                keyboard = KeyboardType.Decimal,
                fewerLabel = stringResource(R.string.less_weight),
                moreLabel = stringResource(R.string.more_weight),
                canLower = lighterBody(grams, unit) != grams,
                canRaise = heavierBody(grams, unit) != grams,
                onFewer = focus.tap { viewModel.lighterBodyWeight(unit) },
                onMore = focus.tap { viewModel.heavierBodyWeight(unit) },
                onStart = {},
                onType = { viewModel.typedBodyWeight(it, unit) },
                onCommit = {}
            )
        }
        Button(
            onClick = focus.tap(viewModel::doneBodyWeight),
            enabled = edit.canDone,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
        ) {
            Text(stringResource(R.string.past_done))
        }
    }
}
