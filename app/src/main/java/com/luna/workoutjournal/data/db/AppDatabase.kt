package com.luna.workoutjournal.data.db

import androidx.room3.ColumnTypeConverters
import androidx.room3.Database
import androidx.room3.RoomDatabase

/**
 * The source of truth for everything the app remembers. A schema change needs a
 * new version and a migration; the database is never wiped to get past one.
 */
@Database(
    entities = [
        SettingsEntity::class,
        ExerciseEntity::class,
        PlaylistEntity::class,
        PlaylistExerciseEntity::class,
        RotationItemEntity::class,
        WorkoutEntity::class,
        LoggedSetEntity::class,
        WorkoutExerciseEntity::class,
        SyncItemEntity::class
    ],
    version = 6
)
@ColumnTypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun settingsDao(): SettingsDao

    abstract fun exerciseDao(): ExerciseDao

    abstract fun playlistDao(): PlaylistDao

    abstract fun rotationDao(): RotationDao

    abstract fun workoutDao(): WorkoutDao

    abstract fun syncDao(): SyncDao
}
