package com.luna.workoutjournal.data.cloud

import com.luna.workoutjournal.data.db.ExerciseEntity
import com.luna.workoutjournal.data.db.LoggedSetEntity
import com.luna.workoutjournal.data.db.PlaylistEntity
import com.luna.workoutjournal.data.db.PlaylistExerciseEntity
import com.luna.workoutjournal.data.db.RotationItemEntity
import com.luna.workoutjournal.data.db.SettingsEntity
import com.luna.workoutjournal.data.db.WorkoutEntity
import com.luna.workoutjournal.data.db.WorkoutExerciseEntity
import com.luna.workoutjournal.domain.HeatLevel
import com.luna.workoutjournal.domain.WeightUnit
import java.lang.reflect.Field
import java.lang.reflect.Modifier
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * Fails when a database column is in neither the cloud copy nor a list here of
 * columns left out on purpose. A column added with a default is the same in both
 * instances of its entity, so it is named.
 */
class SyncCoverageTest {
    private val playlists =
        listOf(PlaylistEntity("p1", "Pull", 1), PlaylistEntity("p2", "Push", 2))
    private val planned =
        listOf(
            PlaylistExerciseEntity("e1", "p1", "a", 1, 2, 3, 4, 5),
            PlaylistExerciseEntity("e2", "p2", "b", 6, 7, 8, 9, 10)
        )
    private val workouts =
        listOf(
            WorkoutEntity("w1", "p1", LocalDate.of(2026, 1, 1), 1, 2, 3, 4, HeatLevel.ONE),
            WorkoutEntity("w2", "p2", LocalDate.of(2026, 2, 2), 5, 6, 7, 8, HeatLevel.TWO)
        )
    private val listed =
        listOf(
            WorkoutExerciseEntity("x1", "w1", "a", 1, 2, 3, 4, 5),
            WorkoutExerciseEntity("x2", "w2", "b", 6, 7, 8, 9, 10)
        )
    private val sets =
        listOf(
            LoggedSetEntity("s1", "w1", "a", 1, 2, 3, 4, 5, 6, 7),
            LoggedSetEntity("s2", "w2", "b", 8, 9, 10, 11, 12, 13, 14)
        )
    private val exercises =
        listOf(
            ExerciseEntity("a", "A", "lats", "cable", 1, isCustom = true, hiddenAt = 2),
            ExerciseEntity("b", "B", "chest", "bar", 3, isCustom = false, hiddenAt = 4)
        )
    private val rotation =
        listOf(RotationItemEntity("r1", "p1", 1), RotationItemEntity("r2", "p2", 2))
    private val settings =
        listOf(
            SettingsEntity("one", 1, 2, WeightUnit.KG, "r1", 3),
            SettingsEntity("two", 4, 5, WeightUnit.LBS, "r2", 6)
        )

    private fun Any.columns(): Map<String, Any?> = javaClass.declaredFields
        .filterNot { it.isSynthetic || Modifier.isStatic(it.modifiers) }
        .associate { it.name to it.also { field: Field -> field.isAccessible = true }.get(this) }

    private fun assertEveryColumnDiffers(pair: List<Any>) {
        val (first, second) = pair.map { it.columns() }
        first.forEach { (name, value) ->
            val column = "${pair.first().javaClass.simpleName}.$name"
            assertNotEquals("Give $column two different values here", value, second[name])
        }
    }

    private fun assertRoundTrips(item: CloudItem) =
        assertEquals(Parsed.Item(item), parse(item.toDocument()))

    @Test
    fun `the two instances of each entity differ in every column`() {
        listOf(playlists, planned, workouts, listed, sets, exercises, rotation, settings)
            .forEach { assertEveryColumnDiffers(it) }
    }

    @Test
    fun `every column of a playlist comes back from the cloud`() {
        playlists.zip(planned).forEach { (playlist, exercise) ->
            assertRoundTrips(CloudItem.Playlist(playlist, listOf(exercise), 1))
        }
    }

    @Test
    fun `every column of a workout comes back from the cloud`() {
        workouts.indices.forEach {
            assertRoundTrips(
                CloudItem.Workout(workouts[it], listOf(listed[it]), listOf(sets[it]), 1)
            )
        }
    }

    @Test
    fun `every column of an exercise of your own comes back from the cloud`() {
        // Which kind of exercise it is picks the document, so it can't vary here.
        exercises.forEach { assertRoundTrips(CloudItem.OwnExercise(it.copy(isCustom = true), 1)) }
    }

    @Test
    fun `a built-in exercise leaves out only what is listed`() {
        val sent = CloudItem.BuiltInShare("a", 65, 1).toDocument().fields.keys
        val leftOut = setOf("name", "muscle", "equipment", "hiddenAt")

        // The id is the document's, and sharePercent is bodyWeightSharePercent.
        assertEquals(setOf("format", "changedAt", "deleted", "isCustom", "sharePercent"), sent)
        assertEquals(
            leftOut + setOf("id", "bodyWeightSharePercent", "isCustom"),
            exercises.first().columns().keys
        )
    }

    @Test
    fun `every column of the rotation and settings comes back or is left out on purpose`() {
        settings.zip(rotation).forEach { (saved, item) ->
            assertRoundTrips(
                CloudItem.Settings(
                    saved.bodyWeightGrams,
                    saved.defaultRestSeconds,
                    saved.unit,
                    listOf(item),
                    saved.nextRotationItemId,
                    1
                )
            )
        }
        val synced =
            setOf("bodyWeightGrams", "defaultRestSeconds", "unit", "nextRotationItemId")
        val leftOut = setOf("id", "exerciseListVersion")

        assertEquals(synced + leftOut, settings.first().columns().keys)
    }
}
