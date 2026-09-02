package com.luna.workoutjournal.presentation.screens.workoutlist

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.AndroidUiModes.UI_MODE_NIGHT_YES
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.luna.workoutjournal.presentation.screens.workoutlist.components.WorkoutCard
import com.luna.workoutjournal.ui.theme.WorkoutJournalTheme
import org.koin.androidx.compose.koinViewModel

@Composable
fun WorkoutListRoot(
    viewModel: WorkoutListViewModel = koinViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    when (val state = state) {
        is UiState.Loading -> {}
        is UiState.Success -> {
            WorkoutListScreen(
                state = state,
                onEvent = viewModel::onEvent,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun WorkoutListScreen(
    state: UiState.Success,
    onEvent: (Events) -> Unit,
    modifier: Modifier
) {

    val (dialog, workouts) = state

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(workouts) { item ->
            WorkoutCard(
                title = item.title,
                exerciseCount = item.exercises.size
            )
        }
    }
}

@Preview(
    showBackground = true,
    uiMode = UI_MODE_NIGHT_YES
)
@Composable
fun WorkoutListRootPreview() {
    WorkoutJournalTheme {
        WorkoutListRoot()
    }
}
