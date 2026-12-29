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
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val SCHEMAS = "schemas/com.luna.workoutjournal.data.db.AppDatabase"

/**
 * One row or more in every table. The sets of two workouts are mixed, one is
 * missing from the middle, and the clock went back between some of them, so
 * only the order of the rows says which was logged first.
 */
private val ROWS =
    listOf(
        "INSERT INTO settings (id, bodyWeightGrams, defaultRestSeconds, unit, " +
            "nextRotationItemId) VALUES ('$SETTINGS_ID', 70000, 120, 'LBS', 'item')",
        "INSERT INTO exercise (id, name, muscle, equipment, bodyWeightSharePercent, " +
            "isCustom, hiddenAt) VALUES ('bench', 'Bench', 'chest', 'barbell', 0, 0, NULL)",
        "INSERT INTO exercise (id, name, muscle, equipment, bodyWeightSharePercent, " +
            "isCustom, hiddenAt) VALUES ('row', 'My row', 'lats', 'other', NULL, 1, 5)",
        "INSERT INTO playlist VALUES ('pull', 'Pull day', NULL)",
        "INSERT INTO playlist VALUES ('old', 'Old day', 7)",
        "INSERT INTO playlist_exercise VALUES ('entry', 'pull', 'bench', 0, 3, 8, 40000, 90)",
        "INSERT INTO playlist_exercise VALUES ('other', 'pull', 'row', 1, 4, NULL, NULL, NULL)",
        "INSERT INTO rotation_item VALUES ('item', 'pull', 0)",
        "INSERT INTO workout (id, playlistId, date, startedAt, finishedAt, volumeGrams, " +
            "usualGrams, level) VALUES " +
            "('done', 'pull', '2026-12-24', 1000, 2000, 1200000, 1100000, 'FOUR')",
        "INSERT INTO workout (id, playlistId, date, startedAt, finishedAt, volumeGrams, " +
            "usualGrams, level) VALUES " +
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

/** What version 2 added room for, on top of [ROWS]. */
private val VERSION_2_ROWS =
    listOf(
        "UPDATE settings SET exerciseListVersion = 3",
        "UPDATE logged_set SET sequence = rowid",
        "INSERT INTO workout_exercise VALUES ('listed', 'open', 'bench', 0, 3, 8, 40000, 90)",
        "INSERT INTO workout_exercise VALUES ('extra', 'open', 'row', 1, 4, NULL, NULL, NULL)"
    )

/** What version 3 added room for, on top of [VERSION_2_ROWS]. */
private val VERSION_3_ROWS =
    listOf("INSERT INTO sync_item VALUES ('WORKOUT', 'done', 2000, 0, 1)")

/** What version 4 added room for, on top of [VERSION_3_ROWS]: a warm-up beside set 1. */
private val VERSION_4_ROWS =
    listOf(
        "INSERT INTO logged_set (id, workoutId, exerciseId, setNumber, weightGrams, reps, " +
            "bodyWeightGrams, sharePercent, loggedAt, sequence, isWarmUp) VALUES " +
            "('warm', 'done', 'bench', 1, 20000, 10, 70000, 0, 1300, 9, 1)"
    )

/** What version 5 added room for, on top of [VERSION_4_ROWS]. */
private val VERSION_5_ROWS =
    listOf(
        "UPDATE exercise SET note = 'Seat 4' WHERE id = 'bench'",
        "UPDATE workout SET note = 'Slept well' WHERE id = 'done'"
    )

/** What version 6 added room for, on top of [VERSION_5_ROWS]. */
private val VERSION_6_ROWS =
    listOf(
        "UPDATE logged_set SET lbPartGrams = 20000 WHERE id = 'a'",
        "UPDATE exercise SET weightUnit = 'LBS' WHERE id = 'bench'"
    )

private const val NEW_INDEX = "index_logged_set_workoutId_exerciseId_isWarmUp_setNumber"

private fun set(id: String, workout: String, exercise: String, number: Int, loggedAt: Int) =
    "INSERT INTO logged_set (id, workoutId, exerciseId, setNumber, weightGrams, reps, " +
        "bodyWeightGrams, sharePercent, loggedAt) VALUES " +
        "('$id', '$workout', '$exercise', $number, 60000, 10, 70000, 0, $loggedAt)"

class MigrationTest {
    @get:Rule val folder = TemporaryFolder()

    private fun JsonObject.text(key: String) = getValue(key).jsonPrimitive.content

    private class Schema(version: Int) {
        private val database =
            Json.parseToJsonElement(File("$SCHEMAS/$version.json").readText())
                .jsonObject.getValue("database").jsonObject
        val version = version
        val tables = database.getValue("entities").jsonArray.map { it.jsonObject }
        val setupQueries =
            database.getValue("setupQueries").jsonArray.map { it.jsonPrimitive.content }
    }

    @Test
    fun `a version 1 database opens with every row kept`() = runTest {
        val path = folder.root.resolve("workout.db").path
        val schema = Schema(1)
        val before = connect(path) {
            create(schema)
            ROWS.forEach { execSQL(it) }
            rows(schema)
        }

        val database = open(path)
        // Room migrates and then checks the schema on the first query.
        val done = database.workoutDao().sets("done")
        val open = database.workoutDao().sets("open")
        val settings = database.settingsDao().get()
        val marks = database.syncDao().all()
        database.close()

        assertEquals(listOf("a" to 1, "c" to 2, "e" to 3), done.map { it.id to it.sequence })
        assertEquals(listOf("b" to 1, "d" to 2, "f" to 3), open.map { it.id to it.sequence })
        assertEquals(null, settings?.exerciseListVersion)
        assertEquals(emptyList<SyncItemEntity>(), marks)
        connect(path) {
            assertEquals(before, rows(schema))
            assertNoWarmUps()
            assertNoNotes()
            assertNoPartsOrUnits()
            assertPerSideOffAndNoBar()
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

    @Test
    fun `a version 2 database opens with every row kept`() = runTest {
        val path = folder.root.resolve("workout.db").path
        val schema = Schema(2)
        val before = connect(path) {
            create(schema)
            (ROWS + VERSION_2_ROWS).forEach { execSQL(it) }
            rows(schema)
        }

        val database = open(path)
        // Old data gets no marks: the first merge finds it.
        val marks = database.syncDao().all()
        database.close()

        assertEquals(emptyList<SyncItemEntity>(), marks)
        connect(path) {
            assertEquals(before, rows(schema))
            assertNoWarmUps()
            assertNoNotes()
            assertNoPartsOrUnits()
            assertPerSideOffAndNoBar()
        }
    }

    @Test
    fun `a version 3 database opens with every set a working set`() = runTest {
        val path = folder.root.resolve("workout.db").path
        val schema = Schema(3)
        val before = version3(path, schema)

        val database = open(path)
        database.workoutDao().sets("done")
        database.close()

        connect(path) {
            assertEquals(before, rows(schema))
            assertNoWarmUps()
            assertNoNotes()
            assertNoPartsOrUnits()
            assertPerSideOffAndNoBar()
            // Set 1 is taken, so only a warm-up can have that number too.
            execSQL(insert("warm", warmUp = 1))
            assertTrue(runCatching { execSQL(insert("again", warmUp = 0)) }.isFailure)
            assertTrue(runCatching { execSQL(insert("warm again", warmUp = 1)) }.isFailure)
        }
    }

    @Test
    fun `an upgrade that fails halfway leaves the database as it was`() = runTest {
        val path = folder.root.resolve("workout.db").path
        val schema = Schema(3)
        val before = version3(path, schema)
        // The last statement of the migration can't make an index with a name that is taken.
        connect(path) { execSQL("CREATE INDEX $NEW_INDEX ON logged_set (reps)") }

        val database = open(path)
        assertTrue(runCatching { database.workoutDao().sets("done") }.isFailure)
        database.close()

        connect(path) {
            assertEquals(listOf(listOf<String?>("3")), query("PRAGMA user_version"))
            assertEquals(before, rows(schema))
            execSQL("DROP INDEX $NEW_INDEX")
        }
        val again = open(path)
        val done = again.workoutDao().sets("done")
        again.close()

        assertEquals(listOf("a", "c", "e"), done.map { it.id })
        connect(path) {
            assertEquals(before, rows(schema))
            assertNoWarmUps()
            assertNoNotes()
            assertNoPartsOrUnits()
            assertPerSideOffAndNoBar()
        }
    }

    @Test
    fun `a version 4 database opens with every row kept and every note empty`() = runTest {
        val path = folder.root.resolve("workout.db").path
        val schema = Schema(4)
        val before = version4(path, schema)

        val database = open(path)
        database.workoutDao().sets("done")
        database.close()

        connect(path) {
            assertEquals(listOf(listOf<String?>("7")), query("PRAGMA user_version"))
            assertEquals(before, rows(schema))
            assertNoNotes()
            assertNoPartsOrUnits()
            assertPerSideOffAndNoBar()
        }
    }

    @Test
    fun `an upgrade that can't add the second note column adds neither`() = runTest {
        val path = folder.root.resolve("workout.db").path
        val schema = Schema(4)
        val before = version4(path, schema)
        // The second column to add is already there.
        connect(path) { execSQL("ALTER TABLE workout ADD COLUMN note TEXT") }

        val database = open(path)
        assertTrue(runCatching { database.workoutDao().sets("done") }.isFailure)
        database.close()

        connect(path) {
            assertEquals(listOf(listOf<String?>("4")), query("PRAGMA user_version"))
            assertEquals(
                emptyList<List<String?>>(),
                query("SELECT name FROM pragma_table_info('exercise') WHERE name = 'note'")
            )
            assertEquals(before, rows(schema))
            execSQL("ALTER TABLE workout DROP COLUMN note")
        }
        val again = open(path)
        val done = again.workoutDao().sets("done")
        again.close()

        assertEquals(listOf("warm", "a", "c", "e").toSet(), done.map { it.id }.toSet())
        connect(path) {
            assertEquals(before, rows(schema))
            assertNoNotes()
            assertNoPartsOrUnits()
            assertPerSideOffAndNoBar()
        }
    }

    @Test
    fun `a version 5 database opens with every row kept and no parts or units`() = runTest {
        val path = folder.root.resolve("workout.db").path
        val schema = Schema(5)
        val before = version5(path, schema)

        val database = open(path)
        database.workoutDao().sets("done")
        database.close()

        connect(path) {
            assertEquals(listOf(listOf<String?>("7")), query("PRAGMA user_version"))
            assertEquals(before, rows(schema))
            assertNoPartsOrUnits()
            assertPerSideOffAndNoBar()
        }
    }

    @Test
    fun `an upgrade that can't add the unit column adds no lb part either`() = runTest {
        val path = folder.root.resolve("workout.db").path
        val schema = Schema(5)
        val before = version5(path, schema)
        // The second column to add is already there.
        connect(path) { execSQL("ALTER TABLE exercise ADD COLUMN weightUnit TEXT") }

        val database = open(path)
        assertTrue(runCatching { database.workoutDao().sets("done") }.isFailure)
        database.close()

        connect(path) {
            assertEquals(listOf(listOf<String?>("5")), query("PRAGMA user_version"))
            assertEquals(
                emptyList<List<String?>>(),
                query(
                    "SELECT name FROM pragma_table_info('logged_set') WHERE name = 'lbPartGrams'"
                )
            )
            assertEquals(before, rows(schema))
            execSQL("ALTER TABLE exercise DROP COLUMN weightUnit")
        }
        val again = open(path)
        val done = again.workoutDao().sets("done")
        again.close()

        assertEquals(listOf("warm", "a", "c", "e").toSet(), done.map { it.id }.toSet())
        connect(path) {
            assertEquals(before, rows(schema))
            assertNoPartsOrUnits()
            assertPerSideOffAndNoBar()
        }
    }

    @Test
    fun `a version 6 database opens with every row kept, per side off and no bar`() = runTest {
        val path = folder.root.resolve("workout.db").path
        val schema = Schema(6)
        val before = version6(path, schema)

        val database = open(path)
        database.workoutDao().sets("done")
        database.close()

        connect(path) {
            assertEquals(listOf(listOf<String?>("7")), query("PRAGMA user_version"))
            assertEquals(before, rows(schema))
            assertPerSideOffAndNoBar()
        }
    }

    @Test
    fun `an upgrade that can't add the bar column adds no per-side mark either`() = runTest {
        val path = folder.root.resolve("workout.db").path
        val schema = Schema(6)
        val before = version6(path, schema)
        // The second column to add is already there.
        connect(path) { execSQL("ALTER TABLE exercise ADD COLUMN barGrams INTEGER") }

        val database = open(path)
        assertTrue(runCatching { database.workoutDao().sets("done") }.isFailure)
        database.close()

        connect(path) {
            assertEquals(listOf(listOf<String?>("6")), query("PRAGMA user_version"))
            assertEquals(
                emptyList<List<String?>>(),
                query("SELECT name FROM pragma_table_info('exercise') WHERE name = 'perSide'")
            )
            assertEquals(before, rows(schema))
            execSQL("ALTER TABLE exercise DROP COLUMN barGrams")
        }
        val again = open(path)
        again.workoutDao().sets("done")
        again.close()

        connect(path) {
            assertEquals(before, rows(schema))
            assertPerSideOffAndNoBar()
        }
    }

    private fun version6(path: String, schema: Schema) = connect(path) {
        create(schema)
        (
            ROWS + VERSION_2_ROWS + VERSION_3_ROWS + VERSION_4_ROWS + VERSION_5_ROWS +
                VERSION_6_ROWS
            )
            .forEach { execSQL(it) }
        rows(schema)
    }

    private fun SQLiteConnection.assertPerSideOffAndNoBar() = assertEquals(
        listOf(listOf<String?>("0", null)),
        query("SELECT DISTINCT perSide, barGrams FROM exercise")
    )

    private fun version5(path: String, schema: Schema) = connect(path) {
        create(schema)
        (ROWS + VERSION_2_ROWS + VERSION_3_ROWS + VERSION_4_ROWS + VERSION_5_ROWS)
            .forEach { execSQL(it) }
        rows(schema)
    }

    private fun SQLiteConnection.assertNoPartsOrUnits() {
        listOf(
            "lbPartGrams" to "logged_set",
            "weightUnit" to "exercise"
        ).forEach { (column, table) ->
            assertEquals(
                listOf(listOf<String?>(null)),
                query("SELECT DISTINCT $column FROM $table")
            )
        }
    }

    private fun version4(path: String, schema: Schema) = connect(path) {
        create(schema)
        (ROWS + VERSION_2_ROWS + VERSION_3_ROWS + VERSION_4_ROWS).forEach { execSQL(it) }
        rows(schema)
    }

    private fun SQLiteConnection.assertNoNotes() = listOf("exercise", "workout").forEach {
        assertEquals(listOf(listOf<String?>(null)), query("SELECT DISTINCT note FROM $it"))
    }

    private fun version3(path: String, schema: Schema) = connect(path) {
        create(schema)
        (ROWS + VERSION_2_ROWS + VERSION_3_ROWS).forEach { execSQL(it) }
        rows(schema)
    }

    private fun insert(id: String, warmUp: Int) =
        "INSERT INTO logged_set (id, workoutId, exerciseId, setNumber, weightGrams, reps, " +
            "bodyWeightGrams, sharePercent, loggedAt, sequence, isWarmUp) VALUES " +
            "('$id', 'done', 'bench', 1, 20000, 10, 70000, 0, 1, 9, $warmUp)"

    private fun SQLiteConnection.assertNoWarmUps() = assertEquals(
        listOf(listOf<String?>("0")),
        query("SELECT DISTINCT isWarmUp FROM logged_set")
    )

    private fun open(path: String) = Room
        .databaseBuilder<AppDatabase>(path)
        .setDriver(BundledSQLiteDriver())
        .addMigrations(*MIGRATIONS)
        .build()

    private fun <T> connect(path: String, block: SQLiteConnection.() -> T): T {
        val connection = BundledSQLiteDriver().open(path)
        return try {
            connection.block()
        } finally {
            connection.close()
        }
    }

    /** Builds the file from the schema Room exported, as that version of the app did. */
    private fun SQLiteConnection.create(schema: Schema) {
        schema.tables.forEach { table ->
            val name = table.text("tableName")
            val indices = table["indices"]?.jsonArray.orEmpty().map { it.jsonObject }
            (listOf(table) + indices).forEach {
                execSQL(it.text("createSql").replace("\${TABLE_NAME}", name))
            }
        }
        schema.setupQueries.forEach { execSQL(it) }
        execSQL("PRAGMA user_version = ${schema.version}")
    }

    /** The columns that version had, of every row of its tables. */
    private fun SQLiteConnection.rows(schema: Schema) = schema.tables.associate { table ->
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
