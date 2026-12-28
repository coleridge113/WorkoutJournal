package com.luna.workoutjournal.data.db

import androidx.room3.Room
import androidx.room3.useReaderConnection
import androidx.room3.useWriterConnection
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

private val TABLES = listOf(
    "exercise",
    "playlist",
    "playlist_exercise",
    "rotation_item",
    "settings",
    "workout",
    "workout_exercise",
    "logged_set",
    "sync_item"
)

/** Every row of every table. */
suspend fun AppDatabase.rows(): List<String> = useReaderConnection { connection ->
    TABLES.flatMap { table ->
        connection.usePrepared("SELECT * FROM $table ORDER BY 1, 2") { row ->
            buildList {
                while (row.step()) {
                    val values = (0 until row.getColumnCount()).map {
                        if (row.isNull(it)) null else row.getText(it)
                    }
                    add("$table $values")
                }
            }
        }
    }
}

/** Makes every write of [event], as "INSERT ON workout", that meets [condition] fail. */
suspend fun AppDatabase.failWhen(event: String, condition: String = "1", name: String = "fail") =
    useWriterConnection {
        it.usePrepared(
            "CREATE TRIGGER $name BEFORE $event WHEN $condition " +
                "BEGIN SELECT RAISE(ABORT, 'no'); END"
        ) { statement -> statement.step() }
    }
