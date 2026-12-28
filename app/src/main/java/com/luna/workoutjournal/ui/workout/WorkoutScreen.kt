package com.luna.workoutjournal.ui.workout

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.luna.workoutjournal.R
import com.luna.workoutjournal.domain.PreFill
import com.luna.workoutjournal.domain.Weight
import com.luna.workoutjournal.domain.WeightBox
import com.luna.workoutjournal.domain.WeightUnit
import com.luna.workoutjournal.domain.WorkoutSet
import com.luna.workoutjournal.domain.formatWeight
import com.luna.workoutjournal.domain.inBox
import com.luna.workoutjournal.domain.isMixed
import com.luna.workoutjournal.domain.other
import com.luna.workoutjournal.ui.components.BackButton
import com.luna.workoutjournal.ui.components.Caption
import com.luna.workoutjournal.ui.components.LoadFailed
import com.luna.workoutjournal.ui.components.LoadLine
import com.luna.workoutjournal.ui.components.LocalWeightUnit
import com.luna.workoutjournal.ui.components.MenuAction
import com.luna.workoutjournal.ui.components.NoteDialogHost
import com.luna.workoutjournal.ui.components.NoteText
import com.luna.workoutjournal.ui.components.NumberField
import com.luna.workoutjournal.ui.components.OverflowMenu
import com.luna.workoutjournal.ui.components.PerSideRow
import com.luna.workoutjournal.ui.components.PerUnit
import com.luna.workoutjournal.ui.components.SaveFailed
import com.luna.workoutjournal.ui.components.StepButton
import com.luna.workoutjournal.ui.components.SwitchRow
import com.luna.workoutjournal.ui.components.addUnitLabel
import com.luna.workoutjournal.ui.components.addedWeightLabel
import com.luna.workoutjournal.ui.components.hintSide
import com.luna.workoutjournal.ui.components.lessUnitLabel
import com.luna.workoutjournal.ui.components.markedWeight
import com.luna.workoutjournal.ui.components.moreUnitLabel
import com.luna.workoutjournal.ui.components.perSideLabel
import com.luna.workoutjournal.ui.components.readsMixed
import com.luna.workoutjournal.ui.components.tap
import com.luna.workoutjournal.ui.components.unitLabel
import com.luna.workoutjournal.ui.components.weightWithUnit
import com.luna.workoutjournal.ui.components.withUnit
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** Exercise buttons that fit across the screen; more scroll sideways. */
private const val TABS_ACROSS = 5

private val AddWidth = 48.dp

