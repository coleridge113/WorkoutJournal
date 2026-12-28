package com.luna.workoutjournal.data

import androidx.sqlite.SQLiteException
import com.luna.workoutjournal.data.db.ExerciseEntity
import com.luna.workoutjournal.data.db.LoggedSetEntity
import com.luna.workoutjournal.data.db.WorkoutEntity
import com.luna.workoutjournal.data.db.failWhen
import com.luna.workoutjournal.data.db.rows
import com.luna.workoutjournal.data.db.testDatabase
import com.luna.workoutjournal.domain.EXERCISE_NOTE_LENGTH
import com.luna.workoutjournal.domain.Exercise
import com.luna.workoutjournal.domain.NameCheck
import com.luna.workoutjournal.domain.Plan
import com.luna.workoutjournal.domain.WeightUnit
import java.io.File
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.channels.Channel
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

class ExerciseRepositoryTest {
    private val database = testDatabase()
    private val dao = database.exerciseDao()
    private val asset = File("src/main/assets/exercises.json").readText()
    private val seeder = ExerciseSeeder(database) { asset }
    private val playlists =
        RoomPlaylistRepository(database, seeder) { Instant.parse("2026-12-26T10:00:00Z") }
    private val repository =
        RoomExerciseRepository(database, seeder) { Instant.ofEpochMilli(1_000) }

    @After
    fun close() = database.close()

    private suspend fun playlist(name: String = "Arms") =
        (playlists.create(name) as CreateResult.Created).id

    private suspend fun exercise(id: String, share: Int? = 0, hiddenAt: Long? = null) = dao.insert(
        ExerciseEntity(id, "Exercise $id", "biceps", "cable", share, hiddenAt = hiddenAt)
    )

    private suspend fun entries(playlistId: String) =
        playlists.playlist(playlistId).first()!!.exercises

    private suspend fun order(playlistId: String) = entries(playlistId).map { it.exerciseId }

    private suspend fun share(exerciseId: String) = dao.get(exerciseId)!!.bodyWeightSharePercent

    @Test
    fun `hidden exercises are left out`() = runTest {
        exercise("a", share = null)
        exercise("b", hiddenAt = 1)

        assertEquals(
            listOf(Exercise("a", "Exercise a", "biceps", null, isCustom = false)),
            repository.exercises.first()
        )
    }

    @Test
    fun `loading the built-in list saves it`() = runTest {
        repository.loadBuiltIn()

        assertEquals(657, repository.exercises.first().size)
    }

    @Test
    fun `exercises are added at the end in the order given`() = runTest {
        val id = playlist()
        listOf("a", "b", "c", "d").forEach { exercise(it) }

        assertTrue(playlists.addExercises(id, listOf("c"), emptyMap()))
        assertTrue(playlists.addExercises(id, listOf("d", "a", "b"), emptyMap()))

        assertEquals(listOf("c", "d", "a", "b"), order(id))
        assertEquals(List(4) { Plan() }, entries(id).map { it.plan })
    }

    @Test
    fun `adding after a removal goes after the last one`() = runTest {
        val id = playlist()
        listOf("a", "b", "c", "d").forEach { exercise(it) }
        playlists.addExercises(id, listOf("a", "b", "c"), emptyMap())
        playlists.removeExercise(id, "a")

        playlists.addExercises(id, listOf("d"), emptyMap())

        assertEquals(listOf("b", "c", "d"), order(id))
        assertEquals(
            listOf(1, 2, 3),
            database.playlistDao().exercises(id).map { it.position }
        )
    }

    @Test
    fun `an answer for an exercise that isn't added is not saved`() = runTest {
        val id = playlist()
        exercise("a", share = 100)
        exercise("b")
        exercise("c", share = null)
        playlists.addExercises(id, listOf("a"), emptyMap())

        assertTrue(playlists.addExercises(id, listOf("a", "b"), mapOf("a" to 50, "c" to 50)))

        assertEquals(100, share("a"))
        assertNull(share("c"))
    }

