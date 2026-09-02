package com.luna.workoutjournal.presentation.screens.workoutlist

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.AndroidUiModes.UI_MODE_NIGHT_YES
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.luna.workoutjournal.presentation.screens.workoutlist.components.WorkoutCard
import com.luna.workoutjournal.ui.theme.WorkoutJournalTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutListScreen() {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Workouts") },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        MainContent(
            modifier = Modifier.padding(padding)
                .fillMaxWidth()
        )
    }
}

@Composable
private fun MainContent(
    modifier: Modifier
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Placeholder data for now
        item { WorkoutCard(title = "Push", exerciseCount = 3) }
        item { WorkoutCard(title = "Pull", exerciseCount = 4) }
        item { WorkoutCard(title = "Legs", exerciseCount = 5) }
    }
}

@Preview(
    showBackground = true,
    uiMode = UI_MODE_NIGHT_YES
)
@Composable
fun WorkoutListScreenPreview() {
    WorkoutJournalTheme {
        WorkoutListScreen()
    }
}
