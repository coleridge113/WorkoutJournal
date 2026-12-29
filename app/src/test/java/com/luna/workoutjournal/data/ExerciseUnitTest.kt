package com.luna.workoutjournal.data

import com.luna.workoutjournal.data.db.ExerciseEntity
import com.luna.workoutjournal.data.db.PlaylistExerciseEntity
import com.luna.workoutjournal.domain.Loading
import com.luna.workoutjournal.domain.Weight
import com.luna.workoutjournal.domain.WeightUnit
import java.time.LocalDate
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** An exercise's own unit and loading, as the screens' reads give them. */
class ExerciseUnitTest : WorkoutRepositoryFixture() {
    private val seeder = ExerciseSeeder(database) { "[]" }
    private val exercises = RoomExerciseRepository(database, seeder) { now }
    private val playlists = RoomPlaylistRepository(database, seeder) { now }
    private val past = RoomPastWorkoutRepository(database, { now }, { zone })
    private val results = RoomResultRepository(database) { zone }
    private val settings = RoomSettingsRepository(database) { now }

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

    /** Per side on each: a barbell, one with no bar picked and one with. */
    private val loadings = mapOf(
        "bench" to Loading(perSide = true, isBarbell = true),
        "curl" to Loading(perSide = true),
        "dip" to Loading(perSide = true, pickedBarGrams = 15_000),
        "pullup" to Loading()
    )

    private suspend fun setLoadings() = loadings.filterValues { it.perSide }.forEach {
        exercises.setLoading(it.key, true, it.value.pickedBarGrams)
    }

    @Test
    fun `an open workout gives each loading, a deleted exercise's too`() = test {
        setUp()
        setLoadings()
        val workout = started()
        exercises.deleteOwn("dip")

        assertEquals(
            loadings,
            detail(workout)!!.exercises.associate { it.exerciseId to it.loading }
        )
    }

    @Test
    fun `a finished workout and one being added give each loading`() = test {
        setUp()
        setLoadings()
        val workout = finishedWithAll()
        exercises.deleteOwn("dip")
        val day = LocalDate.parse("2027-01-02")

        assertEquals(
            loadings,
            past.workout(workout).first()!!.exercises.associate {
                it.exerciseId to it.loading
            }
        )
        assertEquals(
            loadings,
            results.lastSets(loadings.keys.toList(), day).associate {
                it.exerciseId to it.loading
            }
        )
        assertEquals(
            loadings - "dip",
            results.fillIn("pull", day, "added")!!.exercises.associate {
                it.exerciseId to it.loading
            }
        )
    }

    @Test
    fun `an open workout is read again after its loading or the app's unit changes`() = test {
        val workout = started()
        val read = repository.workout(workout).map {
            it!!.unit to it.exercises.single().loading
        }
        val seen = Channel<Pair<WeightUnit, Loading>>(Channel.UNLIMITED)
        val collecting = launch { read.collect { seen.send(it) } }
        val barbell = Loading(isBarbell = true)

        assertEquals(WeightUnit.KG to barbell, seen.receive())
        exercises.setLoading("bench", true, 15_000)
        val loaded = barbell.copy(perSide = true, pickedBarGrams = 15_000)
        assertEquals(WeightUnit.KG to loaded, seen.receive())
        settings.setUnit(WeightUnit.LBS)
        assertEquals(WeightUnit.LBS to loaded, seen.receive())

        collecting.cancel()
    }

    @Test
    fun `every screen's read is read again after a change`() = test {
        bench(40_000)
        later()
        val finished = workouts.finishedSets().first().workoutId
        val workout = started()
        val reads: List<Flow<WeightUnit?>> = listOf(
            repository.workout(workout).map { it!!.exercises.single().unit },
            playlists.playlist("pull").map { it!!.exercises.single().unit },
            past.workout(finished).map { it!!.exercises.single().unit },
            results.lifts.map { it.single().unit },
            results.lift("bench").map { it!!.unit }
        )
        val seen = reads.map { Channel<WeightUnit?>(Channel.UNLIMITED) }
        val collecting = reads.zip(seen).map { (read, into) ->
            launch { read.collect { into.send(it) } }
        }

        seen.forEach { assertEquals(null, it.receive()) }
        exercises.setUnit("bench", WeightUnit.LBS)
        seen.forEach { assertEquals(WeightUnit.LBS, it.receive()) }
        exercises.setUnit("bench", null)
        seen.forEach { assertEquals(null, it.receive()) }

        collecting.forEach { it.cancel() }
    }
}
