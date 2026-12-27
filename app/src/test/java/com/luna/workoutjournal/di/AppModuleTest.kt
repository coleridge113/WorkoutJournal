package com.luna.workoutjournal.di

import com.luna.workoutjournal.data.ExerciseRepository
import com.luna.workoutjournal.data.ExerciseSeeder
import com.luna.workoutjournal.data.PlaylistRepository
import com.luna.workoutjournal.data.ResultRepository
import com.luna.workoutjournal.data.WorkoutRepository
import com.luna.workoutjournal.data.db.ExerciseDao
import com.luna.workoutjournal.data.db.PlaylistDao
import com.luna.workoutjournal.data.db.RotationDao
import com.luna.workoutjournal.data.db.SettingsDao
import com.luna.workoutjournal.data.db.WorkoutDao
import com.luna.workoutjournal.data.db.testDatabase
import com.luna.workoutjournal.ui.LaunchViewModel
import com.luna.workoutjournal.ui.finish.FinishViewModel
import com.luna.workoutjournal.ui.navigation.PickerTarget
import com.luna.workoutjournal.ui.playlists.PickerViewModel
import com.luna.workoutjournal.ui.playlists.PlaylistViewModel
import com.luna.workoutjournal.ui.playlists.PlaylistsViewModel
import com.luna.workoutjournal.ui.workout.NoRestAlarm
import com.luna.workoutjournal.ui.workout.RestTimer
import com.luna.workoutjournal.ui.workout.WorkoutViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.koin.core.parameter.parametersOf
import org.koin.dsl.koinApplication

@OptIn(ExperimentalCoroutinesApi::class)
class AppModuleTest {
    @Test
    fun `the graph resolves`() {
        // ViewModels need a main thread to be built on.
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val database = testDatabase()
        val app =
            koinApplication { modules(appModule({ database }, { "[]" }) { NoRestAlarm }) }
        val koin = app.koin

        assertNotNull(koin.get<ExerciseSeeder>())
        assertNotNull(koin.get<ExerciseRepository>())
        assertNotNull(koin.get<PlaylistRepository>())
        assertNotNull(koin.get<WorkoutRepository>())
        assertNotNull(koin.get<ResultRepository>())
        assertNotNull(koin.get<ExerciseDao>())
        assertNotNull(koin.get<PlaylistDao>())
        assertNotNull(koin.get<RotationDao>())
        assertNotNull(koin.get<SettingsDao>())
        assertNotNull(koin.get<WorkoutDao>())
        assertNotNull(koin.get<RestTimer>())
        assertNotNull(koin.get<LaunchViewModel>())
        assertNotNull(koin.get<PlaylistsViewModel>())
        assertNotNull(koin.get<PlaylistViewModel> { parametersOf("playlist") })
        assertNotNull(koin.get<PickerViewModel> { parametersOf(PickerTarget.Playlist("playlist")) })
        assertNotNull(koin.get<WorkoutViewModel> { parametersOf("workout") })

        assertNotNull(koin.get<FinishViewModel> { parametersOf("workout") })

        app.close()
        database.close()
        Dispatchers.resetMain()
    }
}