    @Test
    fun `exercises already there are skipped`() = runTest {
        val id = playlist()
        exercise("a")
        exercise("b")
        playlists.addExercises(id, listOf("a"), emptyMap())
        playlists.savePlan(id, "a", Plan(sets = 5))

        assertTrue(playlists.addExercises(id, listOf("a", "b", "b"), emptyMap()))

        assertEquals(listOf("a", "b"), order(id))
        assertEquals(Plan(sets = 5), entries(id).first().plan)
    }

    @Test
    fun `answered shares are saved`() = runTest {
        val id = playlist()
        exercise("a", share = null)
        exercise("b", share = null)

        assertTrue(playlists.addExercises(id, listOf("a", "b"), mapOf("a" to 65, "b" to 0)))

        assertEquals(65, share("a"))
        assertEquals(0, share("b"))
        assertEquals(listOf("a", "b"), order(id))
    }

    @Test
    fun `an unknown share refuses everything`() = runTest {
        val id = playlist()
        exercise("a")
        exercise("b", share = null)
        exercise("c", share = null)

        assertFalse(playlists.addExercises(id, listOf("a", "b", "c"), mapOf("b" to 50)))

        assertEquals(emptyList<String>(), order(id))
        assertNull(share("b"))
        assertNull(share("c"))
    }

    @Test
    fun `adding that fails partway changes nothing`() = runTest {
        val id = playlist()
        exercise("a", share = null)
        exercise("b")
        database.failWhen("INSERT ON playlist_exercise", "NEW.exerciseId = 'b'")

        val failure = runCatching {
            playlists.addExercises(id, listOf("a", "b"), mapOf("a" to 50))
        }.exceptionOrNull()

        assertEquals(SQLiteException::class.java, failure?.javaClass)
        assertEquals(emptyList<String>(), order(id))
        assertNull(share("a"))
    }

    @Test
    fun `seeding again keeps an answered share`() = runTest {
        repository.loadBuiltIn()
        val unknown = parseExercises(asset).first { it.bodyWeightSharePercent == null }
        val id = playlist()
        playlists.addExercises(id, listOf(unknown.id), mapOf(unknown.id to 40))

        repository.loadBuiltIn()

        assertEquals(40, share(unknown.id))
    }

    @Test
    fun `your own exercise is saved`() = runTest {
        val result = repository.createOwn("  Sled drag ", "quadriceps", 0)

        val id = (result as CreateResult.Created).id
        assertEquals(
            ExerciseEntity(id, "Sled drag", "quadriceps", "other", 0, isCustom = true),
            dao.get(id)
        )
    }

    @Test
    fun `your own exercise can't take a visible exercise's name`() = runTest {
        repository.loadBuiltIn()

        assertEquals(
            CreateResult.Refused(NameCheck.Taken("Pull-up")),
            repository.createOwn("pull-UP", "lats", 100)
        )
        assertEquals(CreateResult.Refused(NameCheck.Blank), repository.createOwn(" ", "lats", 0))
        assertEquals(657, dao.count())
    }

    @Test
    fun `a hidden exercise's name can be used again`() = runTest {
        exercise("a", hiddenAt = 1)

        assertTrue(repository.createOwn("Exercise a", "biceps", 0) is CreateResult.Created)
    }

    @Test
    fun `changing a share leaves logged sets as they were`() = runTest {
        exercise("a", share = 100)
        exercise("b", share = 100)
        database.workoutDao().insert(
            WorkoutEntity(
                id = "workout",
                playlistId = playlist(),
                date = LocalDate.of(2026, 12, 25),
                startedAt = 1,
                finishedAt = 2,
                volumeGrams = 500
            )
        )
        val set = LoggedSetEntity("set", "workout", "a", 1, 0, 8, 80_000, 100, 1)
        database.workoutDao().insert(set)

        repository.setShare("a", 65)

        assertEquals(65, share("a"))
        assertEquals(100, share("b"))
        assertEquals(listOf(set), database.workoutDao().sets("workout"))
    }

