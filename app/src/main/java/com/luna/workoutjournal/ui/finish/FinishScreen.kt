package com.luna.workoutjournal.ui.finish

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.luna.workoutjournal.R
import com.luna.workoutjournal.domain.ExerciseChange
import com.luna.workoutjournal.domain.ResultLine
import com.luna.workoutjournal.domain.WeightUnit
import com.luna.workoutjournal.domain.amountText
import com.luna.workoutjournal.domain.volumeDifference
import com.luna.workoutjournal.domain.volumeText
import com.luna.workoutjournal.domain.wholeText
import com.luna.workoutjournal.ui.components.LocalWeightUnit
import com.luna.workoutjournal.ui.components.MonthHeatmap
import com.luna.workoutjournal.ui.components.NoteDialogHost
import com.luna.workoutjournal.ui.components.NoteSection
import com.luna.workoutjournal.ui.components.WarmUp
import com.luna.workoutjournal.ui.components.orApp
import com.luna.workoutjournal.ui.components.unitLabel
import com.luna.workoutjournal.ui.components.weekdayAndDate
import com.luna.workoutjournal.ui.components.withUnit
import com.luna.workoutjournal.ui.theme.HeatColors
import com.luna.workoutjournal.ui.theme.totalStyle
import kotlin.math.abs
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** What a finished workout came to. [onDone] leaves it. */
@Composable
fun FinishScreen(
    workoutId: String,
    onDone: () -> Unit,
    viewModel: FinishViewModel = koinViewModel { parametersOf(workoutId) }
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    if (state == FinishUiState.Gone) LaunchedEffect(Unit) { onDone() }
    FinishContent(state, onDone, viewModel::editNote)
    NoteDialogHost((state as? FinishUiState.Page)?.noteForm, viewModel.notes)
}

/** The page scrolls; the next playlist and Done stay at the bottom. */
@Composable
private fun FinishContent(state: FinishUiState, onDone: () -> Unit, onEditNote: () -> Unit) {
    if (state == FinishUiState.Loading || state == FinishUiState.Gone) return
    Column(
        Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(start = 20.dp, top = 16.dp, end = 20.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            if (state is FinishUiState.Page) {
                Total(state)
                MonthHeatmap(
                    grid = state.month,
                    outlined = state.date,
                    warmUp = WarmUp(state.levelBefore).takeIf { state.warmsUp }
                )
                NoteSection(state.note, onEditNote)
                state.sinceLast?.let { Changes(state.playlistName, state.volumeGrams, it) }
            } else {
                Text(
                    text = stringResource(R.string.result_failed),
                    style = MaterialTheme.typography.bodyLarge
                )
            }
        }
        (state as? FinishUiState.Page)?.nextPlaylistName?.let {
            Text(
                text = stringResource(R.string.next_in_rotation, it),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
        Button(
            onClick = onDone,
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
        ) {
            Text(stringResource(R.string.done), style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun Total(page: FinishUiState.Page) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = stringResource(
                R.string.finish_heading,
                page.playlistName,
                weekdayAndDate.format(page.date)
            ),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        val unit = LocalWeightUnit.current
        val label = stringResource(unitLabel(unit))
        BasicText(
            text = buildAnnotatedString {
                append(volumeText(page.volumeGrams, unit))
                withStyle(SpanStyle(fontSize = 26.sp, letterSpacing = 0.sp)) {
                    append(" $label")
                }
            },
            style = totalStyle(size = 72, letterSpacing = -0.04f)
                .copy(color = MaterialTheme.colorScheme.onSurface),
            modifier = Modifier
                .fillMaxWidth()
                .semantics { heading() },
            maxLines = 1,
            // Smaller for a long total, so it stays on one line.
            autoSize = TextAutoSize.StepBased(minFontSize = 40.sp, maxFontSize = 72.sp)
        )
        Text(
            text = lineText(page.line, page.playlistName),
            style = MaterialTheme.typography.titleMedium,
            color = if (page.line == ResultLine.NewBest) {
                HeatColors.newBest
            } else {
                MaterialTheme.colorScheme.onSurface
            }
        )
    }
}

@Composable
private fun lineText(line: ResultLine, playlistName: String): String = when (line) {
    ResultLine.NewBest -> stringResource(R.string.line_new_best, playlistName)
    is ResultLine.NeedsMore -> stringResource(R.string.goal_needs_more, line.finished)
    ResultLine.NextTime -> stringResource(R.string.line_next_time, playlistName)
    ResultLine.MatchesBest -> stringResource(R.string.goal_matches_best)
    is ResultLine.AboveUsual -> stringResource(R.string.line_above_usual, line.percent)
    is ResultLine.BelowUsual -> stringResource(R.string.line_below_usual, line.percent)
    ResultLine.SameAsUsual -> stringResource(R.string.line_same_as_usual)
}

@Composable
private fun Changes(playlistName: String, volumeGrams: Long, sinceLast: SinceLast) {
    val unit = LocalWeightUnit.current
    Column {
        Text(
            text = stringResource(R.string.since_last, playlistName),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier
                .padding(bottom = 6.dp)
                .semantics { heading() }
        )
        val total = volumeDifference(volumeGrams, sinceLast.previousVolumeGrams, unit)
        ChangeLine(
            name = stringResource(R.string.total_volume),
            value = if (total == 0L) {
                stringResource(R.string.same)
            } else {
                stringResource(
                    R.string.change_amount,
                    sign(total),
                    withUnit(wholeText(abs(total)), null)
                )
            }
        )
        sinceLast.changes(unit).forEach {
            HorizontalDivider()
            ChangeLine(it.name, changeText(it.change, it.unit))
        }
    }
}

@Composable
private fun ChangeLine(name: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Text(value, style = MaterialTheme.typography.titleMedium)
    }
}

// A true minus sign, as wide as the plus.
private fun sign(change: Long) = if (change < 0) "−" else "+"

@Composable
private fun changeText(change: ExerciseChange, unit: WeightUnit?): String = when (change) {
    is ExerciseChange.Weight -> stringResource(
        R.string.change_amount,
        sign(change.amount),
        withUnit(amountText(abs(change.amount), unit.orApp()), unit)
    )

    is ExerciseChange.Reps -> pluralStringResource(
        R.plurals.change_reps,
        abs(change.count),
        sign(change.count.toLong()),
        abs(change.count)
    )
}
