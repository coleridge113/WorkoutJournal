package com.luna.workoutjournal.data

import com.luna.workoutjournal.data.db.SyncItemEntity
import com.luna.workoutjournal.data.db.SyncKind
import com.luna.workoutjournal.data.db.testDatabase
import com.luna.workoutjournal.domain.WeightUnit
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExerciseSeederTest {
    private val database = testDatabase()
    private val dao = database.exerciseDao()
    private val settings = database.settingsDao()
    private val asset = File("src/main/assets/exercises.json").readText()
    private val seeder = ExerciseSeeder(database) { asset }

    @After
    fun close() = database.close()

    private fun list(vararg names: String) = names.joinToString(prefix = "[", postfix = "]") {
        """{"id":"$it","name":"$it","muscle":"lats","equipment":"cable","share":0}"""
    }

    @Test
    fun `the list has 657 complete entries with unique ids and names`() {
        val entries = parseExercises(asset)

        assertEquals(657, entries.size)
        assertEquals(657, entries.map { it.id }.toSet().size)
        assertEquals(657, entries.map { it.name.lowercase() }.toSet().size)
        assertTrue(entries.all { it.name.isNotBlank() && it.muscle.isNotBlank() })
        assertTrue(entries.all { it.equipment.isNotBlank() })
        assertTrue(entries.all { UUID.fromString(it.id).version() == 5 })
    }

    @Test
    fun `common body weight lifts have their share`() {
        val shares = parseExercises(asset).associate { it.name to it.bodyWeightSharePercent }

        assertEquals(100, shares["Pull-up"])
        assertEquals(100, shares["Chin-Up"])
        assertEquals(100, shares["Parallel Bar Dip"])
        assertEquals(100, shares["Muscle Up"])
        assertEquals(100, shares["Weighted Pull Ups"])
        assertEquals(65, shares["Push-up"])
        assertEquals(null, shares["Band Assisted Pull-Up"])
        assertEquals(null, shares["Bench Dips"])
        assertEquals(null, shares["Inverted Row"])
        assertEquals(null, shares["Exercise Ball Crunch"])
        assertEquals(0, shares["Trap Bar Deadlift"])
    }

    @Test
    fun `a body weight movement filed under equipment is not zero`() {
        val entries = parseExercises(asset)
        val shares = entries.associate { it.name to it.bodyWeightSharePercent }
        val names =
            listOf(
                "Bodyweight Flyes",
                "Glute Ham Raise",
                "Calf Raise On A Dumbbell",
                "Barbell Ab Rollout",
                "Barbell Ab Rollout - On Knees",
                "Barbell Rollout from Bench",
                "Weighted Ball Side Bend",
                "Weighted Crunches",
                "Weighted Sissy Squat",
                "Press Sit-Up"
            )

        assertEquals(names.associateWith { null }, names.associateWith { shares.getValue(it) })
        assertTrue(
            entries.none { it.equipment == "body only" && it.bodyWeightSharePercent == 0 }
        )
    }

    @Test
    fun `seeding twice adds nothing`() = runTest {
        seeder.seed()
        seeder.seed()

        assertEquals(657, dao.count())
    }

    @Test
    fun `your changes survive seeding again`() = runTest {
        seeder.seed()
        val entry = parseExercises(asset).first()
        val changed =
            entry.copy(
                name = "Mine",
                bodyWeightSharePercent = 40,
                hiddenAt = 1,
                weightUnit = WeightUnit.LBS,
                perSide = true,
                barGrams = 15_000
            )
        dao.update(changed)

        ExerciseSeeder(database, EXERCISE_LIST_VERSION + 1) { asset }.seed()

        assertEquals(changed, dao.get(entry.id))
    }

    @Test
    fun `the list is read off the caller's thread`() = runTest {
        val caller = Thread.currentThread()
        var reader: Thread? = null

        ExerciseSeeder(database) {
            reader = Thread.currentThread()
            list("a")
        }
            .seed()

        assertNotEquals(caller, reader)
    }

    @Test
    fun `a new entry joins an existing list`() = runTest {
        ExerciseSeeder(database) { list("a") }.seed()

        ExerciseSeeder(database, version = 3) { list("a", "b") }.seed()

        assertEquals(2, dao.count())
        assertEquals("b", dao.get("b")?.name)
    }

    private fun old(share: Int?, before: Int) = """[{"share":$share,"before":$before}]"""

    private fun entry(share: Int?, was: String = "[]") =
        """[{"id":"a","name":"a","muscle":"lats","equipment":"cable","share":$share,"was":$was}]"""

    private suspend fun load(version: Int, list: String) =
        ExerciseSeeder(database, version) { list }.seed()

    @Test
    fun `a new version corrects a share still as shipped`() = runTest {
        load(1, entry(0))

        load(2, entry(null, was = old(0, before = 2)))

        assertEquals(null, dao.get("a")?.bodyWeightSharePercent)
    }

    @Test
    fun `a new version leaves a share you changed`() = runTest {
        load(1, entry(0))
        dao.setShare("a", 40)

        load(2, entry(65, was = old(0, before = 2)))

        assertEquals(40, dao.get("a")?.bodyWeightSharePercent)
    }

    @Test
    fun `a share shipped as unknown is filled in until you answer it`() = runTest {
        load(1, entry(null))

        load(2, entry(65, was = old(null, before = 2)))

        assertEquals(65, dao.get("a")?.bodyWeightSharePercent)
    }

    private suspend fun mark() = database.syncDao().get(SyncKind.EXERCISE, "a")

    @Test
    fun `a correction to an exercise the cloud knows is marked for upload`() = runTest {
        load(1, entry(0))
        // As after a share was changed and then put back.
        database.syncDao().save(SyncItemEntity(SyncKind.EXERCISE, "a", 5, false, false))

        load(2, entry(65, was = old(0, before = 2)))

        assertEquals(true, mark()?.pending)
        assertTrue(mark()!!.changedAt > 5)
    }

    @Test
    fun `a correction to an exercise never marked stays unmarked`() = runTest {
        load(1, entry(0))

        load(2, entry(65, was = old(0, before = 2)))

        assertNull(mark())
    }

    @Test
    fun `a share the correction leaves keeps its mark`() = runTest {
        load(1, entry(0))
        dao.setShare("a", 40)
        val saved = SyncItemEntity(SyncKind.EXERCISE, "a", 5, false, false)
        database.syncDao().save(saved)

        load(2, entry(65, was = old(0, before = 2)))

        assertEquals(saved, mark())
    }

    @Test
    fun `a correction is made only once`() = runTest {
        load(1, entry(0))
        load(2, entry(65, was = old(0, before = 2)))
        dao.setShare("a", 0)

        load(3, entry(65, was = old(0, before = 2)))

        assertEquals(0, dao.get("a")?.bodyWeightSharePercent)
    }

    @Test
    fun `a list loaded before versions were saved is corrected`() = runTest {
        dao.insertMissing(parseExercises(entry(0)))

        load(2, entry(65, was = old(0, before = 2)))

        assertEquals(65, dao.get("a")?.bodyWeightSharePercent)
    }

    @Test
    fun `a list already loaded isn't read again`() = runTest {
        load(2, entry(0))

        ExerciseSeeder(database, version = 2) { error("read") }.seed()

        assertEquals(1, dao.count())
    }

    @Test
    fun `loading the list keeps your settings`() = runTest {
        settings.updateBodyWeight(80_000)

        load(2, entry(0))

        assertEquals(80_000L, settings.get()?.bodyWeightGrams)
        assertEquals(2, settings.get()?.exerciseListVersion)
    }

    @Test
    fun `a changed list needs a new version`() {
        val sha = MessageDigest.getInstance("SHA-256").digest(asset.toByteArray())
            .joinToString("") { "%02x".format(it) }

        // Changed the list? Raise EXERCISE_LIST_VERSION, then update both values.
        assertEquals(
            1 to
                "0bd646f6eae5a2490c6b32fd4009d146d3e3308a147b097a338c7a7345bb6c42",
            EXERCISE_LIST_VERSION to sha
        )
    }

    @Test
    fun `a new version that corrects a share keeps the unit`() = runTest {
        load(1, entry(0))
        dao.update(
            checkNotNull(dao.get("a"))
                .copy(weightUnit = WeightUnit.LBS, perSide = true, barGrams = 15_000)
        )

        load(2, entry(65, was = old(0, before = 2)))

        assertEquals(
            65 to WeightUnit.LBS,
            dao.get("a")?.let { it.bodyWeightSharePercent to it.weightUnit }
        )
        assertEquals(true to 15_000L, dao.get("a")?.let { it.perSide to it.barGrams })
    }

    @Test
    fun `a new version that corrects a share keeps the note`() = runTest {
        load(1, entry(0))
        dao.setNote("a", "Seat 4")

        load(2, entry(65, was = old(0, before = 2)))

        assertEquals(65 to "Seat 4", dao.get("a")?.let { it.bodyWeightSharePercent to it.note })
    }
}
