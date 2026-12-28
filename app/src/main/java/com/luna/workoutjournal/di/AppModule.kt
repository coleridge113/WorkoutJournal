package com.luna.workoutjournal.di

import android.os.SystemClock
import android.util.Log
import com.luna.workoutjournal.data.AccountRepository
import com.luna.workoutjournal.data.AccountSettings
import com.luna.workoutjournal.data.AccountSignIn
import com.luna.workoutjournal.data.ExerciseRepository
import com.luna.workoutjournal.data.ExerciseSeeder
import com.luna.workoutjournal.data.PastWorkoutRepository
import com.luna.workoutjournal.data.PlaylistRepository
import com.luna.workoutjournal.data.ResultRepository
import com.luna.workoutjournal.data.RoomExerciseRepository
import com.luna.workoutjournal.data.RoomPastWorkoutRepository
import com.luna.workoutjournal.data.RoomPlaylistRepository
import com.luna.workoutjournal.data.RoomResultRepository
import com.luna.workoutjournal.data.RoomSettingsRepository
import com.luna.workoutjournal.data.RoomWorkoutRepository
import com.luna.workoutjournal.data.SettingsRepository
import com.luna.workoutjournal.data.WorkoutRepository
import com.luna.workoutjournal.data.cloud.AccountService
import com.luna.workoutjournal.data.cloud.CloudStore
import com.luna.workoutjournal.data.cloud.DocumentReader
import com.luna.workoutjournal.data.cloud.SignedInAccount
import com.luna.workoutjournal.data.cloud.SyncLog
import com.luna.workoutjournal.data.cloud.SyncMemory
import com.luna.workoutjournal.data.cloud.SyncMerger
import com.luna.workoutjournal.data.cloud.Uploader
import com.luna.workoutjournal.data.db.AppDatabase
import com.luna.workoutjournal.domain.Today
import com.luna.workoutjournal.ui.LaunchViewModel
import com.luna.workoutjournal.ui.account.AccountViewModel
import com.luna.workoutjournal.ui.account.SwitchQuestionViewModel
import com.luna.workoutjournal.ui.finish.FinishViewModel
import com.luna.workoutjournal.ui.history.HistoryViewModel
import com.luna.workoutjournal.ui.history.LiftViewModel
import com.luna.workoutjournal.ui.home.HomeSource
import com.luna.workoutjournal.ui.home.HomeViewModel
import com.luna.workoutjournal.ui.navigation.FillInKey
import com.luna.workoutjournal.ui.navigation.PickerTarget
import com.luna.workoutjournal.ui.past.ChoosePlaylistViewModel
import com.luna.workoutjournal.ui.past.FillInViewModel
import com.luna.workoutjournal.ui.past.PastWorkoutViewModel
import com.luna.workoutjournal.ui.past.PickedExercises
import com.luna.workoutjournal.ui.playlists.PickerViewModel
import com.luna.workoutjournal.ui.playlists.PlanSaver
import com.luna.workoutjournal.ui.playlists.PlaylistViewModel
import com.luna.workoutjournal.ui.playlists.PlaylistsViewModel
import com.luna.workoutjournal.ui.rotation.RotationViewModel
import com.luna.workoutjournal.ui.settings.SettingsViewModel
import com.luna.workoutjournal.ui.workout.RestAlarm
import com.luna.workoutjournal.ui.workout.RestMemory
import com.luna.workoutjournal.ui.workout.RestTimer
import com.luna.workoutjournal.ui.workout.WorkoutQueue
import com.luna.workoutjournal.ui.workout.WorkoutViewModel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/**
 * What the app is made of. The things that need Android are passed in, so
 * tests can build the same graph.
 */
