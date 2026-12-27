package com.luna.workoutjournal.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.luna.workoutjournal.R
import com.luna.workoutjournal.domain.volumeKgText
import com.luna.workoutjournal.ui.components.ColorKey
import com.luna.workoutjournal.ui.components.MonthHeatmap
import com.luna.workoutjournal.ui.components.SaveFailed
import com.luna.workoutjournal.ui.components.ScreenColumn
import com.luna.workoutjournal.ui.components.ScreenTitle
import com.luna.workoutjournal.ui.components.WeekdayLetters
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
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = koinViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    ScreenColumn(modifier, spacing = 20.dp) {
        // Someone new has no month to head the page with.
        if (state.month == null && state.bottom == BottomSection.Offer) {
            ScreenTitle(stringResource(R.string.tab_home))
        }
        when (val month = state.month) {
            MonthSection.Failed -> LoadFailed(viewModel::retry)
            is MonthSection.Shown -> Month(month.month)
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
private fun Month(month: MonthPage) {
    // Not saved: leaving Home forgets the day, and a new day starts at today.
    var selected by remember(month.today) { mutableStateOf(month.today) }
    val spoken = month.lines.mapValues { (date, lines) ->
        lines.map { words(it, date).spoken }.joinToString(". ")
    }

    Total(month)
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

@Composable
private fun Total(month: MonthPage) {
    Column(
        modifier = Modifier.semantics(mergeDescendants = true) { heading() },
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = volumeKgText(month.totalGrams),
            style = MaterialTheme.typography.displaySmall.copy(
                fontFamily = archivo(850, 115f),
                fontSize = 56.sp,
                lineHeight = 56.sp,
                letterSpacing = (-0.035).em
            )
        )
        Text(
            text = stringResource(R.string.lifted_in, monthName.format(month.today)),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun LoadFailed(onRetry: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = stringResource(R.string.workouts_load_failed),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
        )
        Button(onClick = onRetry, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(R.string.try_again))
        }
    }
}
