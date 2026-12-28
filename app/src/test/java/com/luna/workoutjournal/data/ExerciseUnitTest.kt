package com.luna.workoutjournal.data

import com.luna.workoutjournal.data.db.ExerciseEntity
import com.luna.workoutjournal.data.db.PlaylistExerciseEntity
import com.luna.workoutjournal.domain.Weight
import com.luna.workoutjournal.domain.WeightUnit
import java.time.LocalDate
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** An exercise's own unit, as every screen's read gives it. */
class ExerciseUnitTest : WorkoutRepositoryFixture() {
    private val seeder = ExerciseSeeder(database) { "[]" }
    private val exercises = RoomExerciseRepository(database, seeder) { now }
    private val playlists = RoomPlaylistRepository(database, seeder) { now }
    private val past = RoomPastWorkoutRepository(database, { now }, { zone })
    private val results = RoomResultRepository(database) { zone }

    /** A built-in one, one of your own, one of yours to delete, and one with no unit. */
    private val units =
        mapOf("bench" to WeightUnit.LBS, "curl" to WeightUnit.KG, "dip" to WeightUnit.LBS)
    private val all = units + ("pullup" to null)

    /** Puts them all in pull day, with their units. */
    private suspend fun setUp() {
        listOf("curl", "dip").forEach {
            database.exerciseDao().insert(
                ExerciseEntity(it, it, "biceps", "other", 0, isCustom = true)
            )
        }
        listOf("curl", "dip", "pullup").forEachIndexed { index, id ->
            database.playlistDao().insert(
                PlaylistExerciseEntity("$id-entry", "pull", id, index + 1, 3, 8, null)
            )
        }
        units.forEach { (id, unit) -> exercises.setUnit(id, unit) }
    }

    /** A finished pull day with a set of each. */
    private suspend fun finishedWithAll(): String {
        val workout = started()
        all.keys.forEach { assertTrue(repository.logSet(workout, it, 1, Weight(10_000), 8)) }
        repository.finish(workout)
        return workout
    }

    @Test
    fun `an open workout gives each unit, a deleted exercise's too`() = test {
        setUp()
        val workout = started()
        exercises.deleteOwn("dip")

        assertEquals(all, detail(workout)!!.exercises.associate { it.exerciseId to it.unit })
    }

    @Test
    fun `a playlist gives each unit`() = test {
        setUp()

        val entries = playlists.playlist("pull").first()!!.exercises

        assertEquals(all, entries.associate { it.exerciseId to it.unit })
    }

    @Test
    fun `finished workouts give each unit, a deleted exercise's too`() = test {
        setUp()
        val workout = finishedWithAll()
        exercises.deleteOwn("dip")

        assertEquals(
            all,
            past.workout(workout).first()!!.exercises.associate { it.exerciseId to it.unit }
        )
        assertEquals(
            all,
            results.result(workout)!!.exercises.associate { it.exerciseId to it.unit }
        )
        assertEquals(all, results.lifts.first().associate { it.exerciseId to it.unit })
        assertEquals(all, all.mapValues { results.lift(it.key).first()!!.unit })
    }

    @Test
    fun `a past workout being added takes each unit`() = test {
        setUp()
        finishedWithAll()
        val day = LocalDate.parse("2027-01-02")

        val filled = results.fillIn("pull", day, "added")!!.exercises
        assertEquals(all, filled.associate { it.exerciseId to it.unit })

        exercises.deleteOwn("dip")
        val added = results.lastSets(all.keys.toList(), day)
        assertEquals(all, added.associate { it.exerciseId to it.unit })

        // One never done has its plan's blank sets, and its unit still.
        exercise("fly")
        exercises.setUnit("fly", WeightUnit.LBS)
        assertEquals(WeightUnit.LBS, results.lastSets(listOf("fly"), day).single().unit)
    }

    @Test
    fun `an open workout and a playlist are read again after a change`() = test {
        val workout = started()
        val open = Channel<WeightUnit?>(Channel.UNLIMITED)
        val listed = Channel<WeightUnit?>(Channel.UNLIMITED)
        val collecting = listOf(
            launch {
                repository.workout(workout).collect { open.send(it!!.exercises.single().unit) }
            },
            launch {
                playlists.playlist("pull").collect { listed.send(it!!.exercises.single().unit) }
            }
        )

        assertEquals(null, open.receive())
        assertEquals(null, listed.receive())
        exercises.setUnit("bench", WeightUnit.LBS)
        assertEquals(WeightUnit.LBS, open.receive())
        assertEquals(WeightUnit.LBS, listed.receive())
        exercises.setUnit("bench", null)
        assertEquals(null, open.receive())
        assertEquals(null, listed.receive())

        collecting.forEach { it.cancel() }
    }
}
