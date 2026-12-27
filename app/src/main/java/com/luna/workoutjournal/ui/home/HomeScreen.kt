package com.luna.workoutjournal.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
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
import com.luna.workoutjournal.ui.components.monthName
import com.luna.workoutjournal.ui.playlists.FirstPlaylist
import com.luna.workoutjournal.ui.playlists.PlaylistCreation
import com.luna.workoutjournal.ui.theme.archivo
import com.luna.workoutjournal.ui.workout.StartWorkoutHost
import org.koin.compose.viewmodel.koinViewModel

/** A six-week month gets shorter squares, so Start workout stays above the tab bar. */
private const val LONG_MONTH_WEEKS = 6

@Composable
fun HomeScreen(
    onShowPlaylists: () -> Unit,
    onChangePlaylist: () -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onOpenWorkout: (String) -> Unit,
    onEditRotation: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = koinViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    ScreenColumn(modifier, spacing = 20.dp) {
        // With no total to head the page: someone new, or a month that can't load.
        if ((state.month == null && state.bottom == BottomSection.Offer) ||
            state.month == MonthSection.Failed
        ) {
            ScreenTitle(stringResource(R.string.tab_home)) { SettingsButton(onOpenSettings) }
        }
        when (val month = state.month) {
            MonthSection.Failed -> LoadFailed(viewModel::retry)
            is MonthSection.Shown -> Month(month.month, onOpenSettings)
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

            BottomSection.Failed -> LoadFailed(viewModel::retry)

            null -> Unit
        }
    }
    PlaylistCreation(state.creation, viewModel.newPlaylist, onShowPlaylists, onOpenPlaylist)
    StartWorkoutHost(state.start, viewModel.starter, onOpenWorkout)
}

/** The total, the heatmap with its key, and the tapped day. */
@Composable
private fun Month(month: MonthPage, onOpenSettings: () -> Unit) {
    // Not saved: leaving Home forgets the day, and a new day starts at today.
    var selected by remember(month.today) { mutableStateOf(month.today) }
    val spoken = month.lines.mapValues { (date, lines) ->
        lines.map { words(it, date).spoken }.joinToString(". ")
    }

    // The button is beside the total's heading, not part of what it says.
    Row(Modifier.fillMaxWidth()) {
        Total(month, Modifier.weight(1f))
        SettingsButton(onOpenSettings)
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        WeekdayLetters()
        MonthHeatmap(
            grid = month.grid,
            outlined = month.today,
            squareHeight = if (month.grid.weeks == LONG_MONTH_WEEKS) 40.dp else 45.dp,
            selected = selected,
            onSelect = { selected = it },
            label = { spoken[it.date] }
        )
        ColorKey()
    }
    DayDetails(month.lines[selected].orEmpty(), selected)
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
        Text(
            text = volumeText(month.totalGrams, unit),
            style = MaterialTheme.typography.displaySmall.copy(
                fontFamily = archivo(850, 115f),
                fontSize = 56.sp,
                lineHeight = 56.sp,
                letterSpacing = (-0.035).em
            )
        )
        Text(
            text = stringResource(liftedIn(unit), monthName.format(month.today)),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
