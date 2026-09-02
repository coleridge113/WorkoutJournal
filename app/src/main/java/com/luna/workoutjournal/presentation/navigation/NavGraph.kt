package com.luna.workoutjournal.presentation.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.luna.workoutjournal.presentation.screens.exercise.ExerciseDetailsScreen
import com.luna.workoutjournal.presentation.screens.exerciselist.ExerciseListScreen
import com.luna.workoutjournal.presentation.screens.workout.WorkoutDetailsScreen
import com.luna.workoutjournal.presentation.screens.workoutlist.WorkoutListScreen

@Composable
fun NavGraph(
    backStack: SnapshotStateList<Route>,
    onBack: () -> Unit
) {
    val stack = rememberNavBackStack(Route.WorkoutList)
    NavDisplay(
        backStack = backStack,
        onBack = onBack,
        entryProvider = { key ->
            when (key) {
                is Route.WorkoutList -> NavEntry(key) {
                    WorkoutListScreen()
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
