package com.luna.workoutjournal.ui.history

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.luna.workoutjournal.R
import com.luna.workoutjournal.ui.components.EmptyTab
import com.luna.workoutjournal.ui.components.LoadFailed
import com.luna.workoutjournal.ui.components.ScreenColumn
import com.luna.workoutjournal.ui.components.ScreenTitle
import com.luna.workoutjournal.ui.components.TabBarClearance
import com.luna.workoutjournal.ui.theme.Outline
import com.luna.workoutjournal.ui.theme.Raised
import org.koin.compose.viewmodel.koinViewModel

private val PILL = RoundedCornerShape(percent = 50)

@Composable
fun HistoryScreen(modifier: Modifier = Modifier, viewModel: HistoryViewModel = koinViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val title = stringResource(R.string.tab_history)

    when (val shown = state) {
        HistoryUiState.Loading -> ScreenColumn(modifier) { ScreenTitle(title) }

        HistoryUiState.Failed -> ScreenColumn(modifier, spacing = 20.dp) {
            ScreenTitle(title)
            LoadFailed(viewModel::retry)
        }

        HistoryUiState.Empty ->
            EmptyTab(R.string.tab_history, R.string.history_empty, modifier)

        is HistoryUiState.Page -> Page(
            page = shown,
            workoutList = viewModel.workoutList,
            liftList = viewModel.liftList,
            onShow = viewModel::show,
            onFilter = viewModel::filter,
            modifier = modifier
        )
    }
}

/** The title, switch and filters stay put while the list scrolls under them. */
@Composable
private fun Page(
    page: HistoryUiState.Page,
    workoutList: LazyListState,
    liftList: LazyListState,
    onShow: (HistoryView) -> Unit,
    onFilter: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val navigationBar =
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val listPadding = PaddingValues(bottom = TabBarClearance + navigationBar)

    Column(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
            )
            .padding(start = 20.dp, top = 10.dp, end = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ScreenTitle(stringResource(R.string.tab_history))
        ViewSwitch(page.view, onShow)
        when (page.view) {
            HistoryView.WORKOUTS -> {
                if (page.filters.isNotEmpty()) {
                    Filters(page.filters, page.chosen) {
                        onFilter(it)
                        workoutList.requestScrollToItem(0)
                    }
                }
                Workouts(page, workoutList, listPadding)
            }

            HistoryView.LIFTS -> Lifts(page, liftList, listPadding)
        }
    }
}

@Composable
private fun Lifts(page: HistoryUiState.Page, list: LazyListState, padding: PaddingValues) {
    LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = padding) {
        // Always first, so a list at the top shows a newly trained exercise.
        item {
            Text(
                text = stringResource(R.string.lifts_heading),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 6.dp)
            )
        }
        items(page.lifts, key = { it.exerciseId }) { LiftRow(it) }
    }
}

@Composable
private fun Workouts(page: HistoryUiState.Page, list: LazyListState, padding: PaddingValues) {
    // A list at the top stays there when a new workout arrives, instead of
    // holding on to the row that was first.
    Snapshot.withoutReadObservation {
        if (list.firstVisibleItemIndex == 0 && list.firstVisibleItemScrollOffset == 0) {
            list.requestScrollToItem(0)
        }
    }
    LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = padding) {
        items(page.workouts, key = { it.id }) { WorkoutRow(it, page.today) }
    }
}

@Composable
private fun ViewSwitch(chosen: HistoryView, onShow: (HistoryView) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Raised, PILL)
            .padding(4.dp)
            .selectableGroup()
    ) {
        HistoryView.entries.forEach { view ->
            val selected = view == chosen
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
                    .clip(PILL)
                    .background(if (selected) Color.White else Color.Transparent)
                    .selectable(selected, role = Role.Tab) { onShow(view) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(
                        when (view) {
                            HistoryView.WORKOUTS -> R.string.history_workouts
                            HistoryView.LIFTS -> R.string.history_lifts
                        }
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (selected) {
                        Color.Black
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
        }
    }
}

@Composable
private fun Filters(filters: List<PlaylistFilter>, chosen: String?, onChoose: (String?) -> Unit) {
    LazyRow(
        modifier = Modifier.selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        item { Chip(stringResource(R.string.history_all), chosen == null) { onChoose(null) } }
        items(filters, key = { it.id }) {
            Chip(it.name, chosen == it.id) { onChoose(it.id) }
        }
    }
}

@Composable
private fun Chip(name: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .heightIn(min = 44.dp)
            .widthIn(min = 64.dp)
            .clip(PILL)
            .border(1.5.dp, if (selected) Color.White else Outline, PILL)
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = name,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}
