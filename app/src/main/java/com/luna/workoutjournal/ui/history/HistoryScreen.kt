package com.luna.workoutjournal.ui.history

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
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
import com.luna.workoutjournal.ui.components.PillSwitch
import com.luna.workoutjournal.ui.components.ScreenColumn
import com.luna.workoutjournal.ui.components.ScreenTitle
import com.luna.workoutjournal.ui.components.TabBarClearance
import com.luna.workoutjournal.ui.components.tabInsets
import com.luna.workoutjournal.ui.components.tabPadding
import com.luna.workoutjournal.ui.theme.Outline
import org.koin.compose.viewmodel.koinViewModel

private val PILL = RoundedCornerShape(percent = 50)

@Composable
fun HistoryScreen(
    onOpenWorkout: (String) -> Unit,
    onOpenLift: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HistoryViewModel = koinViewModel()
) {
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
            muscleList = viewModel.muscleList,
            onShow = viewModel::show,
            onFilter = viewModel::filter,
            onOpenWorkout = onOpenWorkout,
            onOpenLift = onOpenLift,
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
    muscleList: LazyListState,
    onShow: (HistoryView) -> Unit,
    onFilter: (String?) -> Unit,
    onOpenWorkout: (String) -> Unit,
    onOpenLift: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val navigationBar =
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val listPadding = PaddingValues(bottom = TabBarClearance + navigationBar)

    Column(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(tabInsets)
            .tabPadding(),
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
                Workouts(page, workoutList, listPadding, onOpenWorkout)
            }

            HistoryView.LIFTS -> Lifts(page, liftList, listPadding, onOpenLift)

            HistoryView.MUSCLES -> Muscles(page, muscleList, listPadding)
        }
    }
}

@Composable
private fun Lifts(
    page: HistoryUiState.Page,
    list: LazyListState,
    padding: PaddingValues,
    onOpen: (String) -> Unit
) {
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
        items(page.lifts, key = { it.exerciseId }) {
            LiftRow(it, onClick = { onOpen(it.exerciseId) })
        }
    }
}

@Composable
private fun Muscles(page: HistoryUiState.Page, list: LazyListState, padding: PaddingValues) {
    val weekly = page.weekly
    LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = padding) {
        item {
            Text(
                text = stringResource(R.string.muscles_heading),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 6.dp)
            )
        }
        items(weekly.rows, key = { it.muscle }) { MuscleRow(it, weekly.most) }
        if (weekly.rows.isEmpty() || weekly.without.isNotEmpty()) {
            item {
                Text(
                    text =
                        if (weekly.rows.isEmpty()) {
                            stringResource(R.string.muscles_none)
                        } else {
                            stringResource(
                                R.string.muscles_without,
                                weekly.without.joinToString(", ") { it.lowercase() }
                            )
                        },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 12.dp)
                )
            }
        }
    }
}

@Composable
private fun Workouts(
    page: HistoryUiState.Page,
    list: LazyListState,
    padding: PaddingValues,
    onOpen: (String) -> Unit
) {
    // A list at the top stays there when a new workout arrives, instead of
    // holding on to the row that was first.
    Snapshot.withoutReadObservation {
        if (list.firstVisibleItemIndex == 0 && list.firstVisibleItemScrollOffset == 0) {
            list.requestScrollToItem(0)
        }
    }
    LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = padding) {
        items(page.workouts, key = { it.id }) {
            WorkoutRow(it, page.today, onClick = { onOpen(it.id) })
        }
    }
}

@Composable
private fun ViewSwitch(chosen: HistoryView, onShow: (HistoryView) -> Unit) {
    PillSwitch(
        choices = HistoryView.entries,
        chosen = chosen,
        label = { view ->
            stringResource(
                when (view) {
                    HistoryView.WORKOUTS -> R.string.history_workouts
                    HistoryView.LIFTS -> R.string.history_lifts
                    HistoryView.MUSCLES -> R.string.history_muscles
                }
            )
        },
        role = Role.Tab,
        onChoose = onShow
    )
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