/** A workout in progress. [active] while it is the screen on top, for Back. */
@Composable
fun WorkoutScreen(
    workoutId: String,
    active: Boolean,
    onClose: () -> Unit,
    /** Instead of [onClose] once the workout is finished. */
    onFinished: () -> Unit,
    onAddExercise: () -> Unit,
    onSwap: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: WorkoutViewModel = koinViewModel { parametersOf(workoutId) }
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val focus = LocalFocusManager.current

    LaunchedEffect(state.close) {
        if (state.close) {
            focus.clearFocus()
            viewModel.closed()
            if (state.showResult) onFinished() else onClose()
        }
    }
    LaunchedEffect(active) {
        if (active) viewModel.shownAgain()
    }
    AskToNotify(resting = state.restLeft != null, onAllowed = viewModel::notificationsAllowed)
    BackHandler(enabled = active, onBack = viewModel::leave)
    // Back from another app, hours may have gone by.
    LifecycleStartEffect(viewModel) {
        viewModel.checkStale()
        onStopOrDispose {}
    }

    val page = state.page
    // A page that can no longer be re-read would not show what is logged on it.
    if (page == null || state.loadFailed) {
        if (state.loadFailed) {
            NothingRead(viewModel::leave, viewModel::retry, modifier)
        }
        return
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(start = 20.dp, top = 4.dp, end = 20.dp, bottom = 16.dp)
    ) {
        TopBar(
            page.playlistName,
            onLeave = focus.tap(viewModel::leave),
            onFinish = focus.tap(viewModel::finishTapped)
        )
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
        ) {
            VolumeHeader(page.volumeGrams, page.volume, Modifier.padding(top = 12.dp))
            ExerciseTabs(
                tabs = page.tabs,
                onSelect = { id -> focus.tap { viewModel.select(id) }() },
                onAdd = focus.tap(onAddExercise),
                modifier = Modifier.padding(top = 18.dp)
            )
            ExerciseTitle(
                exercise = page.exercise,
                onChangeBodyWeight = focus.tap(viewModel::askBodyWeight),
                onSwap = focus.tap { onSwap(page.exercise.id) },
                onRemove = focus.tap(viewModel::removeExercise),
                onDiscard = focus.tap(viewModel::askDiscard),
                onNote = focus.tap(viewModel::editNote),
                modifier = Modifier.padding(top = 22.dp, bottom = 12.dp)
            )
            page.exercise.warmUps.forEach { set ->
                WarmUpLine(
                    set,
                    page.exercise.unit,
                    onCorrect = focus.tap { viewModel.openCorrection(set.id) }
                )
            }
            page.exercise.rows.forEach { row ->
                SetLine(
                    row = row,
                    unit = page.exercise.unit,
                    onCorrect = focus.tap { row.today?.let { viewModel.openCorrection(it.id) } }
                )
            }
            if (page.exercise.canAddSet) {
                UnderlinedButton(
                    stringResource(R.string.add_set),
                    focus.tap(viewModel::addSet),
                    Modifier.offset(x = (-12).dp)
                )
            }
            val button = page.exercise.button
            if (button is MainButton.Log || button == MainButton.AddBodyWeight) {
                // Each exercise gets its own fields, so one can't type into another.
                key(page.exercise.id) {
                    Dials(page.exercise, viewModel, focus::tap, Modifier.padding(top = 18.dp))
                    page.exercise.heavierFrom?.let { from ->
                        val unit = page.exercise.unit ?: LocalWeightUnit.current
                        val main = WeightBox(unit, unit, page.exercise.barGrams)
                        HeavierLine(
                            from = from,
                            main = main,
                            bodyWeight = page.exercise.countsBodyWeight,
                            onClick = focus.tap { viewModel.goHeavier(main) }
                        )
                    }
                }
            }
        }
        if (state.saveFailed) SaveFailed(Modifier.padding(top = 8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp)
                .heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            state.restLeft?.let {
                Text(
                    text = stringResource(R.string.rest_left, formatRest(it)),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                UnderlinedButton(R.string.skip_rest, focus.tap(viewModel::skipRest))
            }
            Spacer(Modifier.weight(1f))
            if (page.canUndo) UnderlinedButton(R.string.undo_last_set, focus.tap(viewModel::undo))
        }
        if (page.exercise.button is MainButton.Log) {
            SwitchRow(
                label = stringResource(R.string.warm_up),
                on = page.exercise.warmUp,
                onChange = { on -> focus.tap { viewModel.setWarmUp(on) }() }
            )
        }
        MainAction(
            button = page.exercise.button,
            onLog = focus.tap(viewModel::log),
            onBodyWeight = focus.tap(viewModel::askBodyWeight),
            onNext = { id -> focus.tap { viewModel.nextTapped(id) }() },
            onFinish = focus.tap(viewModel::finishTapped)
        )
    }

    state.question?.let { WorkoutDialog(it, viewModel) }
    NoteDialogHost(state.note, viewModel.notes)
    state.bar?.let { BarSheet(it, viewModel::changeBar, viewModel::closeBar) }
    state.bodyWeight?.let {
        BodyWeightDialog(
            it,
            LocalWeightUnit.current,
            viewModel::saveBodyWeight,
            viewModel::cancelBodyWeight
        )
    }
    state.correction?.let {
        SetPanel(
            correction = it,
            onDismiss = viewModel::closeCorrection,
            onChange = viewModel::adjust,
            onSave = viewModel::saveCorrection
        )
    }
}

/** A workout that couldn't be read at all, with the way out. */
@Composable
private fun NothingRead(onBack: () -> Unit, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(start = 20.dp, top = 10.dp, end = 20.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        BackButton(onBack, Modifier.offset(x = (-12).dp))
        LoadFailed(onRetry)
    }
}

/**
 * Asks to allow notifications once a rest is running, so it can be announced off
 * screen. Not again after a refusal. Before Android 13 there is nothing to ask.
 */
@Composable
private fun AskToNotify(resting: Boolean, onAllowed: () -> Unit) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val activity = LocalActivity.current ?: return
    val request = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { allowed -> if (allowed) onAllowed() }
    LaunchedEffect(resting) {
        val permission = Manifest.permission.POST_NOTIFICATIONS
        if (resting &&
            activity.checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED &&
            !activity.shouldShowRequestPermissionRationale(permission)
        ) {
            request.launch(permission)
        }
    }
}

@Composable
private fun TopBar(title: String, onLeave: () -> Unit, onFinish: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
    ) {
        IconButton(
            onClick = onLeave,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .offset(x = (-12).dp)
                .size(48.dp)
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_down),
                contentDescription = stringResource(R.string.leave_workout)
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 64.dp)
        )
        UnderlinedButton(
            R.string.finish,
            onFinish,
            Modifier
                .align(Alignment.CenterEnd)
                .offset(x = 12.dp)
        )
    }
}

