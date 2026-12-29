package com.luna.workoutjournal.data

import com.luna.workoutjournal.data.db.ExerciseEntity
import com.luna.workoutjournal.data.db.rows
import com.luna.workoutjournal.data.db.testDatabase
import java.io.File
import java.time.Instant
import kotlinx.coroutines.flow.first
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

/** The exercise and playlist repositories over one database. */
abstract class ExerciseRepositoryFixture {
    protected val database = testDatabase()
    protected val dao = database.exerciseDao()
    protected val asset = File("src/main/assets/exercises.json").readText()
    protected val seeder = ExerciseSeeder(database) { asset }
    protected val playlists =
        RoomPlaylistRepository(database, seeder) { Instant.parse("2026-12-26T10:00:00Z") }
    protected val repository =
        RoomExerciseRepository(database, seeder) { Instant.ofEpochMilli(1_000) }

    @After
    fun close() = database.close()

    protected suspend fun playlist(name: String = "Arms") =
        (playlists.create(name) as CreateResult.Created).id

    protected suspend fun exercise(id: String, share: Int? = 0, hiddenAt: Long? = null) =
        dao.insert(
            ExerciseEntity(id, "Exercise $id", "biceps", "cable", share, hiddenAt = hiddenAt)
        )

    protected suspend fun entries(playlistId: String) =
        playlists.playlist(playlistId).first()!!.exercises

    protected suspend fun order(playlistId: String) = entries(playlistId).map { it.exerciseId }

    protected suspend fun share(exerciseId: String) = dao.get(exerciseId)!!.bodyWeightSharePercent

    protected suspend fun own(id: String, name: String = "Cabel Curl", hiddenAt: Long? = null) =
        dao.insert(
            ExerciseEntity(id, name, "biceps", "other", 0, isCustom = true, hiddenAt = hiddenAt)
        )

    /** Fails [call] with [T] and checks that no row changed. */
    protected suspend inline fun <reified T : Throwable> refused(call: () -> Unit) {
        val rows = database.rows()
        val failure = runCatching { call() }.exceptionOrNull()
        assertTrue("$failure", failure is T)
        assertEquals(rows, database.rows())
    }
}
