package com.luna.workoutjournal.data

import com.luna.workoutjournal.data.db.testDatabase
import java.io.File
import java.util.UUID
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExerciseSeederTest {
    private val database = testDatabase()
    private val dao = database.exerciseDao()
    private val asset = File("src/main/assets/exercises.json").readText()
    private val seeder = ExerciseSeeder(dao) { asset }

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
        val changed = entry.copy(name = "Mine", bodyWeightSharePercent = 40, hiddenAt = 1)
        dao.update(changed)

        seeder.seed()

        assertEquals(changed, dao.get(entry.id))
    }

    @Test
    fun `the list is read off the caller's thread`() = runTest {
        val caller = Thread.currentThread()
        var reader: Thread? = null

        ExerciseSeeder(dao) {
            reader = Thread.currentThread()
            list("a")
        }
            .seed()

        assertNotEquals(caller, reader)
    }

    @Test
    fun `a new entry joins an existing list`() = runTest {
        ExerciseSeeder(dao) { list("a") }.seed()

        ExerciseSeeder(dao) { list("a", "b") }.seed()

        assertEquals(2, dao.count())
        assertEquals("b", dao.get("b")?.name)
    }
}
