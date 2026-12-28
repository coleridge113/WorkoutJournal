package com.luna.workoutjournal

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.util.Log
import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.luna.workoutjournal.data.ExerciseSeeder
import com.luna.workoutjournal.data.cloud.FirebaseAccountService
import com.luna.workoutjournal.data.cloud.FirestoreCloudStore
import com.luna.workoutjournal.data.cloud.SavedSyncMemory
import com.luna.workoutjournal.data.cloud.Uploader
import com.luna.workoutjournal.data.db.AppDatabase
import com.luna.workoutjournal.data.db.MIGRATION_1_2
import com.luna.workoutjournal.data.db.MIGRATION_2_3
import com.luna.workoutjournal.data.db.MIGRATION_3_4
import com.luna.workoutjournal.di.appModule
import com.luna.workoutjournal.notification.AndroidRestAlarm
import com.luna.workoutjournal.notification.SavedRestMemory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.koin.core.context.startKoin

class WorkoutJournalApp : Application() {
    private var startedActivities = 0

    /** The app is on screen. */
    val inView: Boolean get() = startedActivities > 0

    override fun onCreate() {
        super.onCreate()
        registerActivityLifecycleCallbacks(
            object : ActivityLifecycleCallbacks {
                override fun onActivityStarted(activity: Activity) {
                    startedActivities++
                }

                override fun onActivityStopped(activity: Activity) {
                    startedActivities--
                }

                override fun onActivityCreated(activity: Activity, state: Bundle?) = Unit

                override fun onActivityResumed(activity: Activity) = Unit

                override fun onActivityPaused(activity: Activity) = Unit

                override fun onActivitySaveInstanceState(activity: Activity, state: Bundle) = Unit

                override fun onActivityDestroyed(activity: Activity) = Unit
            }
        )
        AndroidRestAlarm.createChannels(this)
        val koin =
            startKoin {
                modules(
                    appModule(
                        ::openDatabase,
                        ::readExerciseList,
                        createRestAlarm = { AndroidRestAlarm(this@WorkoutJournalApp) },
                        createRestMemory = { SavedRestMemory(this@WorkoutJournalApp) },
                        createCloudStore = { FirestoreCloudStore() },
                        createSyncMemory = { SavedSyncMemory(this@WorkoutJournalApp) },
                        createAccountService = { FirebaseAccountService() }
                    )
                )
            }.koin

        koin.get<Uploader>().start()
        koin.get<CoroutineScope>().launch(Dispatchers.IO) {
            try {
                koin.get<ExerciseSeeder>().seed()
            } catch (e: Exception) {
                // The app still opens, and the next launch tries again.
                Log.e("WorkoutJournalApp", "Couldn't load the exercise list", e)
            }
        }
    }

    private fun openDatabase() = Room
        .databaseBuilder<AppDatabase>(this, "workout.db")
        .setDriver(BundledSQLiteDriver())
        .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
        .build()

    private fun readExerciseList() = assets.open("exercises.json").bufferedReader().use {
        it.readText()
    }
}
