package com.luna.fitnessapp

import android.app.Application
import com.luna.fitnessapp.data.di.appModule
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin

class FitnessApplication: Application() {
    override fun onCreate() {
        super.onCreate()
        startKoin {
            androidContext(this@FitnessApplication)
            modules(appModule)
        }
    }
}
