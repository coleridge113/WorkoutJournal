package com.luna.workoutjournal.data

import androidx.sqlite.SQLiteException
import com.luna.workoutjournal.data.db.failWhen
import com.luna.workoutjournal.data.db.rows
import com.luna.workoutjournal.domain.Exercise
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Deleting your own exercise, and what a deleted one is left out of. */
class ExerciseDeleteTest : ExerciseRepositoryFixture() {
    @Test
    fun `deleting hides it and takes it out of every playlist that isn't deleted`() = runTest {
        own("a")
        exercise("b")
        val arms = playlist()
        val back = playlist("Back")
        val gone = playlist("Gone")
        listOf(arms, back, gone).forEach {
            playlists.addExercises(it, listOf("a", "b"), emptyMap())
        }
        playlists.delete(gone)
        val before = dao.get("a")!!

        repository.deleteOwn("a")

        assertEquals(before.copy(hiddenAt = 1_000), dao.get("a"))
        assertEquals(listOf("b"), order(arms))
        assertEquals(listOf("b"), order(back))
        assertEquals(listOf("a", "b"), database.playlistDao().exercises(gone).map { it.exerciseId })
    }

    @Test
    fun `deleting a deleted or missing exercise changes nothing`() = runTest {
        own("a", hiddenAt = 1)
        val rows = database.rows()

        repository.deleteOwn("a")
        repository.deleteOwn("none")

        assertEquals(rows, database.rows())
    }

    @Test
    fun `a built-in exercise can't be deleted`() = runTest {
        exercise("a")
        playlists.addExercises(playlist(), listOf("a"), emptyMap())

        refused<IllegalArgumentException> { repository.deleteOwn("a") }
    }

    @Test
    fun `the hiding itself leaves built-in and deleted exercises as they are`() = runTest {
        exercise("a")
        own("b", hiddenAt = 1)
        val rows = database.rows()

        dao.hide("a", 5)
        dao.hide("b", 5)

        assertEquals(rows, database.rows())
    }

    private suspend fun inTwoPlaylists() {
        own("a")
        playlists.addExercises(playlist(), listOf("a"), emptyMap())
        playlists.addExercises(playlist("Back"), listOf("a"), emptyMap())
    }

    @Test
    fun `a delete whose playlist removal fails leaves every row as it was`() = runTest {
        inTwoPlaylists()
        database.failWhen("DELETE ON playlist_exercise")

        refused<SQLiteException> { repository.deleteOwn("a") }
    }

    @Test
    fun `a delete whose mark fails leaves every row as it was`() = runTest {
        inTwoPlaylists()
        database.failWhen("INSERT ON sync_item", "NEW.kind = 'PLAYLIST'")

        refused<SQLiteException> { repository.deleteOwn("a") }
    }

    @Test
    fun `the playlists with an exercise are named A to Z, deleted ones left out`() = runTest {
        own("a")
        listOf("pull day", "Arms", "Gone", "Legs").forEach {
            val id = playlist(it)
            if (it != "Legs") playlists.addExercises(id, listOf("a"), emptyMap())
            if (it == "Gone") playlists.delete(id)
        }

        assertEquals(listOf("Arms", "pull day"), repository.playlistsWith("a"))
        assertEquals(emptyList<String>(), repository.playlistsWith("none"))
    }

    @Test
    fun `one exercise can be read, deleted or not`() = runTest {
        own("a", hiddenAt = 1)

        assertEquals(
            Exercise("a", "Cabel Curl", "biceps", 0, isCustom = true),
            repository.exercise("a")
        )
        assertNull(repository.exercise("none"))
    }

    @Test
    fun `adding to a playlist skips a deleted exercise and its answer`() = runTest {
        exercise("a")
        exercise("b", share = null, hiddenAt = 1)
        exercise("c", share = null, hiddenAt = 1)
        val id = playlist()

        assertTrue(playlists.addExercises(id, listOf("b", "a", "c"), mapOf("b" to 50)))

        assertEquals(listOf("a"), order(id))
        assertNull(share("b"))
    }
}
