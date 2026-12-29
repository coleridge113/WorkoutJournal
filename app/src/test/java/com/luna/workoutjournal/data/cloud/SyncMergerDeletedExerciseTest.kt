package com.luna.workoutjournal.data.cloud

import com.luna.workoutjournal.data.db.LoggedSetEntity
import com.luna.workoutjournal.data.db.SyncKind
import com.luna.workoutjournal.data.db.WorkoutEntity
import com.luna.workoutjournal.data.db.WorkoutExerciseEntity
import com.luna.workoutjournal.data.db.failWhen
import com.luna.workoutjournal.data.db.rows
import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Merging an exercise deleted on the phone or in the cloud. */
class SyncMergerDeletedExerciseTest : SyncMergerFixture() {
    /** An own exercise "curl", deleted at [changedAt]. */
    private fun deleted(changedAt: Long = 100) = own("curl", changedAt = changedAt, hiddenAt = 50)

    private suspend fun entryIds(playlistId: String) =
        playlists.exercises(playlistId).map { it.exerciseId }

    private suspend fun hidden(exerciseId: String) = exercises.get(exerciseId)!!.hiddenAt != null

    private suspend fun inCloudNow(kind: SyncKind, id: String) =
        (parse(cloud.accounts.getValue("ana").getValue(kind to id)) as Parsed.Item).item

    private val pull = SyncKind.PLAYLIST to "pull"
    private val curl = SyncKind.EXERCISE to "curl"

    @Test
    fun `an exercise deleted here stays deleted over an older cloud copy`() = runTest {
        onPhone(deleted(changedAt = 200), playlist("pull", changedAt = 200))
        inCloud(own("curl"), playlist("pull", exercises = listOf("bench", "curl")))
        mergedBefore()

        merged()

        assertTrue(hidden("curl"))
        assertEquals(listOf("bench"), entryIds("pull"))
        assertEquals(setOf(curl, pull), pending() - settingsKey)
    }

    @Test
    fun `one edited later elsewhere comes back, in no playlist`() = runTest {
        onPhone(deleted(changedAt = 200), playlist("pull", changedAt = 200))
        inCloud(
            own("curl", changedAt = 300),
            playlist("pull", exercises = listOf("bench", "curl"))
        )

        merged()

        assertEquals(false, hidden("curl"))
        assertEquals(listOf("bench"), entryIds("pull"))
        assertEquals(false, isPending(SyncKind.EXERCISE, "curl"))
    }

    @Test
    fun `one edited later elsewhere is in a playlist also changed later`() = runTest {
        onPhone(deleted(changedAt = 200), playlist("pull", changedAt = 200))
        inCloud(
            own("curl", changedAt = 300),
            playlist("pull", changedAt = 300, exercises = listOf("bench", "curl"))
        )

        merged()

        assertEquals(false, hidden("curl"))
        assertEquals(listOf("bench", "curl"), entryIds("pull"))
        assertEquals(false, isPending(SyncKind.PLAYLIST, "pull"))
        assertEquals(false, isPending(SyncKind.EXERCISE, "curl"))
    }

    /** After a merge that cleaned [playlistId]: it goes up, and then nothing changes. */
    private suspend fun cleanedAndGoesUp(playlistId: String, left: List<String>) {
        assertEquals(left, entryIds(playlistId))
        assertTrue(isPending(SyncKind.PLAYLIST, playlistId))
        upload()
        val there = inCloudNow(SyncKind.PLAYLIST, playlistId) as CloudItem.Playlist
        assertEquals(left, there.exercises.map { it.exerciseId })
        val rows = database.rows()

        merged()

        assertEquals(rows, database.rows())
    }

    @Test
    fun `a newer cloud playlist loses a deleted exercise, and goes up`() = runTest {
        onPhone(deleted(changedAt = 200), playlist("pull", changedAt = 200))
        inCloud(
            own("curl"),
            playlist("pull", changedAt = 300, exercises = listOf("curl", "bench"))
        )

        merged()

        cleanedAndGoesUp("pull", listOf("bench"))
    }

    @Test
    fun `a playlist only on the phone loses one deleted in the cloud`() = runTest {
        onPhone(own("curl"), playlist("pull", exercises = listOf("bench", "curl")))
        inCloud(deleted(changedAt = 300))

        merged()

        assertTrue(hidden("curl"))
        cleanedAndGoesUp("pull", listOf("bench"))
    }

    @Test
    fun `a playlist both have alike loses one deleted in the cloud`() = runTest {
        val same = playlist("pull", exercises = listOf("bench", "curl"))
        onPhone(own("curl"), same)
        inCloud(deleted(changedAt = 300), same)

        merged()

        cleanedAndGoesUp("pull", listOf("bench"))
    }

