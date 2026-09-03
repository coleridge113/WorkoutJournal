package com.luna.workoutjournal.presentation.screens.workoutlist

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.AndroidUiModes.UI_MODE_NIGHT_YES
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.luna.workoutjournal.R
import com.luna.workoutjournal.presentation.screens.workoutlist.components.WorkoutCard
import com.luna.workoutjournal.ui.theme.WorkoutJournalTheme
import kotlinx.coroutines.flow.collectLatest
import org.koin.androidx.compose.koinViewModel

@Composable
fun WorkoutListRoot(
    onNavigateToWorkoutDetails: (Long) -> Unit,
    viewModel: WorkoutListViewModel = koinViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()


    LaunchedEffect(Unit) {
        viewModel.navigation.collectLatest { navigation ->
            when (navigation) {
                is Navigation.GotoWorkoutDetails -> {
                    onNavigateToWorkoutDetails(navigation.id)
                }
            }
        }
    }

    when (val state = state) {
        is UiState.Loading -> {}
        is UiState.Success -> {
            WorkoutListScreen(
                state = state,
                onEvent = viewModel::onEvent,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WorkoutListScreen(
    state: UiState.Success,
    onEvent: (Events) -> Unit,
    modifier: Modifier
) {
    val (dialog, workouts) = state

    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.background
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                TopAppBar(
                    title = { Text("Workouts") },
                )
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(workouts) { item ->
                        WorkoutCard(
                            title = item.title,
                            exerciseCount = item.exercises.size,
                            modifier = Modifier.clickable {
                                onEvent(Events.OnClickWorkoutCard(item.id))
                            }
                        )
                    }
                }
            }

            ExtendedFloatingActionButton(
                onClick = { onEvent(Events.OnClickAddWorkout) },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp),
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text(stringResource(R.string.new_workout)) }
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
        WorkoutListRoot(
            onNavigateToWorkoutDetails = {}
        )
    }
}
