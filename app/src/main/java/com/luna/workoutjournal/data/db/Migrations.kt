package com.luna.workoutjournal.data.db

import androidx.room3.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL

/**
 * Adds a workout's own exercise list, the order of its sets and the version of
 * the exercise list, and drops two indexes a unique index already covers.
 */
val MIGRATION_1_2 =
    object : Migration(1, 2) {
        override suspend fun migrate(connection: SQLiteConnection) {
            STATEMENTS.forEach { connection.execSQL(it) }
        }
    }

private val STATEMENTS =
    listOf(
        "CREATE TABLE IF NOT EXISTS `workout_exercise` (`id` TEXT NOT NULL, " +
            "`workoutId` TEXT NOT NULL, `exerciseId` TEXT NOT NULL, " +
            "`position` INTEGER NOT NULL, `plannedSets` INTEGER NOT NULL, " +
            "`plannedReps` INTEGER, `plannedWeightGrams` INTEGER, `restSeconds` INTEGER, " +
            "PRIMARY KEY(`id`), " +
            "FOREIGN KEY(`workoutId`) REFERENCES `workout`(`id`) " +
            "ON UPDATE NO ACTION ON DELETE CASCADE , " +
            "FOREIGN KEY(`exerciseId`) REFERENCES `exercise`(`id`) " +
            "ON UPDATE NO ACTION ON DELETE RESTRICT )",
        "CREATE UNIQUE INDEX IF NOT EXISTS `index_workout_exercise_workoutId_exerciseId` " +
            "ON `workout_exercise` (`workoutId`, `exerciseId`)",
        "CREATE INDEX IF NOT EXISTS `index_workout_exercise_exerciseId` " +
            "ON `workout_exercise` (`exerciseId`)",
        "ALTER TABLE `logged_set` ADD COLUMN `sequence` INTEGER NOT NULL DEFAULT 0",
        // Until now the order of the rows was the order the sets were logged in.
        "UPDATE `logged_set` SET `sequence` = (" +
            "SELECT COUNT(*) FROM `logged_set` AS earlier " +
            "WHERE earlier.`workoutId` = `logged_set`.`workoutId` " +
            "AND earlier.rowid <= `logged_set`.rowid)",
        "ALTER TABLE `settings` ADD COLUMN `exerciseListVersion` INTEGER",
        "DROP INDEX IF EXISTS `index_logged_set_workoutId`",
        "DROP INDEX IF EXISTS `index_playlist_exercise_playlistId`"
    )

/**
 * Adds the table of upload marks, empty: the first merge finds what was there
 * before it.
 */
val MIGRATION_2_3 =
    object : Migration(2, 3) {
        override suspend fun migrate(connection: SQLiteConnection) {
            connection.execSQL(
                "CREATE TABLE IF NOT EXISTS `sync_item` (`kind` TEXT NOT NULL, " +
                    "`itemId` TEXT NOT NULL, `changedAt` INTEGER NOT NULL, " +
                    "`deleted` INTEGER NOT NULL, `pending` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`kind`, `itemId`))"
            )
        }
    }

/**
 * Marks warm-ups, which are numbered apart from the other sets. Every set saved
 * before is a working set.
 */
val MIGRATION_3_4 =
    object : Migration(3, 4) {
        override suspend fun migrate(connection: SQLiteConnection) {
            connection.execSQL(
                "ALTER TABLE `logged_set` ADD COLUMN `isWarmUp` INTEGER NOT NULL DEFAULT 0"
            )
            connection.execSQL("DROP INDEX `index_logged_set_workoutId_exerciseId_setNumber`")
            // No IF NOT EXISTS: a clash has to fail the upgrade, not pass without the index.
            connection.execSQL(
                "CREATE UNIQUE INDEX `index_logged_set_workoutId_exerciseId_isWarmUp_setNumber` " +
                    "ON `logged_set` (`workoutId`, `exerciseId`, `isWarmUp`, `setNumber`)"
            )
        }
    }

/**
 * Adds room for a note on an exercise and on a workout, empty. The tables are
 * not rebuilt: dropping one would take its sets with it.
 */
val MIGRATION_4_5 =
    object : Migration(4, 5) {
        override suspend fun migrate(connection: SQLiteConnection) {
            connection.execSQL("ALTER TABLE `exercise` ADD COLUMN `note` TEXT")
            connection.execSQL("ALTER TABLE `workout` ADD COLUMN `note` TEXT")
        }
    }

/**
 * Adds a set's lb part and an exercise's own unit, both empty. As for notes, no
 * table is rebuilt.
 */
val MIGRATION_5_6 =
    object : Migration(5, 6) {
        override suspend fun migrate(connection: SQLiteConnection) {
            connection.execSQL("ALTER TABLE `logged_set` ADD COLUMN `lbPartGrams` INTEGER")
            connection.execSQL("ALTER TABLE `exercise` ADD COLUMN `weightUnit` TEXT")
        }
    }

/**
 * Adds how an exercise is loaded: off, with no bar picked. As for notes, no
 * table is rebuilt.
 */
val MIGRATION_6_7 =
    object : Migration(6, 7) {
        override suspend fun migrate(connection: SQLiteConnection) {
            connection.execSQL(
                "ALTER TABLE `exercise` ADD COLUMN `perSide` INTEGER NOT NULL DEFAULT 0"
            )
            connection.execSQL("ALTER TABLE `exercise` ADD COLUMN `barGrams` INTEGER")
        }
    }

/** Every step from an older version, for the app and its tests. */
val MIGRATIONS =
    arrayOf(
        MIGRATION_1_2,
        MIGRATION_2_3,
        MIGRATION_3_4,
        MIGRATION_4_5,
        MIGRATION_5_6,
        MIGRATION_6_7
    )
