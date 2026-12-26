package com.luna.workoutjournal

import android.app.Application
import android.util.Log
import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.luna.workoutjournal.data.ExerciseSeeder
import com.luna.workoutjournal.data.db.AppDatabase
import com.luna.workoutjournal.data.db.MIGRATION_1_2
import com.luna.workoutjournal.di.appModule
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.koin.core.context.startKoin

class WorkoutJournalApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val koin =
            startKoin {
                modules(appModule(::openDatabase, ::readExerciseList))
            }.koin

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
        .addMigrations(MIGRATION_1_2)
        .build()

    private fun readExerciseList() = assets.open("exercises.json").bufferedReader().use {
        it.readText()
    }
}
