package com.luna.workoutjournal.data.db

import androidx.sqlite.SQLiteException
import com.luna.workoutjournal.domain.HeatLevel
import com.luna.workoutjournal.domain.WeightUnit
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class AppDatabaseTest {
    private val database = testDatabase()

    private val settings =
        SettingsEntity(
            bodyWeightGrams = 70_000,
            defaultRestSeconds = 120,
            unit = WeightUnit.LBS,
            nextRotationItemId = "item",
            exerciseListVersion = 3
        )
    private val exercise = ExerciseEntity("exercise", "Pull-up", "lats", "body only", 100)
    private val playlist = PlaylistEntity("playlist", "Pull day")
    private val playlistExercise =
        PlaylistExerciseEntity("entry", "playlist", "exercise", 0, 3, 8, 0, 90)
    private val rotationItem = RotationItemEntity("item", "playlist", 0)
    private val workoutExercise =
        WorkoutExerciseEntity("listed", "workout", "exercise", 0, 3, 8, 0, 90)
    private val workout =
        WorkoutEntity(
            id = "workout",
            playlistId = "playlist",
            date = LocalDate.of(2026, 12, 26),
            startedAt = 1_000,
            finishedAt = 2_000,
            volumeGrams = 1_680_000,
            usualGrams = 1_600_000,
            level = HeatLevel.FOUR
        )
    private val set = LoggedSetEntity("set", "workout", "exercise", 1, 0, 8, 70_000, 100, 1_500, 1)

    @After
    fun close() = database.close()

    private suspend fun insertAll() {
        database.settingsDao().save(settings)
        database.exerciseDao().insert(exercise)
        database.playlistDao().insert(playlist)
        database.playlistDao().insert(playlistExercise)
        database.rotationDao().insert(rotationItem)
        database.workoutDao().insert(workout)
        database.workoutDao().insert(workoutExercise)
        database.workoutDao().insert(set)
    }

    @Test
    fun `reads back a row of each table`() = runTest {
        insertAll()

        assertEquals(settings, database.settingsDao().get())
        assertEquals(exercise, database.exerciseDao().get("exercise"))
        assertEquals(playlist, database.playlistDao().get("playlist"))
        assertEquals(listOf(playlistExercise), database.playlistDao().exercises("playlist"))
        assertEquals(listOf(rotationItem), database.rotationDao().items())
        assertEquals(workout, database.workoutDao().get("workout"))
        assertEquals(listOf(set), database.workoutDao().sets("workout"))
        assertEquals(listOf(workoutExercise), database.workoutDao().exercises("workout"))
    }

    @Test
    fun `the marker can move before any setting was saved`() = runTest {
        database.settingsDao().moveMarker("item")

        assertEquals(SettingsEntity(nextRotationItemId = "item"), database.settingsDao().get())
    }

    @Test
    fun `moving the marker keeps the other settings`() = runTest {
        database.settingsDao().save(settings)

        database.settingsDao().moveMarker("other")

        assertEquals(settings.copy(nextRotationItemId = "other"), database.settingsDao().get())
    }

    @Test
    fun `changing the default rest or the unit keeps the other settings`() = runTest {
        database.settingsDao().save(settings)

        database.settingsDao().updateDefaultRest(120)
        database.settingsDao().updateUnit(WeightUnit.LBS)

        assertEquals(
            settings.copy(defaultRestSeconds = 120, unit = WeightUnit.LBS),
            database.settingsDao().get()
        )
    }

    @Test
    fun `refuses a duplicate set number`() = runTest {
        insertAll()

        assertThrows(SQLiteException::class.java) {
            runBlocking { database.workoutDao().insert(set.copy(id = "again")) }
        }
    }

    @Test
    fun `refuses an exercise twice in a workout`() = runTest {
        insertAll()

        assertThrows(SQLiteException::class.java) {
            runBlocking { database.workoutDao().insert(workoutExercise.copy(id = "again")) }
        }
    }

    @Test
    fun `deleting a workout deletes its sets and exercise list`() = runTest {
        insertAll()

        database.workoutDao().delete(workout)

        assertNull(database.workoutDao().get("workout"))
        assertEquals(emptyList<LoggedSetEntity>(), database.workoutDao().sets("workout"))
        assertEquals(
            emptyList<WorkoutExerciseEntity>(),
            database.workoutDao().exercises("workout")
        )
    }

    @Test
    fun `refuses to delete an exercise with sets`() = runTest {
        database.exerciseDao().insert(exercise)
        database.playlistDao().insert(playlist)
        database.workoutDao().insert(workout)
        database.workoutDao().insert(set)

        assertThrows(SQLiteException::class.java) {
            runBlocking { database.exerciseDao().delete(exercise) }
        }
    }

    @Test
    fun `refuses to delete an exercise in a workout's list`() = runTest {
        database.exerciseDao().insert(exercise)
        database.playlistDao().insert(playlist)
        database.workoutDao().insert(workout)
        database.workoutDao().insert(workoutExercise)

        assertThrows(SQLiteException::class.java) {
            runBlocking { database.exerciseDao().delete(exercise) }
        }
    }

    @Test
    fun `refuses to delete a playlist in use`() = runTest {
        database.playlistDao().insert(playlist)
        database.rotationDao().insert(rotationItem)

        assertThrows(SQLiteException::class.java) {
            runBlocking { database.playlistDao().delete(playlist) }
        }
    }
}