@Composable
private fun UnderlinedButton(label: Int, onClick: () -> Unit, modifier: Modifier = Modifier) =
    UnderlinedButton(stringResource(label), onClick, modifier)

@Composable
private fun UnderlinedButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    TextButton(onClick = onClick, modifier = modifier.heightIn(min = 48.dp)) {
        Text(text = label, textDecoration = TextDecoration.Underline)
    }
}

/** Offers the weight above [from], after a time when every set was done. */
@Composable
private fun HeavierLine(from: Weight, main: WeightBox, bodyWeight: Boolean, onClick: () -> Unit) {
    val unit = main.unit
    val next = weightAbove(from, main)
    val total = withUnit(markedWeight(next, unit), unit)
    val text = stringResource(
        if (bodyWeight) R.string.heavier_hint_body else R.string.heavier_hint,
        hintSide(next, main.barGrams, unit)
            ?.let { stringResource(R.string.heavier_per_side, total, it) }
            ?: total
    )
    UnderlinedButton(
        text,
        onClick,
        Modifier
            .offset(x = (-12).dp)
            .readsMixed(text)
    )
}

/**
 * One numbered button for each exercise, ticked once its planned sets are done,
 * then one that adds exercises.
 */
@Composable
private fun ExerciseTabs(
    tabs: List<ExerciseTab>,
    onSelect: (String) -> Unit,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier
) {
    val gap = 6.dp
    val scroll = rememberScrollState()
    BoxWithConstraints(modifier.fillMaxWidth()) {
        // Room is left for the add button, down to the smallest button that is easy to tap.
        val width = ((maxWidth - AddWidth - gap * TABS_ACROSS) / TABS_ACROSS).coerceAtLeast(48.dp)
        val selected = tabs.indexOfFirst { it.selected }
        val step = with(LocalDensity.current) { (width + gap).roundToPx() }
        // Keeps the shown exercise's button in view, with the one before it.
        LaunchedEffect(selected) { scroll.animateScrollTo((selected - 1).coerceAtLeast(0) * step) }
        Row(
            modifier = Modifier.horizontalScroll(scroll),
            horizontalArrangement = Arrangement.spacedBy(gap)
        ) {
            tabs.forEachIndexed { index, tab ->
                Tab(index + 1, tab, { onSelect(tab.exerciseId) }, Modifier.width(width))
            }
            IconButton(onClick = onAdd, modifier = Modifier.size(AddWidth)) {
                Icon(
                    painter = painterResource(R.drawable.ic_add),
                    contentDescription = stringResource(R.string.add_exercise)
                )
            }
        }
    }
}

@Composable
private fun Tab(number: Int, tab: ExerciseTab, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val content = if (tab.selected) scheme.onPrimary else scheme.onSurfaceVariant
    val label = pluralStringResource(
        R.plurals.exercise_tab,
        tab.plannedSets,
        tab.name,
        tab.loggedSets,
        tab.plannedSets
    )
    Box(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (tab.selected) scheme.primary else scheme.surfaceContainer)
            .selectable(selected = tab.selected, role = Role.Tab, onClick = onClick)
            .clearAndSetSemantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) {
        if (tab.done) {
            Icon(
                painter = painterResource(R.drawable.ic_check),
                contentDescription = null,
                tint = content,
                modifier = Modifier.size(20.dp)
            )
        } else {
            Text(
                text = number.toString(),
                style = MaterialTheme.typography.labelLarge,
                color = content
            )
        }
    }
}

@Composable
private fun ExerciseTitle(
    exercise: ShownExercise,
    onChangeBodyWeight: () -> Unit,
    onSwap: () -> Unit,
    onRemove: () -> Unit,
    onDiscard: () -> Unit,
    onNote: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = exercise.name,
                style = MaterialTheme.typography.headlineLarge,
                modifier = Modifier.semantics { heading() }
            )
            val bodyWeight = exercise.bodyWeightGrams
            val change = stringResource(R.string.change_body_weight)
            Text(
                text = bodyWeight
                    ?.let { stringResource(R.string.counts_body_weight, weightWithUnit(it, null)) }
                    ?: stringResource(R.string.exercise_place, exercise.number, exercise.count),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = if (bodyWeight == null) {
                    Modifier
                } else {
                    Modifier
                        .clickable(onClickLabel = change, onClick = onChangeBodyWeight)
                        .heightIn(min = 48.dp)
                        // Close under the name; the spare height is still tappable.
                        .wrapContentHeight(Alignment.Top)
                }
            )
            // Another exercise's note starts cut.
            exercise.note?.let { key(exercise.id) { NoteText(it) } }
        }
        WorkoutMenu(
            noteLabel = if (exercise.note == null) R.string.note_add else R.string.note_edit,
            onNote = onNote,
            onSwap = onSwap.takeIf { exercise.canSwap },
            onRemove = onRemove.takeIf { exercise.canRemove },
            onDiscard = onDiscard
        )
    }
}