    @Test
    fun `a share outside 0 to 100 is not saved`() = runTest {
        val id = playlist()
        exercise("a", share = null)

        val failures = listOf(
            runCatching { repository.setShare("a", 101) },
            runCatching { repository.setShare("a", -1) },
            runCatching { playlists.addExercises(id, listOf("a"), mapOf("a" to 101)) }
        )

        assertTrue(failures.all { it.exceptionOrNull() is IllegalArgumentException })
        assertNull(share("a"))
        assertEquals(emptyList<String>(), order(id))
    }

    @Test
    fun `used means in a playlist that isn't deleted`() = runTest {
        val arms = playlist()
        val back = playlist("Back")
        listOf("a", "b", "c", "d").forEach { exercise(it) }
        playlists.addExercises(arms, listOf("a", "b"), emptyMap())
        playlists.addExercises(back, listOf("b", "c"), emptyMap())

        assertEquals(setOf("a", "b", "c"), repository.usedIds.first())

        playlists.delete(back)

        assertEquals(setOf("a", "b"), repository.usedIds.first())
    }

    private suspend fun note(exerciseId: String) = dao.get(exerciseId)!!.note

    @Test
    fun `a note is saved trimmed, and a blank one removes it`() = runTest {
        exercise("a", share = 40, hiddenAt = 5)
        val before = dao.get("a")!!

        repository.setNote("a", " Seat 4\nPin 7 \n")
        assertEquals(before.copy(note = "Seat 4\nPin 7"), dao.get("a"))

        repository.setNote("a", "  ")
        assertEquals(before, dao.get("a"))
    }

    @Test
    fun `a note of 200 characters is saved, and one of 201 is refused`() = runTest {
        exercise("a")
        val longest = "x".repeat(EXERCISE_NOTE_LENGTH)

        // Spaces at the ends don't count.
        repository.setNote("a", " $longest ")
        val failure = runCatching { repository.setNote("a", "${longest}y") }.exceptionOrNull()

        assertEquals(200, EXERCISE_NOTE_LENGTH)
        assertEquals(IllegalArgumentException::class.java, failure?.javaClass)
        assertEquals(longest, note("a"))
    }

    @Test
    fun `a note on a missing exercise is refused`() = runTest {
        val failure = runCatching { repository.setNote("none", "Seat 4") }.exceptionOrNull()

        assertEquals(IllegalArgumentException::class.java, failure?.javaClass)
    }

    @Test
    fun `a new share keeps the note`() = runTest {
        exercise("a")
        repository.setNote("a", "Seat 4")

        repository.setShare("a", 40)

        assertEquals("Seat 4", note("a"))
    }

    @Test
    fun `an answered share keeps the note`() = runTest {
        exercise("a", share = null)
        repository.setNote("a", "Seat 4")

        playlists.addExercises(playlist(), listOf("a"), mapOf("a" to 40))

        assertEquals(40, share("a"))
        assertEquals("Seat 4", note("a"))
    }

    @Test
    fun `a note whose own update fails leaves every row as it was`() = runTest {
        exercise("a")
        database.failWhen("UPDATE OF note ON exercise")
        val rows = database.rows()

        assertTrue(runCatching { repository.setNote("a", "Seat 4") }.isFailure)

        assertEquals(rows, database.rows())
    }

    @Test
    fun `a playlist shows a new note without being opened again`() = runTest {
        exercise("a")
        val id = playlist()
        playlists.addExercises(id, listOf("a"), emptyMap())
        val seen = Channel<String?>(Channel.UNLIMITED)
        val collecting = launch {
            playlists.playlist(id).collect { seen.send(it!!.exercises.single().note) }
        }

        assertNull(seen.receive())
        repository.setNote("a", "Seat 4")
        assertEquals("Seat 4", seen.receive())

        collecting.cancel()
    }

