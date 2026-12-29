package com.luna.workoutjournal.data.cloud

import androidx.room3.withWriteTransaction
import com.luna.workoutjournal.data.ExerciseSeeder
import com.luna.workoutjournal.data.db.ExerciseEntity
import com.luna.workoutjournal.data.db.LoggedSetEntity
import com.luna.workoutjournal.data.db.PlaylistEntity
import com.luna.workoutjournal.data.db.PlaylistExerciseEntity
import com.luna.workoutjournal.data.db.RotationItemEntity
import com.luna.workoutjournal.data.db.SETTINGS_SYNC_ID
import com.luna.workoutjournal.data.db.SettingsEntity
import com.luna.workoutjournal.data.db.SyncKind
import com.luna.workoutjournal.data.db.WorkoutEntity
import com.luna.workoutjournal.data.db.WorkoutExerciseEntity
import com.luna.workoutjournal.data.db.testDatabase
import com.luna.workoutjournal.domain.HeatLevel
import com.luna.workoutjournal.domain.WeightUnit
import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DocumentReaderTest {
    private val database = testDatabase()
    private val exercises = database.exerciseDao()
    private val playlists = database.playlistDao()
    private val workouts = database.workoutDao()
    private val settings = database.settingsDao()
    private val sync = database.syncDao()

    private val list =
        """[{"id":"pull-up","name":"Pull-up","muscle":"lats","equipment":"body only","share":100},
            {"id":"dips","name":"Dips","muscle":"chest","equipment":"body only","share":null}]"""
    private val seeder = ExerciseSeeder(database) { list }
    private val reader = DocumentReader(database, seeder)

    private val own =
        ExerciseEntity("mine", "Mine", "lats", "other", 40, isCustom = true, hiddenAt = 7)
    private val pull = PlaylistEntity("pull", "Pull")
    private val planned =
        PlaylistExerciseEntity("entry-1", "pull", "pull-up", 0, 3, null, null, null)
    private val second =
        PlaylistExerciseEntity("entry-2", "pull", "mine", 2, 4, 8, 20_000, 120)
    private val finished =
        WorkoutEntity(
            id = "done",
            playlistId = "pull",
            date = LocalDate.of(2026, 12, 1),
            startedAt = 100,
            finishedAt = 200,
            volumeGrams = 5_000,
            usualGrams = null,
            level = HeatLevel.NEW_BEST
        )
    private val today =
        WorkoutExerciseEntity("today-1", "done", "pull-up", 0, 3, null, null, null)
    private val logged =
        LoggedSetEntity("set-1", "done", "pull-up", 1, 0, 8, 80_000, 100, 150, 1)

    @After
    fun close() = database.close()

    private suspend fun fill() {
        seeder.seed()
        exercises.insert(own)
        playlists.insert(pull)
        playlists.insert(second)
        playlists.insert(planned)
        workouts.insert(finished)
        workouts.insert(today)
        workouts.insert(logged)
    }

    private suspend fun item(kind: SyncKind, id: String): CloudItem? =
        reader.read(kind, id)?.let { (parse(it) as Parsed.Item).item }

    private suspend fun ids(kind: SyncKind) =
        reader.readAll().filter { it.kind == kind }.map { it.id }

    @Test
    fun `a playlist holds its exercises in order with their plans`() = runTest {
        fill()
        sync.mark(SyncKind.PLAYLIST, "pull", now = 1_000)

        assertEquals(
            CloudItem.Playlist(pull, listOf(planned, second), 1_000),
            item(SyncKind.PLAYLIST, "pull")
        )
    }

    @Test
    fun `a deleted playlist is still copied`() = runTest {
        fill()
        playlists.hide("pull", 900)

        assertEquals(
            CloudItem.Playlist(pull.copy(hiddenAt = 900), listOf(planned, second), 0),
            item(SyncKind.PLAYLIST, "pull")
        )
        assertEquals(listOf("pull"), ids(SyncKind.PLAYLIST))
    }

    @Test
    fun `a finished workout holds its list, sets and results`() = runTest {
        fill()
        sync.mark(SyncKind.WORKOUT, "done", now = 2_000)

        assertEquals(
            CloudItem.Workout(finished, listOf(today), listOf(logged), 2_000),
            item(SyncKind.WORKOUT, "done")
        )
    }

    @Test
    fun `a deleted workout has only the common fields`() = runTest {
        sync.mark(SyncKind.WORKOUT, "gone", now = 3_000, deleted = true)

        val expected =
            CloudDocument(
                SyncKind.WORKOUT,
                "gone",
                mapOf("format" to 5L, "changedAt" to 3_000L, "deleted" to true)
            )
        assertEquals(expected, reader.read(SyncKind.WORKOUT, "gone"))
        assertEquals(listOf(expected), reader.readAll().filter { it.kind == SyncKind.WORKOUT })
    }

    @Test
    fun `an unfinished workout never appears`() = runTest {
        fill()
        workouts.insert(WorkoutEntity("open", "pull", LocalDate.of(2026, 12, 2), 300))
        // Even marked, which nothing should do.
        sync.mark(SyncKind.WORKOUT, "open", now = 1_000)

        assertNull(reader.read(SyncKind.WORKOUT, "open"))
        assertEquals(listOf("done"), ids(SyncKind.WORKOUT))
    }

    @Test
    fun `an own exercise is copied whole, hidden or not`() = runTest {
        fill()
        sync.mark(SyncKind.EXERCISE, "mine", now = 4_000)

        assertEquals(CloudItem.OwnExercise(own, 4_000), item(SyncKind.EXERCISE, "mine"))
    }

    @Test
    fun `a built-in exercise as bundled is not copied`() = runTest {
        fill()

        assertNull(reader.read(SyncKind.EXERCISE, "pull-up"))
        assertNull(reader.read(SyncKind.EXERCISE, "dips"))
        assertEquals(listOf("mine"), ids(SyncKind.EXERCISE))
    }

    @Test
    fun `a built-in exercise with another share is copied as its share`() = runTest {
        fill()
        exercises.setShare("pull-up", 90)
        exercises.setShare("dips", 100)

        assertEquals(
            CloudItem.BuiltInExercise("pull-up", 90, null, null, 0),
            item(SyncKind.EXERCISE, "pull-up")
        )
        assertEquals(setOf("mine", "pull-up", "dips"), ids(SyncKind.EXERCISE).toSet())
    }

    @Test
    fun `a share put back to the bundled one is still copied once marked`() = runTest {
        fill()
        sync.mark(SyncKind.EXERCISE, "pull-up", now = 5_000)

        assertEquals(
            CloudItem.BuiltInExercise("pull-up", 100, null, null, 5_000),
            item(SyncKind.EXERCISE, "pull-up")
        )
        assertEquals(setOf("mine", "pull-up"), ids(SyncKind.EXERCISE).toSet())
    }

    @Test
    fun `a built-in exercise with only a note is a document`() = runTest {
        fill()
        exercises.update(checkNotNull(exercises.get("pull-up")).copy(note = "Seat 4"))

        assertEquals(
            CloudItem.BuiltInExercise("pull-up", 100, "Seat 4", null, 0),
            item(SyncKind.EXERCISE, "pull-up")
        )
        assertEquals(setOf("mine", "pull-up"), ids(SyncKind.EXERCISE).toSet())
    }

    @Test
    fun `a built-in exercise with only a unit is a document`() = runTest {
        fill()
        val saved = checkNotNull(exercises.get("pull-up"))
        exercises.update(saved.copy(weightUnit = WeightUnit.LBS))

        assertEquals(
            CloudItem.BuiltInExercise("pull-up", 100, null, WeightUnit.LBS, 0),
            item(SyncKind.EXERCISE, "pull-up")
        )
        assertEquals(setOf("mine", "pull-up"), ids(SyncKind.EXERCISE).toSet())
    }

    @Test
    fun `a unit set back to the app's is still copied once marked`() = runTest {
        fill()
        val saved = checkNotNull(exercises.get("pull-up"))
        exercises.update(saved.copy(weightUnit = WeightUnit.LBS))
        exercises.update(saved)
        sync.mark(SyncKind.EXERCISE, "pull-up", now = 5_000)

        assertEquals(
            CloudItem.BuiltInExercise("pull-up", 100, null, null, 5_000),
            item(SyncKind.EXERCISE, "pull-up")
        )
    }

    @Test
    fun `a built-in exercise per side or with a picked bar is a document`() = runTest {
        fill()
        val saved = checkNotNull(exercises.get("pull-up"))
        exercises.update(saved.copy(perSide = true))

        assertEquals(
            CloudItem.BuiltInExercise("pull-up", 100, null, null, 0, perSide = true),
            item(SyncKind.EXERCISE, "pull-up")
        )

        exercises.update(saved.copy(barGrams = 0))

        assertEquals(
            CloudItem.BuiltInExercise("pull-up", 100, null, null, 0, barGrams = 0),
            item(SyncKind.EXERCISE, "pull-up")
        )
        assertEquals(setOf("mine", "pull-up"), ids(SyncKind.EXERCISE).toSet())
    }

    @Test
    fun `the settings hold the rotation and what is next`() = runTest {
        fill()
        val first = RotationItemEntity("place-1", "pull", 1)
        val again = RotationItemEntity("place-2", "pull", 3)
        database.rotationDao().insert(again)
        database.rotationDao().insert(first)
        settings.save(
            SettingsEntity(
                bodyWeightGrams = 80_000,
                defaultRestSeconds = 60,
                unit = WeightUnit.LBS,
                nextRotationItemId = "place-2",
                exerciseListVersion = 1
            )
        )
        sync.mark(SyncKind.SETTINGS, SETTINGS_SYNC_ID, now = 6_000)

        assertEquals(
            CloudItem.Settings(80_000, 60, WeightUnit.LBS, listOf(first, again), "place-2", 6_000),
            item(SyncKind.SETTINGS, SETTINGS_SYNC_ID)
        )
    }

    @Test
    fun `settings never saved are the defaults, and seeding changes nothing`() = runTest {
        val before = reader.read(SyncKind.SETTINGS, SETTINGS_SYNC_ID)

        seeder.seed()

        assertEquals(before, reader.read(SyncKind.SETTINGS, SETTINGS_SYNC_ID))
        assertEquals(
            CloudItem.Settings(null, 90, WeightUnit.KG, emptyList(), null, 0),
            item(SyncKind.SETTINGS, SETTINGS_SYNC_ID)
        )
    }

    @Test
    fun `reads all of it, each as when read alone`() = runTest {
        fill()

        val all = reader.readAll()

        assertEquals(
            setOf(
                SyncKind.PLAYLIST to "pull",
                SyncKind.WORKOUT to "done",
                SyncKind.EXERCISE to "mine",
                SyncKind.SETTINGS to SETTINGS_SYNC_ID
            ),
            all.map { it.kind to it.id }.toSet()
        )
        assertEquals(4, all.size)
        all.forEach { assertEquals(it, reader.read(it.kind, it.id)) }
    }

    @Test
    fun `each of several keeps its own rows, in order`() = runTest {
        fill()
        val push = PlaylistEntity("push", "Push")
        playlists.insert(push)
        playlists.insert(PlaylistExerciseEntity("entry-3", "push", "dips", 1, 3))
        playlists.insert(PlaylistExerciseEntity("entry-4", "push", "mine", 0, 3))
        workouts.insert(finished.copy(id = "older", playlistId = "push"))
        workouts.insert(WorkoutExerciseEntity("today-2", "older", "dips", 1, 3))
        workouts.insert(WorkoutExerciseEntity("today-3", "older", "mine", 0, 3))
        workouts.insert(
            LoggedSetEntity("set-2", "older", "dips", 2, 0, 8, 80_000, 100, 150, sequence = 2)
        )
        workouts.insert(
            LoggedSetEntity("set-3", "older", "dips", 1, 0, 8, 80_000, 100, 150, sequence = 1)
        )

        val all = reader.readAll()

        assertEquals(6, all.size)
        all.forEach { assertEquals(reader.read(it.kind, it.id), it) }
    }

    @Test
    fun `a missing item has no document`() = runTest {
        assertNull(reader.read(SyncKind.PLAYLIST, "none"))
        assertNull(reader.read(SyncKind.WORKOUT, "none"))
        assertNull(reader.read(SyncKind.EXERCISE, "none"))
        assertNull(reader.read(SyncKind.SETTINGS, "none"))
    }

    @Test
    fun `reads inside a write transaction, as the merge does`() = runTest {
        fill()

        val all = database.withWriteTransaction { reader.readAll() }

        assertEquals(reader.readAll(), all)
    }
}
