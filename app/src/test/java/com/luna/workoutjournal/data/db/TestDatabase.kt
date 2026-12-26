package com.luna.workoutjournal.data.db

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver

/** A real database in memory, on the desktop build of SQLite the app ships with. */
fun testDatabase(): AppDatabase = Room
    .inMemoryDatabaseBuilder<AppDatabase>()
    .setDriver(BundledSQLiteDriver())
    .build()