    @Test
    fun `units chosen on top of each other land in the order they were made`() = runTest {
        exercise("a")
        val units = listOf(WeightUnit.LBS, WeightUnit.KG, null)

        repeat(100) { round ->
            // Started in turn from one thread, as two quick taps are.
            coroutineScope {
                repeat(3) { tap ->
                    launch(start = CoroutineStart.UNDISPATCHED) {
                        repository.setUnit("a", units[(round + tap) % 3])
                    }
                }
            }

            assertEquals(units[(round + 2) % 3], dao.get("a")!!.weightUnit)
        }
    }

    @Test
    fun `loadings chosen on top of each other land in the order they were made`() = runTest {
        exercise("a")
        val loadings = listOf(true to 15_000L, false to 20_000L, true to null)

        repeat(100) { round ->
            coroutineScope {
                repeat(3) { tap ->
                    launch(start = CoroutineStart.UNDISPATCHED) {
                        val (perSide, bar) = loadings[(round + tap) % 3]
                        repository.setLoading("a", perSide, bar)
                    }
                }
            }

            val saved = dao.get("a")!!
            assertEquals(loadings[(round + 2) % 3], saved.perSide to saved.barGrams)
        }
    }

    @Test
    fun `a unit is saved on its own, and set back to the app's`() = runTest {
        exercise("a", share = 40, hiddenAt = 5)
        val before = dao.get("a")!!

        repository.setUnit("a", WeightUnit.LBS)
        assertEquals(before.copy(weightUnit = WeightUnit.LBS), dao.get("a"))

        repository.setUnit("a", null)
        assertEquals(before, dao.get("a"))
    }

    @Test
    fun `per side and the bar are saved together, and nothing else`() = runTest {
        exercise("a", share = 40, hiddenAt = 5)
        val before = dao.get("a")!!

        repository.setLoading("a", true, 15_000)
        assertEquals(before.copy(perSide = true, barGrams = 15_000), dao.get("a"))

        repository.setLoading("a", false, null)
        assertEquals(before, dao.get("a"))
    }

    @Test
    fun `a bar outside its limits and a missing exercise are refused`() = runTest {
        exercise("a")
        val before = dao.get("a")

        listOf(-1L, 100_001L).forEach {
            val failure = runCatching { repository.setLoading("a", true, it) }.exceptionOrNull()
            assertEquals(IllegalArgumentException::class.java, failure?.javaClass)
        }
        val missing = runCatching { repository.setLoading("none", true, null) }.exceptionOrNull()

        assertEquals(IllegalArgumentException::class.java, missing?.javaClass)
        assertEquals(before, dao.get("a"))
    }

    @Test
    fun `a unit on a missing exercise is refused`() = runTest {
        val failure = runCatching { repository.setUnit("none", WeightUnit.KG) }.exceptionOrNull()

        assertEquals(IllegalArgumentException::class.java, failure?.javaClass)
    }

    private suspend fun own(id: String, name: String = "Cabel Curl", hiddenAt: Long? = null) =
        dao.insert(
            ExerciseEntity(id, name, "biceps", "other", 0, isCustom = true, hiddenAt = hiddenAt)
        )

    private suspend fun edit(
        id: String,
        name: String = "Cable Curl",
        muscle: String = "forearms",
        share: Int = 50
    ) = repository.editOwn(id, name, muscle, share)

    /** Fails [call] with [T] and checks that no row changed. */
    private suspend inline fun <reified T : Throwable> refused(call: () -> Unit) {
        val rows = database.rows()
        val failure = runCatching { call() }.exceptionOrNull()
        assertTrue("$failure", failure is T)
        assertEquals(rows, database.rows())
    }