@Composable
private fun WorkoutMenu(
    noteLabel: Int,
    onNote: () -> Unit,
    onSwap: (() -> Unit)?,
    onRemove: (() -> Unit)?,
    onDiscard: () -> Unit
) {
    OverflowMenu(
        description = stringResource(R.string.workout_menu),
        // An action that doesn't apply to this exercise has no item.
        actions = listOfNotNull(
            MenuAction(noteLabel, onNote),
            onSwap?.let { MenuAction(R.string.swap_for_today, it) },
            onRemove?.let { MenuAction(R.string.remove_for_today, it) },
            MenuAction(R.string.discard_workout, onDiscard)
        ),
        modifier = Modifier.offset(x = 12.dp)
    )
}

/** A set: last time's result and today's. A logged one can be tapped to correct it. */
@Composable
private fun SetLine(row: SetRow, unit: WeightUnit?, onCorrect: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val color = if (row.today != null || row.isNext) scheme.onSurface else scheme.onSurfaceVariant
    val logged = stringResource(R.string.set_logged)
    val correct = stringResource(R.string.correct_set)
    val tappable = if (row.today == null) {
        Modifier.semantics(mergeDescendants = true) {}
    } else {
        Modifier.clickable(onClickLabel = correct, onClick = onCorrect)
    }
    Column(tappable) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 46.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.set_number, row.number),
                style = MaterialTheme.typography.bodyLarge,
                color = color,
                modifier = Modifier.width(56.dp)
            )
            val last = row.lastTime?.let {
                stringResource(
                    R.string.last_set,
                    setText(it.weight, it.reps, it.sharePercent, unit)
                )
            }.orEmpty()
            Text(
                text = last,
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
                modifier = Modifier
                    .weight(1f)
                    .readsMixed(last)
            )
            val today = row.today
            val done = when {
                today != null -> setText(today.weight, today.reps, today.sharePercent, unit)
                row.isNext -> stringResource(R.string.set_now)
                else -> ""
            }
            Text(
                text = done,
                style = MaterialTheme.typography.titleMedium,
                color = color,
                textAlign = TextAlign.End,
                modifier = Modifier
                    .padding(end = 12.dp)
                    .readsMixed(done)
            )
            Box(Modifier.size(22.dp)) {
                if (today != null) {
                    Icon(
                        painter = painterResource(R.drawable.ic_check),
                        contentDescription = logged
                    )
                }
            }
        }
        HorizontalDivider(color = scheme.outlineVariant)
    }
}

/** A warm-up logged today, which there is no last time to compare with. */
@Composable
private fun WarmUpLine(set: WorkoutSet, unit: WeightUnit?, onCorrect: () -> Unit) {
    val correct = stringResource(R.string.correct_set)
    Column(Modifier.clickable(onClickLabel = correct, onClick = onCorrect)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 46.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.warm_up_number, set.setNumber),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f)
            )
            val text = setText(set.weight, set.reps, set.sharePercent, unit)
            Text(
                text = text,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier
                    .padding(end = 12.dp)
                    .readsMixed(text)
            )
            Icon(
                painter = painterResource(R.drawable.ic_check),
                contentDescription = stringResource(R.string.set_logged),
                modifier = Modifier.size(22.dp)
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/** The next set's weight and reps, with the other unit's box under them. */
@Composable
private fun Dials(
    exercise: ShownExercise,
    viewModel: WorkoutViewModel,
    tap: (() -> Unit) -> () -> Unit,
    modifier: Modifier = Modifier
) {
    val weight = exercise.weight
    val reps = exercise.reps
    val numbers = PreFill(weight, reps)
    val unit = exercise.unit ?: LocalWeightUnit.current
    val bar = exercise.barGrams
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val main = WeightBox(unit, unit, bar)
            WeightDial(exercise, main, viewModel, tap, Modifier.weight(1f))
            Dial(
                label = stringResource(R.string.reps),
                value = reps?.toString().orEmpty(),
                keyboard = KeyboardType.Number,
                fewerLabel = stringResource(R.string.fewer_reps),
                moreLabel = stringResource(R.string.more_reps),
                canLower = reps == null || numbers.withReps(reps - 1) != numbers,
                canRaise = reps == null || numbers.withReps(reps + 1) != numbers,
                onFewer = tap(viewModel::fewerReps),
                onMore = tap(viewModel::moreReps),
                onStart = { viewModel.startTypingReps() },
                viewModel = viewModel,
                modifier = Modifier.weight(1f)
            )
        }
        val other = WeightBox(unit.other, unit, bar)
        val showsOther = exercise.showsOther(unit)
        if (showsOther) WeightDial(exercise, other, viewModel, tap, Modifier.fillMaxWidth())
        PerSideRow(
            barGrams = bar,
            offered = exercise.offersPerSide,
            unit = unit,
            onToggle = { on -> tap { viewModel.setPerSide(on) }() },
            onBar = tap(viewModel::openBar)
        ) {
            if (!showsOther) {
                TextButton(
                    onClick = tap(viewModel::mix),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(addUnitLabel(other.unit)))
                }
            }
        }
        if (bar != null) {
            weight?.let { LoadLine(it, bar, unit) }
        } else if (showsOther && weight?.isMixed(unit) == true) {
            Caption(
                stringResource(
                    R.string.weight_total,
                    withUnit(formatWeight(weight.grams, unit), unit)
                )
            )
        }
    }
}

