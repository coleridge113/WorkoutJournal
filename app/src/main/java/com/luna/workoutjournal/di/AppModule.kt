package com.luna.workoutjournal.di

import com.luna.workoutjournal.data.ExerciseRepository
import com.luna.workoutjournal.data.ExerciseSeeder
import com.luna.workoutjournal.data.PlaylistRepository
import com.luna.workoutjournal.data.RoomExerciseRepository
import com.luna.workoutjournal.data.RoomPlaylistRepository
import com.luna.workoutjournal.data.RoomWorkoutRepository
import com.luna.workoutjournal.data.WorkoutRepository
import com.luna.workoutjournal.data.db.AppDatabase
import com.luna.workoutjournal.ui.playlists.PlaylistsViewModel
import java.time.Instant
import java.time.ZoneId
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/**
 * What the app is made of. The two things that need Android are passed in, so
 * tests can build the same graph.
 */
fun appModule(openDatabase: () -> AppDatabase, readExerciseList: () -> String) = module {
    single { openDatabase() }
    single { get<AppDatabase>().settingsDao() }
    single { get<AppDatabase>().exerciseDao() }
    single { get<AppDatabase>().playlistDao() }
    single { get<AppDatabase>().rotationDao() }
    single { get<AppDatabase>().workoutDao() }
    single { ExerciseSeeder(get(), readExerciseList) }
    single<ExerciseRepository> { RoomExerciseRepository(get(), get()) }
    single<PlaylistRepository> { RoomPlaylistRepository(get(), get(), now = Instant::now) }
    viewModel { PlaylistsViewModel(get()) }
    single<WorkoutRepository> {
        // The zone is read each time: the phone may have travelled.
        RoomWorkoutRepository(get(), now = Instant::now, zone = ZoneId::systemDefault)
    }
}
