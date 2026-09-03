package com.luna.workoutjournal.data.di

import com.luna.workoutjournal.presentation.screens.workout.WorkoutDetailsViewModel
import com.luna.workoutjournal.presentation.screens.workoutlist.WorkoutListViewModel
import org.koin.androidx.viewmodel.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

val appModule = module {
    viewModelOf(::WorkoutListViewModel)
    viewModel { params ->
        WorkoutDetailsViewModel(workoutId = params.get())
    }
}
