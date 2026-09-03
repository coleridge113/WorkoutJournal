package com.luna.workoutjournal.presentation.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Modifier
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.metadata
import androidx.navigation3.ui.NavDisplay
import com.luna.workoutjournal.presentation.screens.exerciselist.ExerciseListRoot
import com.luna.workoutjournal.presentation.screens.workout.WorkoutDetailsRoot
import com.luna.workoutjournal.presentation.screens.workoutlist.WorkoutListRoot

@Composable
fun NavGraph(
    backStack: SnapshotStateList<Route>,
    onBack: () -> Unit
) {
    val TWEEN_SPEED = 400
    val entryProvider = remember(backStack, onBack) {
        entryProvider {
            val mainShellKey = "MainShell"

            entry<Route.WorkoutList>(clazzContentKey = { mainShellKey }) {
                MainShell(backStack) {
                    WorkoutListRoot(
                        onNavigateToWorkoutDetails = { workoutId ->
                            backStack.add(Route.WorkoutDetails(workoutId))
                        }
                    )
                }
            }

            entry<Route.ExerciseList>(clazzContentKey = { mainShellKey }) {
                MainShell(backStack) {
                    ExerciseListRoot()
                }
            }

            entry<Route.WorkoutDetails>(
                metadata = metadata {
                    put(NavDisplay.TransitionKey) {
                        slideInVertically(
                            initialOffsetY = { it },
                            animationSpec = tween(TWEEN_SPEED)
                        ) togetherWith ExitTransition.KeepUntilTransitionsFinished
                    }
                    put(NavDisplay.PopTransitionKey) {
                        EnterTransition.None togetherWith
                                slideOutVertically(
                                    targetOffsetY = { it },
                                    animationSpec = tween(TWEEN_SPEED)
                                )
                    }
                    put(NavDisplay.PredictivePopTransitionKey) {
                        EnterTransition.None togetherWith
                                slideOutVertically(
                                    targetOffsetY = { it },
                                    animationSpec = tween(TWEEN_SPEED)
                                )
                    }
                }
            ) { key ->
                WorkoutDetailsRoot(
                    workoutId = key.id,
                    onNavigateBack = { backStack.removeLastOrNull() }
                )
            }
        }
    }

    NavDisplay(
        backStack = backStack,
        onBack = onBack,
        entryProvider = entryProvider
    )
}

@Composable
private fun MainShell(
    backStack: SnapshotStateList<Route>,
    content: @Composable () -> Unit
) {
    val currentRoute = backStack.lastOrNull() ?: Route.WorkoutList

    Scaffold(
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = currentRoute is Route.WorkoutList,
                    onClick = {
                        if (currentRoute !is Route.WorkoutList) {
                            backStack.clear()
                            backStack.add(Route.WorkoutList)
                        }
                    },
                    icon = { Icon(Icons.AutoMirrored.Filled.List, contentDescription = null) },
                    label = { Text("Workouts") }
                )
                NavigationBarItem(
                    selected = currentRoute is Route.ExerciseList,
                    onClick = {
                        if (currentRoute !is Route.ExerciseList) {
                            backStack.clear()
                            backStack.add(Route.ExerciseList)
                        }
                    },
                    icon = { Icon(Icons.Default.FitnessCenter, contentDescription = null) },
                    label = { Text("Exercises") }
                )
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding)) {
            content()
        }
    }
}

