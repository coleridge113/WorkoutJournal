package com.luna.workoutjournal

import android.app.Application
import com.luna.workoutjournal.data.di.appModule
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin

class WorkoutJournalApplication: Application() {
    override fun onCreate() {
        super.onCreate()
        startKoin {
            androidContext(this@WorkoutJournalApplication)
            modules(appModule)
        }
    }
}
