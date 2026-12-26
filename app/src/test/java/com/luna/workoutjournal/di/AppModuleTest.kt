package com.luna.workoutjournal.di

import com.luna.workoutjournal.data.ExerciseRepository
import com.luna.workoutjournal.data.ExerciseSeeder
import com.luna.workoutjournal.data.PlaylistRepository
import com.luna.workoutjournal.data.WorkoutRepository
import com.luna.workoutjournal.data.db.ExerciseDao
import com.luna.workoutjournal.data.db.PlaylistDao
import com.luna.workoutjournal.data.db.RotationDao
import com.luna.workoutjournal.data.db.SettingsDao
import com.luna.workoutjournal.data.db.WorkoutDao
import com.luna.workoutjournal.data.db.testDatabase
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.koin.dsl.koinApplication

class AppModuleTest {
    @Test
    fun `the graph resolves`() {
        val database = testDatabase()
        val app = koinApplication { modules(appModule({ database }, { "[]" })) }
        val koin = app.koin

        assertNotNull(koin.get<ExerciseSeeder>())
        assertNotNull(koin.get<ExerciseRepository>())
        assertNotNull(koin.get<PlaylistRepository>())
        assertNotNull(koin.get<WorkoutRepository>())
        assertNotNull(koin.get<ExerciseDao>())
        assertNotNull(koin.get<PlaylistDao>())
        assertNotNull(koin.get<RotationDao>())
        assertNotNull(koin.get<SettingsDao>())
        assertNotNull(koin.get<WorkoutDao>())

        app.close()
        database.close()
    }
}
