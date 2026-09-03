package com.luna.workoutjournal.presentation.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Modifier
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.ui.NavDisplay
import com.luna.workoutjournal.presentation.screens.exercise.ExerciseDetailsRoot
import com.luna.workoutjournal.presentation.screens.exerciselist.ExerciseListRoot
import com.luna.workoutjournal.presentation.screens.workout.WorkoutDetailsRoot
import com.luna.workoutjournal.presentation.screens.workoutlist.WorkoutListRoot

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
                    icon = { Icon(Icons.AutoMirrored.Filled.List, contentDescription = "Workouts") }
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
                            WorkoutListRoot(
                                onNavigateToWorkoutDetails = { workoutId ->
                                    backStack.add(Route.WorkoutDetails(workoutId))
                                }
                            )
                        }

                        is Route.WorkoutDetails -> NavEntry(key) {
                            WorkoutDetailsRoot(
                                workoutId = key.id,
                                onNavigateBack = { backStack.removeLastOrNull() }
                            )
                        }

                        is Route.ExerciseList -> NavEntry(key) {
                            ExerciseListRoot()
                        }

                        is Route.ExerciseDetails -> NavEntry(key) {
                            ExerciseDetailsRoot(exerciseId = key.id)
                        }
                    }
                }
            )
        }
    }
}
