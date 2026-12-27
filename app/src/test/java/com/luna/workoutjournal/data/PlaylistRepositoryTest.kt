package com.luna.workoutjournal.data

import androidx.room3.useWriterConnection
import androidx.sqlite.SQLiteException
import com.luna.workoutjournal.data.db.ExerciseEntity
import com.luna.workoutjournal.data.db.LoggedSetEntity
import com.luna.workoutjournal.data.db.PlaylistExerciseEntity
import com.luna.workoutjournal.data.db.RotationItemEntity
import com.luna.workoutjournal.data.db.WorkoutEntity
import com.luna.workoutjournal.data.db.testDatabase
import com.luna.workoutjournal.domain.NameCheck
import com.luna.workoutjournal.domain.Plan
import com.luna.workoutjournal.domain.PlaylistSummary
import com.luna.workoutjournal.domain.StarterPlaylists
import java.io.File
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistRepositoryTest {
    private val database = testDatabase()
    private val asset = File("src/main/assets/exercises.json").readText()
    private val seeder = ExerciseSeeder(database) { asset }
    private val now = Instant.parse("2026-12-26T10:00:00Z")
    private val repository = RoomPlaylistRepository(database, seeder) { now }

    @After
    fun close() = database.close()

    private suspend fun create(name: String) = (repository.create(name) as CreateResult.Created).id

    private suspend fun names() = repository.playlists.first().map { it.name }

    /** The rotation's names, with a star on the next one. */
    private suspend fun rotation() = repository.rotation.first().map {
        if (it.isNext) "${it.playlistName}*" else it.playlistName
    }

    private suspend fun next() = database.settingsDao().get()?.nextRotationItemId

    private suspend fun repeatInRotation(playlistId: String, position: Int) =
        database.rotationDao().insert(RotationItemEntity("again$position", playlistId, position))

    /** A playlist holding exercises "a", "b" and "c", each with a rest time. */
    private suspend fun filled(): String {
        val id = create("Arms")
        listOf("a", "b", "c").forEachIndexed { position, exercise ->
            database.exerciseDao().insert(
                ExerciseEntity(exercise, "Exercise $exercise", "biceps", "cable", 0)
            )
            database.playlistDao().insert(
                PlaylistExerciseEntity(
                    "entry-$exercise",
                    id,
                    exercise,
                    position,
                    plannedSets = 3,
                    plannedReps = 10,
                    restSeconds = 60
                )
            )
        }
        return id
    }

    private suspend fun entries(playlistId: String) =
        repository.playlist(playlistId).first()!!.exercises

    private suspend fun order(playlistId: String) = entries(playlistId).map { it.exerciseId }

    private suspend fun failWhen(event: String, condition: String) = database.useWriterConnection {
        it.usePrepared(
            "CREATE TRIGGER fail BEFORE $event WHEN $condition " +
                "BEGIN SELECT RAISE(ABORT, 'no'); END"
        ) { statement -> statement.step() }
    }

    @Test
    fun `a new playlist is empty, listed and in the rotation`() = runTest {
        val id = create("  Arms ")

        assertEquals(
            listOf(PlaylistSummary(id, "Arms", 0, inRotation = true)),
            repository.playlists.first()
        )
        assertEquals(PlaylistDetail(id, "Arms", emptyList()), repository.playlist(id).first())
    }

    @Test
    fun `a bad or taken name creates nothing`() = runTest {
        create("Arms")

        assertEquals(CreateResult.Refused(NameCheck.Blank), repository.create("  "))
        assertEquals(
            CreateResult.Refused(NameCheck.TooLong),
            repository.create("a".repeat(41))
        )
        assertEquals(CreateResult.Refused(NameCheck.Taken("Arms")), repository.create("ARMS"))
        assertEquals(listOf("Arms"), names())
        assertEquals(listOf("Arms*"), rotation())
    }

    @Test
    fun `rename saves the trimmed name`() = runTest {
        val id = create("Arms")

        assertEquals(NameCheck.Ok("Back"), repository.rename(id, " Back "))

        assertEquals(listOf("Back"), names())
        assertEquals(listOf("Back*"), rotation())
    }

    @Test
    fun `rename can change only the capitals`() = runTest {
        val id = create("arms")

        assertEquals(NameCheck.Ok("Arms"), repository.rename(id, "Arms"))
        assertEquals(listOf("Arms"), names())
    }

    @Test
    fun `rename refuses another playlist's name`() = runTest {
        create("Arms")
        val id = create("Back")

        assertEquals(NameCheck.Taken("Arms"), repository.rename(id, "arms"))
        assertEquals(NameCheck.Blank, repository.rename(id, ""))
        assertEquals(listOf("Arms", "Back"), names())
    }

    @Test
    fun `a deleted playlist's name can be used again`() = runTest {
        val old = create("Arms")
        val other = create("Back")
        repository.delete(old)

        assertEquals(NameCheck.Ok("Arms"), repository.rename(other, "Arms"))
        repository.delete(other)
        assertTrue(repository.create("arms") is CreateResult.Created)
    }

    @Test
    fun `the first playlist is next and the second joins the end`() = runTest {
        create("Arms")
        assertEquals(listOf("Arms*"), rotation())

        create("Back")

        assertEquals(listOf("Arms*", "Back"), rotation())
    }

    @Test
    fun `playlists are in rotation order, then the others A to Z`() = runTest {
        val zebra = create("Zebra")
        create("Yak")
        val cow = create("cow")
        val bee = create("Bee")
        database.useWriterConnection {
            it.usePrepared(
                "DELETE FROM rotation_item WHERE playlistId IN ('$cow', '$bee')"
            ) { statement -> statement.step() }
        }
        // Only the first place of a repeated playlist counts.
        repeatInRotation(zebra, 10)

        assertEquals(listOf("Zebra", "Yak", "Bee", "cow"), names())
        assertEquals(
            listOf(true, true, false, false),
            repository.playlists.first().map { it.inRotation }
        )
    }

    @Test
    fun `deleting the next playlist makes the following one next`() = runTest {
        val arms = create("Arms")
        create("Back")
        create("Core")

        repository.delete(arms)

        assertEquals(listOf("Back*", "Core"), rotation())
        assertEquals(listOf("Back", "Core"), names())
    }

    @Test
    fun `deleting another playlist leaves next alone`() = runTest {
        create("Arms")
        val back = create("Back")
        val before = next()

        repository.delete(back)

        assertEquals(before, next())
        assertEquals(listOf("Arms*"), rotation())
    }

    @Test
    fun `deleting a repeated playlist removes every place`() = runTest {
        val arms = create("Arms")
        create("Back")
        repeatInRotation(arms, 2)
        database.settingsDao().moveMarker("again2")
        repeatInRotation(arms, 3)

        repository.delete(arms)

        assertEquals(listOf("Back*"), rotation())
    }

    @Test
    fun `deleting the only playlist empties the rotation`() = runTest {
        val arms = create("Arms")

        repository.delete(arms)

        assertEquals(emptyList<String>(), rotation())
        assertEquals(emptyList<String>(), names())
        assertNull(next())
        assertNull(repository.playlist(arms).first())
        assertEquals(now.toEpochMilli(), database.playlistDao().get(arms)!!.hiddenAt)
    }

    @Test
    fun `a playlist created after deleting them all is next`() = runTest {
        val arms = create("Arms")
        val back = create("Back")
        repository.delete(arms)
        repository.delete(back)

        create("Core")

        assertEquals(listOf("Core*"), rotation())
    }

    @Test
    fun `a delete that fails partway changes nothing`() = runTest {
        val arms = create("Arms")
        create("Back")
        failWhen("UPDATE ON settings", "1")

        val failure = runCatching { repository.delete(arms) }.exceptionOrNull()

        assertEquals(SQLiteException::class.java, failure?.javaClass)
        assertEquals(listOf("Arms*", "Back"), rotation())
        assertEquals(listOf("Arms", "Back"), names())
    }

    @Test
    fun `deleting a playlist keeps its finished workouts`() = runTest {
        val arms = create("Arms")
        val workout =
            WorkoutEntity(
                id = "workout",
                playlistId = arms,
                date = LocalDate.of(2026, 12, 25),
                startedAt = 1,
                finishedAt = 2,
                volumeGrams = 500
            )
        database.workoutDao().insert(workout)

        repository.delete(arms)

        assertEquals(workout, database.workoutDao().get("workout"))
    }

    @Test
    fun `filled starters on an empty database`() = runTest {
        assertTrue(repository.createStarters(filled = true))

        assertEquals(listOf("Push day", "Pull day", "Leg day"), names())
        assertEquals(listOf("Push day*", "Pull day", "Leg day"), rotation())
        repository.playlists.first().zip(StarterPlaylists.playlists).forEach { (saved, starter) ->
            val entries = entries(saved.id)
            assertEquals(starter.exerciseIds, entries.map { it.exerciseId })
            assertEquals(List(5) { Plan() }, entries.map { it.plan })
            assertEquals(5, saved.exerciseCount)
        }
    }

    @Test
    fun `empty starters need no exercise list`() = runTest {
        assertTrue(repository.createStarters(filled = false))

        assertEquals(listOf("Push day*", "Pull day", "Leg day"), rotation())
        assertEquals(listOf(0, 0, 0), repository.playlists.first().map { it.exerciseCount })
        assertEquals(0, database.exerciseDao().count())
    }

    @Test
    fun `starters asked for twice give three playlists`() = runTest {
        repository.createStarters(filled = true)

        assertFalse(repository.createStarters(filled = true))
        assertFalse(repository.createStarters(filled = false))

        assertEquals(3, names().size)
        assertEquals(3, rotation().size)
    }

    @Test
    fun `starters are refused beside your own playlist, not a deleted one`() = runTest {
        val arms = create("Arms")

        assertFalse(repository.createStarters(filled = false))
        assertEquals(listOf("Arms"), names())

        repository.delete(arms)
        assertTrue(repository.createStarters(filled = false))
    }

    @Test
    fun `starters that fail partway leave nothing`() = runTest {
        failWhen("INSERT ON playlist_exercise", "(SELECT COUNT(*) FROM playlist_exercise) = 7")

        val failure = runCatching { repository.createStarters(filled = true) }.exceptionOrNull()

        assertEquals(SQLiteException::class.java, failure?.javaClass)
        assertEquals(emptyList<String>(), names())
        assertEquals(emptyList<String>(), rotation())
        assertNull(next())
    }

    @Test
    fun `orders saved on top of each other land in the order they were made`() = runTest {
        val id = filled()
        val orders = listOf(listOf("a", "b", "c"), listOf("c", "a", "b"), listOf("b", "c", "a"))

        repeat(100) { round ->
            // Started in turn from one thread, as two quick drags are.
            coroutineScope {
                repeat(3) { drag ->
                    launch(start = CoroutineStart.UNDISPATCHED) {
                        repository.reorder(id, orders[(round + drag) % 3])
                    }
                }
            }

            assertEquals(orders[(round + 2) % 3], order(id))
        }
    }

    @Test
    fun `reorder saves the given order`() = runTest {
        val id = filled()

        repository.reorder(id, listOf("c", "a", "b"))

        assertEquals(listOf("c", "a", "b"), order(id))
    }

    @Test
    fun `reorder puts exercises not listed at the end in their old order`() = runTest {
        val id = filled()

        repository.reorder(id, listOf("c"))

        assertEquals(listOf("c", "a", "b"), order(id))
    }

    @Test
    fun `reorder ignores unknown and repeated ids`() = runTest {
        val id = filled()

        repository.reorder(id, listOf("missing", "b", "b", "a"))

        assertEquals(listOf("b", "a", "c"), order(id))
        assertEquals(3, database.playlistDao().exercises(id).size)
    }

    @Test
    fun `reorder works after a removal`() = runTest {
        val id = filled()

        repository.removeExercise(id, "b")
        assertEquals(listOf("a", "c"), order(id))
        assertEquals(2, repository.playlists.first().single().exerciseCount)

        repository.reorder(id, listOf("c", "b", "a"))
        assertEquals(listOf("c", "a"), order(id))
    }

    @Test
    fun `a reorder that fails partway changes nothing`() = runTest {
        val id = filled()
        failWhen("UPDATE ON playlist_exercise", "NEW.exerciseId = 'b'")

        val failure = runCatching { repository.reorder(id, listOf("c", "a", "b")) }
            .exceptionOrNull()

        assertEquals(SQLiteException::class.java, failure?.javaClass)
        assertEquals(listOf("a", "b", "c"), order(id))
    }

    @Test
    fun `a saved plan is read back with its rest`() = runTest {
        val id = filled()
        val plan = Plan(sets = 5, reps = 8, weightGrams = 62_500, restSeconds = 120)

        repository.savePlan(id, "b", plan)
        repository.reorder(id, listOf("b", "a", "c"))

        assertEquals(
            PlaylistEntry("b", "Exercise b", 0, plan),
            entries(id).first()
        )
        assertEquals(Plan(restSeconds = 60), entries(id)[1].plan)
        assertEquals(
            listOf(120, 60, 60),
            database.playlistDao().exercises(id).map { it.restSeconds }
        )

        repository.savePlan(id, "b", plan.copy(weightGrams = null, restSeconds = null))
        assertNull(entries(id).first().plan.weightGrams)
        assertNull(entries(id).first().plan.restSeconds)
    }

    @Test
    fun `the rotation says which playlist each place holds and how full it is`() = runTest {
        val arms = filled()
        val core = create("Core")
        repeatInRotation(arms, 2)

        val entries = repository.rotation.first()

        assertEquals(listOf(arms, core, arms), entries.map { it.playlistId })
        assertEquals(listOf(3, 0, 3), entries.map { it.exerciseCount })
    }

    private suspend fun openWorkout(playlistId: String, sets: Int) {
        database.workoutDao().insert(
            WorkoutEntity("open", playlistId, LocalDate.of(2026, 12, 26), startedAt = 1)
        )
        repeat(sets) {
            database.workoutDao().insert(
                LoggedSetEntity("set$it", "open", "a", it + 1, 10_000, 8, 0, 0, 1, it + 1)
            )
        }
    }

    @Test
    fun `a playlist with sets in an unfinished workout can't be deleted`() = runTest {
        val id = filled()
        openWorkout(id, sets = 1)

        assertFalse(repository.delete(id))

        assertEquals(listOf("Arms"), names())
        assertEquals(listOf("Arms*"), rotation())
        assertEquals(1, database.workoutDao().sets("open").size)
    }

    @Test
    fun `deleting drops its unfinished workout without sets`() = runTest {
        val id = filled()
        openWorkout(id, sets = 0)

        assertTrue(repository.delete(id))

        assertNull(database.workoutDao().open())
        assertEquals(emptyList<String>(), names())
    }

    @Test
    fun `another playlist's unfinished workout doesn't stop a delete`() = runTest {
        val id = filled()
        val other = create("Back")
        openWorkout(id, sets = 1)

        assertTrue(repository.delete(other))

        assertEquals(listOf("Arms"), names())
        assertEquals(1, database.workoutDao().sets("open").size)
    }

    @Test
    fun `deleting what is already gone succeeds`() = runTest {
        val id = create("Arms")

        assertTrue(repository.delete(id))
        assertTrue(repository.delete(id))
        assertTrue(repository.delete("nothing"))
    }

    @Test
    fun `a delete that fails keeps the empty workout too`() = runTest {
        val id = filled()
        openWorkout(id, sets = 0)
        failWhen("UPDATE ON settings", "1")

        val failure = runCatching { repository.delete(id) }.exceptionOrNull()

        assertEquals(SQLiteException::class.java, failure?.javaClass)
        assertEquals("open", database.workoutDao().open()?.id)
    }

    private suspend fun places() = repository.rotation.first().map { it.itemId }

    /** Push, Pull and Legs in the rotation, Push next. */
    private suspend fun three() = listOf("Push", "Pull", "Legs").map { create(it) }

    @Test
    fun `adding puts a place at the end and repeats are allowed`() = runTest {
        val (push) = three()

        repository.addToRotation(push)

        assertEquals(listOf("Push*", "Pull", "Legs", "Push"), rotation())
        assertEquals(4, places().toSet().size)
    }

    @Test
    fun `adding to an empty rotation makes it next`() = runTest {
        val push = create("Push")
        repository.removeFromRotation(places().single())

        repository.addToRotation(push)

        assertEquals(listOf("Push*"), rotation())
    }

    @Test
    fun `adding after a removal in the middle still goes last`() = runTest {
        val (push) = three()
        repository.removeFromRotation(places()[1])

        repository.addToRotation(push)

        assertEquals(listOf("Push*", "Legs", "Push"), rotation())
    }

    @Test
    fun `a deleted playlist can't be added`() = runTest {
        val (_, pull) = three()
        repository.delete(pull)

        repository.addToRotation(pull)
        repository.addToRotation("nothing")

        assertEquals(listOf("Push*", "Legs"), rotation())
    }

    @Test
    fun `removing the next place makes the one after it next`() = runTest {
        three()

        repository.removeFromRotation(places()[0])

        assertEquals(listOf("Pull*", "Legs"), rotation())
    }

    @Test
    fun `removing the last place while next makes the first next`() = runTest {
        three()
        repository.makeNext(places()[2])

        repository.removeFromRotation(places()[2])

        assertEquals(listOf("Push*", "Pull"), rotation())
    }

    @Test
    fun `removing another place keeps what is next`() = runTest {
        three()

        repository.removeFromRotation(places()[2])

        assertEquals(listOf("Push*", "Pull"), rotation())
    }

    @Test
    fun `removing the only place leaves nothing next`() = runTest {
        val push = create("Push")

        repository.removeFromRotation(places().single())

        assertEquals(emptyList<String>(), rotation())
        assertNull(next())
        assertEquals(listOf("Push"), names())
        assertFalse(repository.playlists.first().single { it.id == push }.inRotation)
    }

    @Test
    fun `removing one copy of a repeat leaves the other`() = runTest {
        val (push) = three()
        repository.addToRotation(push)
        repository.makeNext(places()[3])

        repository.removeFromRotation(places()[0])

        assertEquals(listOf("Pull", "Legs", "Push*"), rotation())
    }

    @Test
    fun `removing a place twice changes nothing the second time`() = runTest {
        three()
        val first = places()[0]

        repository.removeFromRotation(first)
        repository.removeFromRotation(first)

        assertEquals(listOf("Pull*", "Legs"), rotation())
    }

    @Test
    fun `reordering the rotation keeps the next place next`() = runTest {
        three()
        val (push, pull, legs) = places()

        repository.reorderRotation(listOf(legs, pull, push))

        assertEquals(listOf("Legs", "Pull", "Push*"), rotation())
    }

    @Test
    fun `reordering ignores unknown places and keeps unlisted ones last`() = runTest {
        three()

        repository.reorderRotation(listOf("missing", places()[2]))

        assertEquals(listOf("Legs", "Push*", "Pull"), rotation())
    }

    @Test
    fun `the second copy of a repeat can be next`() = runTest {
        val (push) = three()
        repository.addToRotation(push)

        repository.makeNext(places()[3])

        assertEquals(listOf("Push", "Pull", "Legs", "Push*"), rotation())
    }

    @Test
    fun `a removed place can't be made next`() = runTest {
        three()
        val legs = places()[2]
        repository.removeFromRotation(legs)

        repository.makeNext(legs)

        assertEquals(listOf("Push*", "Pull"), rotation())
    }

    @Test
    fun `rotation edits started together land in the order they were made`() = runTest {
        three()
        val (push, pull, legs) = places()
        val orders = listOf(
            listOf(push, pull, legs),
            listOf(legs, push, pull),
            listOf(pull, legs, push)
        )

        repeat(100) { round ->
            coroutineScope {
                repeat(3) { drag ->
                    launch(start = CoroutineStart.UNDISPATCHED) {
                        repository.reorderRotation(orders[(round + drag) % 3])
                    }
                }
                launch(start = CoroutineStart.UNDISPATCHED) { repository.makeNext(pull) }
                launch(start = CoroutineStart.UNDISPATCHED) { repository.makeNext(legs) }
            }

            assertEquals(orders[(round + 2) % 3], places())
            assertEquals(legs, next())
        }
    }

    @Test
    fun `a remove that fails partway changes nothing`() = runTest {
        three()
        failWhen("UPDATE ON settings", "1")

        val failure = runCatching { repository.removeFromRotation(places()[0]) }
            .exceptionOrNull()

        assertEquals(SQLiteException::class.java, failure?.javaClass)
        assertEquals(listOf("Push*", "Pull", "Legs"), rotation())
    }
}
