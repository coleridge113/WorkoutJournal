package com.luna.workoutjournal.di

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.luna.workoutjournal.data.AccountRepository
import com.luna.workoutjournal.data.ExerciseRepository
import com.luna.workoutjournal.data.ExerciseSeeder
import com.luna.workoutjournal.data.PastWorkoutRepository
import com.luna.workoutjournal.data.PlaylistRepository
import com.luna.workoutjournal.data.ResultRepository
import com.luna.workoutjournal.data.SettingsRepository
import com.luna.workoutjournal.data.WorkoutRepository
import com.luna.workoutjournal.data.cloud.FakeAccountService
import com.luna.workoutjournal.data.cloud.FakeCloudStore
import com.luna.workoutjournal.data.cloud.FakeSyncMemory
import com.luna.workoutjournal.data.cloud.SyncMerger
import com.luna.workoutjournal.data.cloud.Uploader
import com.luna.workoutjournal.data.db.PlaylistEntity
import com.luna.workoutjournal.data.db.WorkoutEntity
import com.luna.workoutjournal.data.db.testDatabase
import com.luna.workoutjournal.ui.LaunchViewModel
import com.luna.workoutjournal.ui.account.AccountViewModel
import com.luna.workoutjournal.ui.account.SwitchQuestionViewModel
import com.luna.workoutjournal.ui.finish.FinishViewModel
import com.luna.workoutjournal.ui.history.HistoryViewModel
import com.luna.workoutjournal.ui.history.LiftViewModel
import com.luna.workoutjournal.ui.home.HomeViewModel
import com.luna.workoutjournal.ui.navigation.FillInKey
import com.luna.workoutjournal.ui.navigation.PickerTarget
import com.luna.workoutjournal.ui.past.ChoosePlaylistViewModel
import com.luna.workoutjournal.ui.past.FillInViewModel
import com.luna.workoutjournal.ui.past.PastWorkoutViewModel
import com.luna.workoutjournal.ui.playlists.PickerViewModel
import com.luna.workoutjournal.ui.playlists.PlaylistViewModel
import com.luna.workoutjournal.ui.playlists.PlaylistsViewModel
import com.luna.workoutjournal.ui.rotation.RotationViewModel
import com.luna.workoutjournal.ui.settings.SettingsViewModel
import com.luna.workoutjournal.ui.workout.FakeRestAlarm
import com.luna.workoutjournal.ui.workout.FakeRestMemory
import com.luna.workoutjournal.ui.workout.NoRestAlarm
import com.luna.workoutjournal.ui.workout.RestTimer
import com.luna.workoutjournal.ui.workout.WorkoutViewModel
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.koin.core.parameter.parametersOf
import org.koin.dsl.koinApplication

@OptIn(ExperimentalCoroutinesApi::class)
class AppModuleTest {
    @Test
    fun `a merge that ends the open workout stops its rest`() {
        val dispatcher = UnconfinedTestDispatcher()
        Dispatchers.setMain(dispatcher)
        val database = testDatabase(dispatcher)
        val alarm = FakeRestAlarm()
        val app =
            koinApplication {
                modules(
                    appModule(
                        { database },
                        { "[]" },
                        { alarm },
                        { FakeRestMemory() },
                        { FakeCloudStore() },
                        { FakeSyncMemory() },
                        { FakeAccountService() }
                    )
                )
            }

        runTest(dispatcher) {
            val open = WorkoutEntity("open", "pull", LocalDate.of(2026, 12, 26), startedAt = 0)
            database.playlistDao().insert(PlaylistEntity("pull", "Pull day"))
            database.workoutDao().insert(open)
            // What merges; making it has to start the watch on the rest.
            app.koin.get<AccountRepository>()
            runCurrent()
            assertEquals(emptyList<String>(), alarm.calls)

            // As a merge writes a workout finished on another phone.
            database.workoutDao().update(open.copy(finishedAt = 1))
            runCurrent()

            assertEquals(listOf("cancel"), alarm.calls)
        }

        runBlocking { app.koin.get<CoroutineScope>().coroutineContext.job.cancelAndJoin() }
        app.close()
        database.close()
        Dispatchers.resetMain()
    }

    @Test
    fun `the graph resolves`() {
        // ViewModels need a main thread to be built on.
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val database = testDatabase()
        val app =
            koinApplication {
                modules(
                    appModule(
                        { database },
                        { "[]" },
                        { NoRestAlarm },
                        { FakeRestMemory() },
                        { FakeCloudStore() },
                        { FakeSyncMemory() },
                        { FakeAccountService() }
                    )
                )
            }
        val koin = app.koin

        assertNotNull(koin.get<ExerciseSeeder>())
        assertNotNull(koin.get<ExerciseRepository>())
        assertNotNull(koin.get<PlaylistRepository>())
        assertNotNull(koin.get<WorkoutRepository>())
        assertNotNull(koin.get<ResultRepository>())
        assertNotNull(koin.get<PastWorkoutRepository>())
        assertNotNull(koin.get<SettingsRepository>())
        assertNotNull(koin.get<RestTimer>())
        assertNotNull(koin.get<Uploader>())
        assertNotNull(koin.get<SyncMerger>())
        assertNotNull(koin.get<AccountRepository>())
        val viewModels =
            listOf<ViewModel>(
                koin.get<LaunchViewModel>(),
                koin.get<AccountViewModel>(),
                koin.get<SwitchQuestionViewModel>(),
                koin.get<HomeViewModel>(),
                koin.get<HistoryViewModel>(),
                koin.get<LiftViewModel> { parametersOf("exercise") },
                koin.get<PlaylistsViewModel>(),
                koin.get<RotationViewModel>(),
                koin.get<SettingsViewModel>(),
                koin.get<PastWorkoutViewModel> { parametersOf("workout") },
                koin.get<PlaylistViewModel> { parametersOf("playlist") },
                koin.get<PickerViewModel> { parametersOf(PickerTarget.Playlist("playlist")) },
                koin.get<ChoosePlaylistViewModel> { parametersOf(0L) },
                koin.get<FillInViewModel> {
                    parametersOf(FillInKey("playlist", 0, "workout"), SavedStateHandle())
                },
                koin.get<WorkoutViewModel> { parametersOf("workout") },
                koin.get<FinishViewModel> { parametersOf("workout") }
            )

        // Some read the database as soon as they are built, and Home's source keeps
        // reading. A read that ends after the reset below has no main thread to return to,
        // and fails a later test.
        runBlocking {
            viewModels.forEach { it.viewModelScope.coroutineContext.job.cancelAndJoin() }
            koin.get<CoroutineScope>().coroutineContext.job.cancelAndJoin()
        }
        app.close()
        database.close()
        Dispatchers.resetMain()
    }
}