/** The box of one unit, with its own steps. */
@Composable
private fun WeightDial(
    exercise: ShownExercise,
    box: WeightBox,
    viewModel: WorkoutViewModel,
    tap: (() -> Unit) -> () -> Unit,
    modifier: Modifier = Modifier
) {
    val unit = box.unit
    val numbers = PreFill(exercise.weight)
    PerUnit(unit) {
        Dial(
            label = stringResource(
                when {
                    box.barGrams != null -> perSideLabel(unit)
                    exercise.countsBodyWeight -> addedWeightLabel(unit)
                    else -> unitLabel(unit)
                }
            ),
            value = exercise.weight?.let { formatWeight(it.inBox(box), unit) }.orEmpty(),
            keyboard = KeyboardType.Decimal,
            fewerLabel = stringResource(
                if (box.isMain) R.string.less_weight else lessUnitLabel(unit)
            ),
            moreLabel = stringResource(
                if (box.isMain) R.string.more_weight else moreUnitLabel(unit)
            ),
            canLower = numbers.lighter(box) != numbers,
            canRaise = numbers.heavier(box) != numbers,
            onFewer = tap { viewModel.lighter(box) },
            onMore = tap { viewModel.heavier(box) },
            onStart = { viewModel.startTyping(box) },
            viewModel = viewModel,
            modifier = modifier
        )
    }
}

/** A large number to type, with a button under each side. */
@Composable
private fun Dial(
    label: String,
    value: String,
    keyboard: KeyboardType,
    fewerLabel: String,
    moreLabel: String,
    canLower: Boolean,
    canRaise: Boolean,
    onFewer: () -> Unit,
    onMore: () -> Unit,
    onStart: () -> Unit,
    viewModel: WorkoutViewModel,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(22.dp))
            .padding(start = 10.dp, top = 14.dp, end = 10.dp, bottom = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        NumberField(
            label = label,
            value = value,
            keyboard = keyboard,
            onStart = onStart,
            onType = viewModel::typed,
            onCommit = viewModel::commitTyped,
            textStyle = MaterialTheme.typography.displaySmall,
            background = MaterialTheme.colorScheme.surfaceContainer
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val button = Modifier
                .weight(1f)
                .height(48.dp)
            StepButton(R.drawable.ic_minus, fewerLabel, canLower, onFewer, button)
            StepButton(R.drawable.ic_add, moreLabel, canRaise, onMore, button)
        }
    }
}

@Composable
private fun MainAction(
    button: MainButton,
    onLog: () -> Unit,
    onBodyWeight: () -> Unit,
    onNext: (String) -> Unit,
    onFinish: () -> Unit
) {
    val (text, onClick) = when (button) {
        is MainButton.Log ->
            stringResource(
                if (button.warmUp) R.string.log_warm_up else R.string.log_set,
                button.setNumber
            ) to onLog

        MainButton.AddBodyWeight -> stringResource(R.string.add_body_weight) to onBodyWeight

        is MainButton.Next ->
            stringResource(R.string.next_exercise, button.name) to { onNext(button.exerciseId) }

        MainButton.Finish -> stringResource(R.string.finish_workout) to onFinish
    }
    Button(
        onClick = onClick,
        enabled = button !is MainButton.Log || button.enabled,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
    ) {
        Text(text = text, textAlign = TextAlign.Center)
    }
}
