package com.luna.workoutjournal.presentation.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Modifier
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.ui.NavDisplay
import com.luna.workoutjournal.presentation.screens.exercise.ExerciseDetailsScreen
import com.luna.workoutjournal.presentation.screens.exerciselist.ExerciseListScreen
import com.luna.workoutjournal.presentation.screens.workout.WorkoutDetailsScreen
import com.luna.workoutjournal.presentation.screens.workoutlist.WorkoutListRoot
import org.koin.androidx.compose.koinViewModel

@Composable
fun NavGraph(
    backStack: SnapshotStateList<Route>,
    onBack: () -> Unit
) {
    Scaffold(
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = backStack.lastOrNull() is Route.WorkoutList,
                    onClick = {
                        if (backStack.lastOrNull() !is Route.WorkoutList) {
                            backStack.clear()
                            backStack.add(Route.WorkoutList)
                        }
                    },
                    icon = { Icon(Icons.AutoMirrored.Filled.List, contentDescription = "Workouts") },
                    label = { Text("Workouts") }
                )
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding)) {
            NavDisplay(
                backStack = backStack,
                onBack = onBack,
                entryProvider = { key ->
                    when (key) {
                        is Route.WorkoutList -> NavEntry(key) {
                            WorkoutListRoot()
                        }

                        is Route.WorkoutDetails -> NavEntry(key) {
                            WorkoutDetailsScreen(workoutId = key.id)
                        }

                        is Route.ExerciseList -> NavEntry(key) {
                            ExerciseListScreen()
                        }

                        is Route.ExerciseDetails -> NavEntry(key) {
                            ExerciseDetailsScreen(exerciseId = key.id)
                        }
                    }
                }
            )
        }
    }
}
