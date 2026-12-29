package com.luna.workoutjournal.ui.home

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.luna.workoutjournal.R
import com.luna.workoutjournal.domain.volumeText
import com.luna.workoutjournal.ui.components.ColorKey
import com.luna.workoutjournal.ui.components.LoadFailed
import com.luna.workoutjournal.ui.components.LocalWeightUnit
import com.luna.workoutjournal.ui.components.MonthHeatmap
import com.luna.workoutjournal.ui.components.SaveFailed
import com.luna.workoutjournal.ui.components.ScreenColumn
import com.luna.workoutjournal.ui.components.ScreenTitle
import com.luna.workoutjournal.ui.components.WeekdayLetters
import com.luna.workoutjournal.ui.components.liftedIn
import com.luna.workoutjournal.ui.components.monthCaption
import com.luna.workoutjournal.ui.playlists.FirstPlaylist
import com.luna.workoutjournal.ui.playlists.PlaylistCreation
import com.luna.workoutjournal.ui.theme.totalStyle
import com.luna.workoutjournal.ui.workout.StartWorkoutHost
import java.time.LocalDate
import kotlinx.coroutines.delay
import org.koin.compose.viewmodel.koinViewModel

private const val RETRY_BLANK_MILLIS = 300L

@Composable
fun HomeScreen(
    onShowPlaylists: () -> Unit,
    onChangePlaylist: () -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onOpenWorkout: (String) -> Unit,
    onOpenPastWorkout: (String) -> Unit,
    onAddWorkout: (LocalDate) -> Unit,
    onEditRotation: () -> Unit,
    onOpenSettings: () -> Unit,
    /** Home is the page on top, not under another or on a hidden tab. */
    active: Boolean,
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = koinViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // Also after a page closed so fast that Home never went off screen.
    LaunchedEffect(active) { if (active) viewModel.onTop() }
    val activity = LocalActivity.current
    DisposableEffect(viewModel) {
        // Turning the phone builds the screen again without leaving it.
        onDispose { if (activity?.isChangingConfigurations != true) viewModel.left() }
    }
    val openPast = { id: String ->
        viewModel.openingWorkout()
        onOpenPastWorkout(id)
    }
    // As for a workout opened from here, so the day is still selected on coming back.
    val add = { date: LocalDate ->
        viewModel.openingWorkout()
        onAddWorkout(date)
    }

    ScreenColumn(modifier, spacing = 20.dp) {
        // With no total to head the page: someone new, or a month that can't load.
        if ((state.month == null && state.bottom == BottomSection.Offer) ||
            state.month is MonthSection.Failed
        ) {
            ScreenTitle(stringResource(R.string.tab_home)) { SettingsButton(onOpenSettings) }
        }
        when (val month = state.month) {
            is MonthSection.Failed -> {
                // The way to another month, as there is no total to hold the arrows.
                if (month.canGoBack || month.canGoForward) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        // Which month it is that couldn't be read.
                        Text(
                            text = monthCaption(month.month, month.today),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        MonthArrows(
                            canGoBack = month.canGoBack,
                            canGoForward = month.canGoForward,
                            onEarlier = viewModel::earlierMonth,
                            onLater = viewModel::laterMonth,
                            modifier = Modifier.offset(x = 12.dp)
                        )
                    }
                }
                Retry(viewModel::retry)
            }

            is MonthSection.Shown ->
                Month(month.month, viewModel, openPast, add, onOpenSettings)

            MonthSection.Loading, null -> Unit
        }
        when (val bottom = state.bottom) {
            BottomSection.Offer -> FirstPlaylist(state.creation, viewModel.newPlaylist)

            is BottomSection.Card -> {
                HomeCard(
                    content = bottom.content,
                    onStart = viewModel.starter::start,
                    onResume = onOpenWorkout,
                    onAddExercises = onOpenPlaylist,
                    onChange = onChangePlaylist,
                    onEditRotation = onEditRotation
                )
                if (state.start.failed) SaveFailed()
            }

            BottomSection.Failed -> Retry(viewModel::retry)

            null -> Unit
        }
    }
    PlaylistCreation(state.creation, viewModel.newPlaylist, onShowPlaylists, onOpenPlaylist)
    StartWorkoutHost(state.start, viewModel.starter, onOpenWorkout)
}