    @Test
    fun `cleaning up takes nothing else`() = runTest {
        val all = listOf("bench", "curl", "pullup")
        val gone = playlist("gone", exercises = all, hiddenAt = 5)
        val other = playlist("push", exercises = listOf("pullup", "row"))
        val done = workout("done", exerciseId = "curl")
        onPhone(own("curl"), own("row"), playlist("pull", exercises = all), other, gone, done)
        workouts.insert(WorkoutEntity("open", "pull", LocalDate.of(2026, 12, 2), 300))
        workouts.insert(WorkoutExerciseEntity("open-curl", "open", "curl", 0, 3, 8))
        workouts.insert(LoggedSetEntity("open-1", "open", "curl", 1, 40_000, 8, 0, 0, 300, 1))
        inCloud(
            deleted(changedAt = 300),
            own("row"),
            playlist("pull", exercises = all),
            other,
            gone,
            done
        )
        val kept = playlists.allExercises().filterNot {
            it.playlistId == "pull" && it.exerciseId == "curl"
        }
        val history = database.rows().filter {
            it.startsWith("workout") || it.startsWith("logged_set ")
        }

        merged()

        assertEquals(kept, playlists.allExercises())
        assertEquals(
            history,
            database.rows().filter {
                it.startsWith("workout") || it.startsWith("logged_set ")
            }
        )
        assertEquals(setOf(pull), pending().filter { it.first == SyncKind.PLAYLIST }.toSet())
    }

    @Test
    fun `an unfinished workout keeps one deleted elsewhere`() = runTest {
        onPhone(own("curl"), playlist("pull", exercises = listOf("bench", "curl")))
        workouts.insert(WorkoutEntity("open", "pull", LocalDate.of(2026, 12, 2), 300))
        workouts.insert(WorkoutExerciseEntity("open-curl", "open", "curl", 0, 3, 8))
        workouts.insert(LoggedSetEntity("open-1", "open", "curl", 1, 40_000, 8, 0, 0, 300, 1))
        inCloud(
            deleted(changedAt = 300),
            playlist("pull", changedAt = 300, exercises = listOf("bench"))
        )
        val open = openRows()

        merged()

        assertTrue(hidden("curl"))
        assertEquals(open, openRows())
    }

    @Test
    fun `an empty phone gets the workouts of a deleted exercise`() = runTest {
        val done = workout("done", exerciseId = "curl")
        inCloud(deleted(), playlist("pull"), done)

        merged()

        assertTrue(hidden("curl"))
        assertEquals(done, phoneWorkout("done"))
    }

    @Test
    fun `one that came back gives the new one its name, numbered`() = runTest {
        onPhone(deleted(changedAt = 200), own("new", "curl", changedAt = 200))
        inCloud(own("curl", changedAt = 300))

        merged()

        assertEquals("curl", exercises.get("curl")!!.name)
        assertEquals("curl (2)", exercises.get("new")!!.name)
    }

    @Test
    fun `one that came back and its namesake, both in the cloud, stay alike`() = runTest {
        onPhone(deleted(changedAt = 200), own("new", "curl", changedAt = 200))
        inCloud(own("curl", changedAt = 300), own("new", "curl", changedAt = 200))

        merged()

        assertEquals("curl", exercises.get("curl")!!.name)
        assertEquals("curl", exercises.get("new")!!.name)
    }

    @Test
    fun `an edit that brings one back over its namesake is numbered`() = runTest {
        onPhone(own("curl", changedAt = 300))
        inCloud(deleted(changedAt = 200), own("new", "curl", changedAt = 200))

        merged()

        assertEquals(false, hidden("curl"))
        assertEquals("curl (2)", exercises.get("curl")!!.name)
        assertEquals("curl", exercises.get("new")!!.name)
        assertTrue(isPending(SyncKind.EXERCISE, "curl"))
    }

    /** Only the cleaning up writes to the playlist here. */
    private suspend fun somethingToCleanUp() {
        val same = playlist("pull", exercises = listOf("bench", "curl"))
        onPhone(own("curl"), same)
        inCloud(deleted(changedAt = 300), same)
    }

    @Test
    fun `a clean-up that fails leaves every table as it was`() = runTest {
        somethingToCleanUp()
        database.failWhen("DELETE ON playlist_exercise")

        stops(MergeResult.Failed)
    }

    @Test
    fun `a clean-up whose mark fails leaves every table as it was`() = runTest {
        somethingToCleanUp()
        database.failWhen("INSERT ON sync_item", "NEW.kind = 'PLAYLIST'")

        stops(MergeResult.Failed)
    }
}
