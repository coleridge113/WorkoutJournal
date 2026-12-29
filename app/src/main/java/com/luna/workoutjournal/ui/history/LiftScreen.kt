package com.luna.workoutjournal.ui.history

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.luna.workoutjournal.R
import com.luna.workoutjournal.domain.LiftHistory
import com.luna.workoutjournal.domain.LiftSession
import com.luna.workoutjournal.domain.WeightUnit
import com.luna.workoutjournal.domain.plotted
import com.luna.workoutjournal.ui.components.BackButton
import com.luna.workoutjournal.ui.components.LoadFailed
import com.luna.workoutjournal.ui.components.orApp
import com.luna.workoutjournal.ui.components.readsMixed
import com.luna.workoutjournal.ui.components.setsHeading
import com.luna.workoutjournal.ui.components.spokenWeight
import com.luna.workoutjournal.ui.components.workoutDate
import com.luna.workoutjournal.ui.theme.Control
import java.time.LocalDate
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** How many weights and sessions show until the rest are asked for. */
private const val FIRST_SHOWN = 5

private val EDGE = 20.dp

/** One exercise over time. It closes itself, once [onTop], if no session is left. */
@Composable
fun LiftScreen(
    exerciseId: String,
    onTop: Boolean,
    onBack: () -> Unit,
    onOpenWorkout: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: LiftViewModel = koinViewModel { parametersOf(exerciseId) }
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(state.gone, onTop) {
        if (state.gone && onTop) onBack()
    }

    val lift = state.lift.takeUnless { state.failed }
    val today = state.today
    val page = modifier
        .fillMaxSize()
        .windowInsetsPadding(WindowInsets.safeDrawing)
    if (lift == null || today == null) {
        Column(
            page.padding(start = EDGE, top = 10.dp, end = EDGE),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Back(onBack)
            if (state.failed) LoadFailed(viewModel::retry)
        }
    } else {
        Lift(lift, today, onBack, onOpenWorkout, page)
    }
}

/** The arrow lines up with the text below. */
@Composable
private fun Back(onBack: () -> Unit) {
    BackButton(onBack, Modifier.offset(x = (-12).dp))
}

/** Made once a lift is loaded, so what it remembers is restored onto a full list. */
@Composable
private fun Lift(
    lift: LiftHistory,
    today: LocalDate,
    onBack: () -> Unit,
    onOpenWorkout: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val list = rememberLazyListState()
    var allWeights by rememberSaveable { mutableStateOf(false) }
    var allSessions by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    val unit = lift.unit.orApp()
    val words = liftWords()

    LazyColumn(
        // A tap the chart and the buttons leave alone clears the chart's selection.
        modifier = modifier.pointerInput(Unit) { detectTapGestures { selected = null } },
        state = list,
        contentPadding = PaddingValues(start = EDGE, top = 10.dp, end = EDGE, bottom = EDGE)
    ) {
        item(key = "back") { Back(onBack) }
        item(key = "figures") { Figures(lift, today, unit, words) }
        item(key = "progress") {
            Progress(lift, today, unit, words, selected, onSelect = { selected = it })
        }
        if (!lift.countsReps) {
            bestReps(lift, unit, words, allWeights) { allWeights = true }
        }
        sessions(lift, today, unit, words, allSessions, onOpenWorkout) { allSessions = true }
    }
}

/** The name, how long it has been done, and the best set with its estimate. */
@Composable
private fun Figures(lift: LiftHistory, today: LocalDate, unit: WeightUnit, words: LiftWords) {
    Column {
        Name(lift.name, Modifier.padding(top = 16.dp))
        Text(
            text = sessionCountText(lift, today, words),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp)
        )
        Figure(
            label = stringResource(R.string.lift_best_set),
            below = workoutDate(lift.best.session.date, today),
            value = bestSetText(lift, unit, words),
            under = partsText(lift.best.set.weight, unit, words),
            modifier = Modifier
                .padding(top = 14.dp)
                .heightIn(min = 56.dp)
        )
        estimateText(lift, unit, words)?.let {
            Figure(
                label = stringResource(R.string.lift_estimate),
                value = it,
                modifier = Modifier.heightIn(min = 48.dp)
            )
        }
    }
}

/** A name over two lines at the page title's size is set smaller, and never cut. */
@Composable
private fun Name(name: String, modifier: Modifier = Modifier) {
    val large = MaterialTheme.typography.headlineLarge
    val small = MaterialTheme.typography.headlineSmall
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val width = constraints.maxWidth
        val long = remember(name, width, large) {
            measurer.measure(name, large, constraints = Constraints(maxWidth = width))
                .lineCount > 2
        }
        Text(
            text = name,
            style = if (long) small else large,
            modifier = Modifier.semantics { heading() }
        )
    }
}

/** The parts of a mixed weight, small and grey. */
@Composable
private fun Parts(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.readsMixed(text)
    )
}

/** A label and its figure, read as one. The label wraps before the figure does. */
@Composable
private fun Figure(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    below: String? = null,
    under: String? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(text = label, style = MaterialTheme.typography.bodyLarge)
            below?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.readsMixed(value)
            )
            under?.let { Parts(it) }
        }
    }
}

/** The line and space that start a section. */
@Composable
private fun SectionStart() {
    HorizontalDivider(
        color = Control,
        modifier = Modifier.padding(top = 16.dp, bottom = 14.dp)
    )
}

@Composable
private fun SectionTitle(title: String, modifier: Modifier = Modifier) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        modifier = modifier.semantics { heading() }
    )
}