fun appModule(
    openDatabase: () -> AppDatabase,
    readExerciseList: () -> String,
    createRestAlarm: () -> RestAlarm,
    createRestMemory: () -> RestMemory,
    createCloudStore: () -> CloudStore,
    createSyncMemory: () -> SyncMemory,
    createAccountService: () -> AccountService
) = module {
    single<CloudStore> { createCloudStore() }
    single<SyncMemory> { createSyncMemory() }
    single<AccountService> { createAccountService() }
    single<SignedInAccount> { get<AccountService>() }
    single {
        // Made first, so it is watching before a merge can end the open workout.
        get<RestTimer>()
        AccountRepository(
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            elapsed = SystemClock::elapsedRealtime
        )
    }
    single { DocumentReader(get(), get()) }
    single<SyncLog> { SyncLog { Log.e("Sync", it) } }
    single { Uploader(get<AppDatabase>().syncDao(), get(), get(), get(), get(), get(), get()) }
    single { SyncMerger(get(), get(), get(), get(), get(), get(), get(), now = Instant::now) }
    // Lives as long as the app: for work that must finish after its screen is gone.
    single { CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate) }
    single { openDatabase() }
    single { Today(LocalDate::now) }
    single { ExerciseSeeder(get(), readList = readExerciseList) }
    single<ExerciseRepository> { RoomExerciseRepository(get(), get(), now = Instant::now) }
    single<PlaylistRepository> { RoomPlaylistRepository(get(), get(), now = Instant::now) }
    single { PlanSaver(get(), get()) }
    single { HomeSource(get(), get(), get(), get(), get()) }
    single<SettingsRepository> { RoomSettingsRepository(get(), now = Instant::now) }
    viewModel { LaunchViewModel(get(), get(), get(), get(), get()) }
    single<AccountSignIn> { get<AccountRepository>() }
    single<AccountSettings> { get<AccountRepository>() }
    viewModel { AccountViewModel(get(), get()) }
    viewModel { SwitchQuestionViewModel(get()) }
    viewModel { HomeViewModel(get(), get(), get(), get(), get(), get(), get()) }
    viewModel { HistoryViewModel(get(), get(), get()) }
    viewModel { (exerciseId: String) -> LiftViewModel(exerciseId, get(), get()) }
    viewModel { (workoutId: String) ->
        FinishViewModel(
            workoutId,
            get(),
            get(),
            get(),
            get(),
            Instant::now,
            ZoneId::systemDefault
        )
    }
    single<RestAlarm> { createRestAlarm() }
    single<RestMemory> { createRestMemory() }
    single {
        RestTimer(get(), get(), elapsed = SystemClock::elapsedRealtime).also { timer ->
            val open = get<AppDatabase>().workoutDao().openSummary()
            timer.watch(open.map { it?.id }.distinctUntilChanged(), get())
        }
    }
    viewModel { PlaylistsViewModel(get(), get(), get(), get(), get(), get()) }
    viewModel { (playlistId: String) ->
        PlaylistViewModel(
            playlistId,
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            get()
        )
    }
    viewModel { (target: PickerTarget) ->
        PickerViewModel(target, get(), get(), get(), get(), get(), get(), get())
    }
    single { PickedExercises() }
    viewModel { (epochDay: Long) -> ChoosePlaylistViewModel(epochDay, get(), get(), get()) }
    viewModel { (key: FillInKey) ->
        FillInViewModel(key, get(), get(), get(), get(), get(), get())
    }
    viewModel { RotationViewModel(get(), get()) }
    viewModel { SettingsViewModel(get(), get(), get(), get()) }
    viewModel { (workoutId: String) -> PastWorkoutViewModel(workoutId, get(), get(), get()) }
    single { WorkoutQueue(get()) }
    viewModel { (workoutId: String) -> WorkoutViewModel(workoutId, get(), get(), get(), get()) }
    single<ResultRepository> { RoomResultRepository(get(), zone = ZoneId::systemDefault) }
    single<PastWorkoutRepository> {
        RoomPastWorkoutRepository(get(), now = Instant::now, zone = ZoneId::systemDefault)
    }
    single<WorkoutRepository> {
        // The zone is read each time: the phone may have travelled.
        RoomWorkoutRepository(get(), now = Instant::now, zone = ZoneId::systemDefault)
    }
}
