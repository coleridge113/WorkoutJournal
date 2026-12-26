package com.luna.workoutjournal.data.db

import androidx.room3.Room
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import java.io.File
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val VERSION_1 = "schemas/com.luna.workoutjournal.data.db.AppDatabase/1.json"

/**
 * One row or more in every table. The sets of two workouts are mixed, one is
 * missing from the middle, and the clock went back between some of them, so
 * only the order of the rows says which was logged first.
 */
private val ROWS =
    listOf(
        "INSERT INTO settings VALUES ('$SETTINGS_ID', 70000, 120, 'LBS', 'item')",
        "INSERT INTO exercise VALUES ('bench', 'Bench', 'chest', 'barbell', 0, 0, NULL)",
        "INSERT INTO exercise VALUES ('row', 'My row', 'lats', 'other', NULL, 1, 5)",
        "INSERT INTO playlist VALUES ('pull', 'Pull day', NULL)",
        "INSERT INTO playlist VALUES ('old', 'Old day', 7)",
        "INSERT INTO playlist_exercise VALUES ('entry', 'pull', 'bench', 0, 3, 8, 40000, 90)",
        "INSERT INTO playlist_exercise VALUES ('other', 'pull', 'row', 1, 4, NULL, NULL, NULL)",
        "INSERT INTO rotation_item VALUES ('item', 'pull', 0)",
        "INSERT INTO workout VALUES " +
            "('done', 'pull', '2026-12-24', 1000, 2000, 1200000, 1100000, 'FOUR')",
        "INSERT INTO workout VALUES " +
            "('open', 'pull', '2026-12-26', 3000, NULL, NULL, NULL, NULL)",
        set("a", "done", "bench", 1, loggedAt = 1500),
        set("b", "open", "bench", 1, loggedAt = 3500),
        set("gone", "done", "bench", 2, loggedAt = 1600),
        set("c", "done", "row", 1, loggedAt = 1400),
        set("d", "open", "row", 1, loggedAt = 3100),
        set("e", "done", "bench", 3, loggedAt = 1700),
        set("f", "open", "bench", 2, loggedAt = 3200),
        "DELETE FROM logged_set WHERE id = 'gone'"
    )

private fun set(id: String, workout: String, exercise: String, number: Int, loggedAt: Int) =
    "INSERT INTO logged_set VALUES " +
        "('$id', '$workout', '$exercise', $number, 60000, 10, 70000, 0, $loggedAt)"

class MigrationTest {
    @get:Rule val folder = TemporaryFolder()

    private val schema =
        Json.parseToJsonElement(File(VERSION_1).readText())
            .jsonObject.getValue("database").jsonObject

    private val tables = schema.getValue("entities").jsonArray.map { it.jsonObject }

    private fun JsonObject.text(key: String) = getValue(key).jsonPrimitive.content

    @Test
    fun `a version 1 database opens with every row kept`() = runTest {
        val path = folder.root.resolve("workout.db").path
        val before = connect(path) {
            createVersion1()
            ROWS.forEach { execSQL(it) }
            rows()
        }

        val database =
            Room.databaseBuilder<AppDatabase>(path)
                .setDriver(BundledSQLiteDriver())
                .addMigrations(MIGRATION_1_2)
                .build()
        // Room migrates and then checks the schema on the first query.
        val done = database.workoutDao().sets("done")
        val open = database.workoutDao().sets("open")
        val settings = database.settingsDao().get()
        database.close()

        assertEquals(listOf("a" to 1, "c" to 2, "e" to 3), done.map { it.id to it.sequence })
        assertEquals(listOf("b" to 1, "d" to 2, "f" to 3), open.map { it.id to it.sequence })
        assertEquals(null, settings?.exerciseListVersion)
        connect(path) {
            assertEquals(before, rows())
            assertEquals(emptyList<List<String?>>(), query("SELECT * FROM workout_exercise"))
            assertEquals(
                emptyList<List<String?>>(),
                query(
                    "SELECT name FROM sqlite_master WHERE name IN " +
                        "('index_logged_set_workoutId', 'index_playlist_exercise_playlistId')"
                )
            )
        }
    }

    private fun <T> connect(path: String, block: SQLiteConnection.() -> T): T {
        val connection = BundledSQLiteDriver().open(path)
        return try {
            connection.block()
        } finally {
            connection.close()
        }
    }

    /** Builds the file from the schema Room exported, as version 1 of the app did. */
    private fun SQLiteConnection.createVersion1() {
        tables.forEach { table ->
            val name = table.text("tableName")
            val indices = table["indices"]?.jsonArray.orEmpty().map { it.jsonObject }
            (listOf(table) + indices).forEach {
                execSQL(it.text("createSql").replace("\${TABLE_NAME}", name))
            }
        }
        schema.getValue("setupQueries").jsonArray.forEach { execSQL(it.jsonPrimitive.content) }
        execSQL("PRAGMA user_version = 1")
    }

    /** The columns version 1 had, of every row of its tables. */
    private fun SQLiteConnection.rows() = tables.associate { table ->
        val name = table.text("tableName")
        val columns =
            table.getValue("fields").jsonArray.joinToString { it.jsonObject.text("columnName") }
        name to query("SELECT $columns FROM $name ORDER BY rowid")
    }

    private fun SQLiteConnection.query(sql: String): List<List<String?>> {
        val statement = prepare(sql)
        return try {
            buildList {
                while (statement.step()) {
                    add(
                        List(statement.getColumnCount()) {
                            if (statement.isNull(it)) null else statement.getText(it)
                        }
                    )
                }
            }
        } finally {
            statement.close()
        }
    }
}
