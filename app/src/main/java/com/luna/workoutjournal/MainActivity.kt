package com.luna.workoutjournal

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import com.luna.workoutjournal.presentation.navigation.NavGraph
import com.luna.workoutjournal.presentation.navigation.Route
import com.luna.workoutjournal.ui.theme.WorkoutJournalTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val backStack = remember { mutableStateListOf<Route>(Route.WorkoutList) }
            WorkoutJournalTheme {
                NavGraph(
                    backStack = backStack,
                    onBack = {
                        if (backStack.size > 1) backStack.removeAt(backStack.size - 1)
                        else finish()
                    }
                )
            }
        }
    }
}