    @Test
    fun `an edit saves the name, muscle and share and nothing else`() = runTest {
        own("a")
        repository.setNote("a", "Seat 4")
        val id = playlist()
        playlists.addExercises(id, listOf("a"), emptyMap())
        val before = dao.get("a")!!
        val entries = database.playlistDao().exercises(id)

        assertEquals(NameCheck.Ok("Cable Curl"), edit("a", " Cable Curl "))

        assertEquals(
            before.copy(name = "Cable Curl", muscle = "forearms", bodyWeightSharePercent = 50),
            dao.get("a")
        )
        assertEquals(entries, database.playlistDao().exercises(id))
    }

    @Test
    fun `an edit, a share, a note and deleting leave the unit and loading`() = runTest {
        own("a")
        exercise("b")
        listOf("a", "b").forEach {
            dao.update(dao.get(it)!!.copy(weightUnit = WeightUnit.LBS))
            repository.setLoading(it, true, 15_000)
        }

        edit("a")
        listOf("a", "b").forEach {
            repository.setShare(it, 30)
            repository.setNote(it, "Seat 4")
        }
        repository.deleteOwn("a")

        assertEquals(
            listOf(WeightUnit.LBS, WeightUnit.LBS),
            listOf("a", "b").map { dao.get(it)!!.weightUnit }
        )
        assertEquals(
            listOf(true to 15_000L, true to 15_000L),
            listOf("a", "b").map { id -> dao.get(id)!!.let { it.perSide to it.barGrams } }
        )
    }

    @Test
    fun `an edit can change only the capitals of its own name`() = runTest {
        own("a", "cable curl")

        assertEquals(NameCheck.Ok("Cable Curl"), edit("a"))

        assertEquals("Cable Curl", dao.get("a")!!.name)
    }

    @Test
    fun `an edit refuses a name that is taken, blank or too long`() = runTest {
        own("a")
        own("b", "Cable Curl")
        val rows = database.rows()

        assertEquals(NameCheck.Taken("Cable Curl"), edit("a", "cable CURL"))
        assertEquals(NameCheck.Blank, edit("a", " "))
        assertEquals(NameCheck.TooLong, edit("a", "x".repeat(41)))
        assertEquals(rows, database.rows())
    }

    @Test
    fun `an unchanged name is accepted even if another exercise has it`() = runTest {
        own("a", "Cable Curl")
        own("b", "Cable Curl")

        assertEquals(NameCheck.Ok("Cable Curl"), edit("a"))

        assertEquals("forearms", dao.get("a")!!.muscle)
    }

    @Test
    fun `an edit can take a deleted exercise's name`() = runTest {
        own("a")
        own("b", "Cable Curl", hiddenAt = 1)

        assertEquals(NameCheck.Ok("Cable Curl"), edit("a"))
    }

    @Test
    fun `an edit with a share outside 0 to 100 is refused`() = runTest {
        own("a")

        refused<IllegalArgumentException> { edit("a", share = -1) }
        refused<IllegalArgumentException> { edit("a", share = 101) }
    }

    @Test
    fun `editing a deleted or missing exercise changes nothing`() = runTest {
        own("a", hiddenAt = 1)
        val rows = database.rows()

        assertNull(edit("a"))
        assertNull(edit("none"))
        assertEquals(rows, database.rows())
    }

    @Test
    fun `a built-in exercise can't be edited`() = runTest {
        exercise("a")

        refused<IllegalArgumentException> { edit("a") }
    }

    @Test
    fun `the update itself leaves built-in and deleted exercises as they are`() = runTest {
        exercise("a")
        own("b", hiddenAt = 1)
        val rows = database.rows()

        dao.edit("a", "Cable Curl", "forearms", 50)
        dao.edit("b", "Cable Curl", "forearms", 50)

        assertEquals(rows, database.rows())
    }

    @Test
    fun `an edit whose update fails leaves every row as it was`() = runTest {
        own("a")
        database.failWhen("UPDATE OF name ON exercise")

        refused<SQLiteException> { edit("a") }
    }

    @Test
    fun `an edit whose mark fails leaves every row as it was`() = runTest {
        own("a")
        database.failWhen("INSERT ON sync_item")

        refused<SQLiteException> { edit("a") }
    }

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