/** Blanks for a moment on each try, so that failing again is seen. */
@Composable
private fun Retry(onRetry: () -> Unit) {
    var tries by remember { mutableIntStateOf(0) }
    var blank by remember { mutableStateOf(false) }
    LaunchedEffect(tries) {
        if (tries > 0) {
            blank = true
            delay(RETRY_BLANK_MILLIS)
            blank = false
        }
    }
    LoadFailed(
        onRetry = {
            tries++
            onRetry()
        },
        modifier = Modifier.alpha(if (blank) 0f else 1f)
    )
}

/** The total, the heatmap with its key, and the tapped day. */
@Composable
private fun Month(
    month: MonthPage,
    viewModel: HomeViewModel,
    onOpenWorkout: (String) -> Unit,
    onAddWorkout: (LocalDate) -> Unit,
    onOpenSettings: () -> Unit
) {
    val spoken = month.lines.mapValues { (date, lines) ->
        lines.map { words(it, date).spoken }.joinToString(". ")
    }

    // The buttons are beside the total's heading, not part of what it says.
    Box(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth()) {
            Total(month, Modifier.weight(1f))
            SettingsButton(onOpenSettings)
        }
        // At the end of the total's caption line, without making that line taller.
        MonthArrows(
            canGoBack = month.canGoBack,
            canGoForward = month.canGoForward,
            onEarlier = viewModel::earlierMonth,
            onLater = viewModel::laterMonth,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .offset(x = 12.dp)
                .layout { measurable, constraints ->
                    val into = 13.dp.roundToPx()
                    val placeable = measurable.measure(constraints)
                    layout(placeable.width, placeable.height - into * 2) {
                        placeable.place(0, -into)
                    }
                }
        )
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        WeekdayLetters()
        MonthHeatmap(
            grid = month.grid,
            outlined = month.today,
            selected = month.selected,
            onSelect = viewModel::selectDay,
            label = { spoken[it.date] }
        )
        ColorKey()
    }
    DayDetails(
        lines = month.lines[month.selected].orEmpty(),
        date = month.selected,
        today = month.today,
        onOpenWorkout = onOpenWorkout,
        onAdd = onAddWorkout
    )
}

/** ‹ and ›, to the months either side. */
@Composable
private fun MonthArrows(
    canGoBack: Boolean,
    canGoForward: Boolean,
    onEarlier: () -> Unit,
    onLater: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(modifier) {
        IconButton(
            onClick = onEarlier,
            enabled = canGoBack,
            modifier = Modifier.size(48.dp)
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_earlier),
                contentDescription = stringResource(R.string.earlier_month)
            )
        }
        IconButton(
            onClick = onLater,
            enabled = canGoForward,
            modifier = Modifier.size(48.dp)
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_later),
                contentDescription = stringResource(R.string.later_month)
            )
        }
    }
}

/** The gear, at the end of the page's first row. */
@Composable
private fun SettingsButton(onClick: () -> Unit) {
    // The icon lines up with the edge of the page's content.
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .offset(x = 12.dp)
            .size(48.dp)
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_settings),
            contentDescription = stringResource(R.string.settings)
        )
    }
}

@Composable
private fun Total(month: MonthPage, modifier: Modifier = Modifier) {
    val unit = LocalWeightUnit.current
    Column(
        modifier = modifier.semantics(mergeDescendants = true) { heading() },
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        BasicText(
            text = volumeText(month.grid.totalGrams, unit),
            style = totalStyle(size = 56, letterSpacing = -0.035f)
                .copy(color = LocalContentColor.current),
            modifier = Modifier.fillMaxWidth(),
            maxLines = 1,
            // Smaller for a long total, so it stays on one line.
            autoSize = TextAutoSize.StepBased(minFontSize = 32.sp, maxFontSize = 56.sp)
        )
        Text(
            text = stringResource(liftedIn(unit), monthCaption(month.month, month.today)),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