/** How it has changed. With one session there is nothing to draw yet. */
@Composable
private fun Progress(
    lift: LiftHistory,
    today: LocalDate,
    unit: WeightUnit,
    words: LiftWords,
    selectedId: String?,
    onSelect: (String) -> Unit
) {
    val change = changeText(lift, unit, today, words)
    Column {
        SectionStart()
        SectionTitle(change ?: stringResource(R.string.lift_progress))
        if (lift.compared.size < 2) {
            ChartNote(stringResource(chartStartsNote(lift)), picked = false)
        } else {
            val plotted = remember(lift) { plotted(lift) }
            // Null once the selected session is gone.
            val selected =
                plotted.points.indexOfFirst { it.session.workoutId == selectedId }
                    .takeIf { it >= 0 }
            val shown = plotted.points[selected ?: plotted.points.lastIndex].session
            val point = pointText(lift, shown, unit, today, words)
            val parts = pointPartsText(lift, shown, unit, words)
            ChartNote(
                text = if (selected == null) {
                    stringResource(chartCaption(lift, plotted.grouping))
                } else {
                    point
                },
                picked = selected != null
            )
            // Held open while nothing is picked, so the chart doesn't move.
            if (remember(lift, unit) { hasMixed(lift, unit) }) {
                // An empty text is a little shorter than a written one.
                Parts(parts.takeIf { selected != null } ?: " ")
            }
            LiftChart(
                history = lift,
                plotted = plotted,
                unit = unit,
                selected = selected,
                onSelect = { onSelect(plotted.points[it].session.workoutId) },
                label = chartLabel(lift, unit, today, words),
                stateText = spokenWeight(listOfNotNull(point, parts).joinToString(", ")),
                modifier = Modifier.padding(top = 12.dp)
            )
        }
    }
}

/** The line under the heading, white when it reads a picked point. */
@Composable
private fun ChartNote(text: String, picked: Boolean) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = if (picked) {
            MaterialTheme.colorScheme.onSurface
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        modifier = Modifier
            .padding(top = 2.dp)
            .readsMixed(text)
    )
}

private fun LazyListScope.bestReps(
    lift: LiftHistory,
    unit: WeightUnit,
    words: LiftWords,
    all: Boolean,
    onShowAll: () -> Unit
) {
    val rows = lift.bestReps(unit)
    item(key = "best reps") {
        Column {
            SectionStart()
            SectionTitle(
                stringResource(R.string.lift_best_reps),
                Modifier.padding(bottom = 4.dp)
            )
        }
    }
    items(if (all) rows else rows.take(FIRST_SHOWN), key = { "${it.amount} ${it.onBody}" }) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .semantics(mergeDescendants = true) {},
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = repsWeightText(it, unit, words),
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = MaterialTheme.typography.titleMedium.fontSize,
                        lineHeight = MaterialTheme.typography.titleMedium.lineHeight
                    )
                )
                partsText(it.weight, unit, words)?.let { parts -> Parts(parts) }
            }
            Text(text = words.reps(it.reps), style = MaterialTheme.typography.titleMedium)
        }
    }
    if (!all && rows.size > FIRST_SHOWN) {
        item(key = "all weights") {
            ShowAll(stringResource(R.string.lift_show_weights, rows.size), onShowAll)
        }
    }
}

private fun LazyListScope.sessions(
    lift: LiftHistory,
    today: LocalDate,
    unit: WeightUnit,
    words: LiftWords,
    all: Boolean,
    onOpen: (String) -> Unit,
    onShowAll: () -> Unit
) {
    val newestFirst = lift.sessions.asReversed()
    item(key = "sessions") {
        Column {
            SectionStart()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                SectionTitle(
                    stringResource(R.string.lift_sessions),
                    Modifier
                        .weight(1f)
                        .alignByBaseline()
                )
                if (!lift.countsReps) {
                    Text(
                        text = stringResource(setsHeading(unit)),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.alignByBaseline()
                    )
                }
            }
        }
    }
    items(
        if (all) newestFirst else newestFirst.take(FIRST_SHOWN),
        key = { it.workoutId }
    ) {
        SessionRow(it, today, unit, words, onClick = { onOpen(it.workoutId) })
    }
    if (!all && newestFirst.size > FIRST_SHOWN) {
        item(key = "all sessions") {
            ShowAll(stringResource(R.string.lift_show_sessions, newestFirst.size), onShowAll)
        }
    }
}

/** One session, a button read out as one sentence. */
@Composable
private fun SessionRow(
    session: LiftSession,
    today: LocalDate,
    unit: WeightUnit,
    words: LiftWords,
    onClick: () -> Unit
) {
    val date = workoutDate(session.date, today)
    val sets = sessionSetsText(session, unit, words)
    val parts = sessionPartsTexts(session, unit, words)
    val spokenParts = parts.map { spokenWeight(it) }
    val spoken = (listOf(date, session.playlistName, spokenWeight(sets)) + spokenParts)
        .joinToString(", ")

    // The click is set outside, so the one sentence doesn't swallow it.
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(
                onClickLabel = stringResource(R.string.open_workout),
                role = Role.Button,
                onClick = onClick
            )
            .clearAndSetSemantics { contentDescription = spoken }
            .padding(vertical = 11.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(
                text = date,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Text(
                text = session.playlistName,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1f)
            )
        }
        Text(text = sets, style = MaterialTheme.typography.titleMedium)
        parts.forEach { Parts(it) }
    }
}

/** Opens the rest of a list in place. */
@Composable
private fun ShowAll(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(text = label, style = MaterialTheme.typography.labelLarge)
    }
}
