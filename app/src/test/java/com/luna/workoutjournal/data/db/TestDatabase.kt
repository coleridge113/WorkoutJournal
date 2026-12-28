package com.luna.workoutjournal.data.db

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlin.coroutines.CoroutineContext

/**
 * A real database in memory, on the desktop build of SQLite the app ships with.
 * With [queries], a test's dispatcher, it works in the test's own time.
 */
fun testDatabase(queries: CoroutineContext? = null): AppDatabase = Room
    .inMemoryDatabaseBuilder<AppDatabase>()
    .setDriver(BundledSQLiteDriver())
    .apply { if (queries != null) setQueryCoroutineContext(queries) }
    .build()
