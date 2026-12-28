package com.luna.workoutjournal.data.cloud

import com.luna.workoutjournal.data.db.ExerciseEntity
import com.luna.workoutjournal.data.db.LoggedSetEntity
import com.luna.workoutjournal.data.db.PlaylistEntity
import com.luna.workoutjournal.data.db.PlaylistExerciseEntity
import com.luna.workoutjournal.data.db.RotationItemEntity
import com.luna.workoutjournal.data.db.SyncKind
import com.luna.workoutjournal.data.db.WorkoutEntity
import com.luna.workoutjournal.data.db.WorkoutExerciseEntity
import com.luna.workoutjournal.domain.HeatLevel
import com.luna.workoutjournal.domain.WeightUnit
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DocumentParserTest {
    private val playlist =
        CloudItem.Playlist(
            PlaylistEntity("pull", "Pull", hiddenAt = 9),
            listOf(
                PlaylistExerciseEntity("e1", "pull", "a", 0, 3, null, null, null),
                PlaylistExerciseEntity("e2", "pull", "b", 2, 4, 8, 20_000, 0)
            ),
            1_000
        )
    private val workout =
        CloudItem.Workout(
            WorkoutEntity(
                "done",
                "pull",
                LocalDate.of(2026, 1, 2),
                100,
                200,
                5_000,
                4_000,
                HeatLevel.FOUR
            ),
            listOf(WorkoutExerciseEntity("w1", "done", "a", 0, 3, 10, 0, 90)),
            listOf(LoggedSetEntity("s1", "done", "a", 1, 2_500, 8, 80_000, 100, 150, 2)),
            2_000
        )
    private val items =
        listOf(
            playlist,
            playlist.copy(playlist = PlaylistEntity("pull", "Pull"), exercises = emptyList()),
            workout,
            workout.copy(workout = workout.workout.copy(usualGrams = null)),
            workout.copy(sets = workout.sets.map { it.copy(isWarmUp = true) }),
            CloudItem.DeletedWorkout("gone", 3_000),
            CloudItem.OwnExercise(
                ExerciseEntity("x", "X", "lats", "other", null, isCustom = true),
                4_000
            ),
            CloudItem.BuiltInExercise("y", 65, "Seat 4", null, 5_000),
            CloudItem.BuiltInExercise("z", null, null, WeightUnit.LBS, 5_000),
            CloudItem.OwnExercise(
                ExerciseEntity(
                    "lb",
                    "Lb",
                    "lats",
                    "other",
                    0,
                    isCustom = true,
                    weightUnit = WeightUnit.LBS
                ),
                4_000
            ),
            workout.copy(sets = workout.sets.map { it.copy(lbPartGrams = 0) }),
            workout.copy(sets = workout.sets.map { it.copy(lbPartGrams = 2_500) }),
            CloudItem.Settings(
                80_000,
                60,
                WeightUnit.LBS,
                listOf(RotationItemEntity("p1", "pull", 4)),
                "p1",
                6_000
            ),
            CloudItem.Settings(null, 90, WeightUnit.KG, emptyList(), null, 0)
        )

    private fun CloudDocument.with(name: String, value: Any?) =
        copy(fields = fields + (name to value))

    private fun CloudDocument.without(name: String) = copy(fields = fields - name)

    private fun allowed(value: Any?): Boolean = when (value) {
        null, is String, is Long, is Boolean -> true
        is List<*> -> value.all { allowed(it) }
        is Map<*, *> -> value.all { it.key is String && allowed(it.value) }
        else -> false
    }

    @Test
    fun `each item to a document and back is equal`() {
        items.forEach { assertEquals(Parsed.Item(it), parse(it.toDocument())) }
    }

    @Test
    fun `documents hold only what the cloud gives back as it was`() {
        items.map { it.toDocument() }.forEach {
            assertTrue(it.toString(), allowed(it.fields))
            assertEquals(5L, it.fields["format"])
        }
    }

    @Test
    fun `a document has its item's kind and id`() {
        assertEquals(
            listOf(
                SyncKind.PLAYLIST to "pull",
                SyncKind.WORKOUT to "done",
                SyncKind.WORKOUT to "gone",
                SyncKind.EXERCISE to "x",
                SyncKind.EXERCISE to "y",
                SyncKind.EXERCISE to "z",
                SyncKind.EXERCISE to "lb",
                SyncKind.SETTINGS to "main"
            ),
            items.map { it.toDocument() }.map { it.kind to it.id }.distinct()
        )
    }

    @Test
    fun `a higher format is newer, whatever else it holds`() {
        items.forEach {
            val document = CloudDocument(it.toDocument().kind, it.id, mapOf("format" to 6L))

            assertEquals(Parsed.Newer, parse(document))
        }
    }

    @Test
    fun `any missing field is named`() {
        items.map { it.toDocument() }.forEach { document ->
            // Notes, units and the bar came later, so a document without them is read.
            (document.fields.keys - "note" - "weightUnit" - "perSide" - "barGrams").forEach {
                assertEquals(Parsed.Failed(it), parse(document.without(it)))
            }
        }
    }

    @Test
    fun `a missing field inside a list is named with its place`() {
        val document = workout.toDocument()
        val set = (document.fields["sets"] as List<*>).single() as Map<*, *>

        assertEquals(
            Parsed.Failed("sets[0].reps"),
            parse(document.with("sets", listOf(set - "reps")))
        )
    }

    @Test
    fun `a wrong value is named`() {
        val done = workout.toDocument()
        val own = items[6].toDocument()
        val settings = items.filterIsInstance<CloudItem.Settings>().first().toDocument()

        assertEquals(Parsed.Failed("format"), parse(done.with("format", 0L)))
        assertEquals(Parsed.Failed("changedAt"), parse(done.with("changedAt", "now")))
        // Firestore gives whole numbers back as Long, so nothing else is one.
        assertEquals(Parsed.Failed("startedAt"), parse(done.with("startedAt", 100.0)))
        assertEquals(Parsed.Failed("date"), parse(done.with("date", "today")))
        assertEquals(Parsed.Failed("level"), parse(done.with("level", "SIX")))
        assertEquals(Parsed.Failed("sets"), parse(done.with("sets", "none")))
        assertEquals(Parsed.Failed("sets[0]"), parse(done.with("sets", listOf("one"))))
        assertEquals(
            Parsed.Failed("sharePercent"),
            parse(own.with("sharePercent", Int.MAX_VALUE + 1L))
        )
        assertEquals(Parsed.Failed("name"), parse(own.with("name", null)))
        assertEquals(Parsed.Failed("unit"), parse(settings.with("unit", "STONE")))
    }

    @Test
    fun `only a workout can be deleted`() {
        items.map { it.toDocument() }.filter { it.kind != SyncKind.WORKOUT }.forEach {
            assertEquals(Parsed.Failed("deleted"), parse(it.with("deleted", true)))
        }
    }

    @Test
    fun `an unknown extra field is ignored`() {
        items.forEach {
            assertEquals(Parsed.Item(it), parse(it.toDocument().with("colour", "red")))
        }
    }

    @Test
    fun `an unknown field inside a set is ignored`() {
        val document = workout.toDocument()
        val set = (document.fields["sets"] as List<*>).single() as Map<*, *>

        assertEquals(
            Parsed.Item(workout),
            parse(document.with("sets", listOf(set + ("colour" to "red"))))
        )
    }

    /** The workout's document with its one set's fields changed. */
    private fun workoutWithSet(change: (Map<Any?, Any?>) -> Map<Any?, Any?>): CloudDocument {
        val document = workout.toDocument()
        val set = (document.fields["sets"] as List<*>).single() as Map<*, *>
        return document.with("sets", listOf(change(set.toMap())))
    }

    @Test
    fun `a set without the warm-up mark is a working set, in either format`() {
        val without = workoutWithSet { it - "isWarmUp" }

        assertEquals(Parsed.Item(workout), parse(without))
        assertEquals(Parsed.Item(workout), parse(without.with("format", 1L)))
    }

    @Test
    fun `a set marked as a warm-up is read as one`() {
        val marked = workoutWithSet { it + ("isWarmUp" to true) }

        assertEquals(
            Parsed.Item(workout.copy(sets = workout.sets.map { it.copy(isWarmUp = true) })),
            parse(marked)
        )
    }

    @Test
    fun `a warm-up mark that is neither true nor false is named`() {
        listOf(null, "true", 1L).forEach { value ->
            assertEquals(
                Parsed.Failed("sets[0].isWarmUp"),
                parse(workoutWithSet { it + ("isWarmUp" to value) })
            )
        }
    }

    /** The items that can have a note, each with one. */
    private val noted =
        listOf(
            workout.copy(workout = workout.workout.copy(note = "Slept badly")),
            CloudItem.OwnExercise(
                ExerciseEntity("x", "X", "lats", "other", null, isCustom = true, note = "Seat 4"),
                4_000
            ),
            CloudItem.BuiltInExercise("y", 65, "Seat 4", null, 5_000)
        )

    @Test
    fun `a document from before notes has none, in either older format`() {
        noted.forEach { item ->
            val document = item.toDocument().without("note")
            listOf(1L, 2L).forEach {
                assertEquals(
                    Parsed.Item(item.withoutNote()),
                    parse(document.with("format", it))
                )
            }
        }
    }

    @Test
    fun `an empty note field is no note`() {
        noted.forEach {
            assertEquals(Parsed.Item(it.withoutNote()), parse(it.toDocument().with("note", null)))
        }
    }

    @Test
    fun `a note that isn't text is named`() {
        noted.forEach {
            assertEquals(Parsed.Failed("note"), parse(it.toDocument().with("note", 4L)))
        }
    }

    @Test
    fun `line breaks and emoji in a note come back`() {
        val item = CloudItem.BuiltInExercise("y", 65, "Seat 4\nPin 7 \uD83D\uDCAA", null, 5_000)

        assertEquals(Parsed.Item(item), parse(item.toDocument()))
    }

    private fun setPart(value: Any?) = workoutWithSet { it + ("lbPartGrams" to value) }

    private fun parsedPart(lbPartGrams: Long?) =
        Parsed.Item(workout.copy(sets = workout.sets.map { it.copy(lbPartGrams = lbPartGrams) }))

    @Test
    fun `a set from before mixed weights has no lb part, in every older format`() {
        val without = workoutWithSet { it - "lbPartGrams" }

        listOf(1L, 2L, 3L).forEach {
            assertEquals(parsedPart(null), parse(without.with("format", it)))
        }
        assertEquals(parsedPart(null), parse(setPart(null)))
    }

    @Test
    fun `an lb part within the total is read, and one outside it is dropped`() {
        assertEquals(parsedPart(0), parse(setPart(0L)))
        assertEquals(parsedPart(2_500), parse(setPart(2_500L)))
        assertEquals(parsedPart(null), parse(setPart(2_501L)))
        assertEquals(parsedPart(null), parse(setPart(-1L)))
    }

    @Test
    fun `an lb part that isn't a whole number is named`() {
        listOf("2000", 2_000.0, true).forEach {
            assertEquals(Parsed.Failed("sets[0].lbPartGrams"), parse(setPart(it)))
        }
    }

    /** An own and a built-in exercise, each with a unit of its own. */
    private val inPounds =
        listOf(
            CloudItem.OwnExercise(
                ExerciseEntity(
                    "x",
                    "X",
                    "lats",
                    "other",
                    null,
                    isCustom = true,
                    weightUnit = WeightUnit.LBS
                ),
                4_000
            ),
            CloudItem.BuiltInExercise("y", 65, null, WeightUnit.LBS, 5_000)
        )

    private fun CloudItem.withoutUnit(): CloudItem = when (this) {
        is CloudItem.OwnExercise -> copy(exercise = exercise.copy(weightUnit = null))
        is CloudItem.BuiltInExercise -> copy(weightUnit = null)
        else -> this
    }

    @Test
    fun `an exercise from before units, or with an empty one, has none`() {
        inPounds.forEach { item ->
            val none = Parsed.Item(item.withoutUnit())
            listOf(1L, 2L, 3L).forEach {
                val older = item.toDocument().without("weightUnit").with("format", it)
                assertEquals(none, parse(older))
            }
            assertEquals(none, parse(item.toDocument().with("weightUnit", null)))
        }
    }

    @Test
    fun `a unit this app doesn't know, or that isn't text, is named`() {
        inPounds.forEach { item ->
            listOf("STONE", "lbs", 1L).forEach {
                assertEquals(
                    Parsed.Failed("weightUnit"),
                    parse(item.toDocument().with("weightUnit", it))
                )
            }
        }
    }

    /** An own and a built-in exercise, each per side on a bar. */
    private val perSide =
        listOf(
            CloudItem.OwnExercise(
                ExerciseEntity(
                    "x",
                    "X",
                    "lats",
                    "other",
                    0,
                    isCustom = true,
                    perSide = true,
                    barGrams = 15_000
                ),
                4_000
            ),
            CloudItem.BuiltInExercise("y", 0, null, null, 5_000, perSide = true, barGrams = 0)
        )

    private fun CloudItem.loaded(perSide: Boolean, barGrams: Long?): CloudItem = when (this) {
        is CloudItem.OwnExercise ->
            copy(exercise = exercise.copy(perSide = perSide, barGrams = barGrams))

        is CloudItem.BuiltInExercise -> copy(perSide = perSide, barGrams = barGrams)

        else -> this
    }

    @Test
    fun `an exercise per side or with a bar comes back`() {
        perSide.forEach { assertEquals(Parsed.Item(it), parse(it.toDocument())) }
    }

    @Test
    fun `an exercise from before per side reads as off with no bar picked`() {
        perSide.forEach { item ->
            val none = Parsed.Item(item.loaded(false, null))
            listOf(1L, 2L, 3L, 4L).forEach {
                val older = item.toDocument().without("perSide").without("barGrams")
                assertEquals(none, parse(older.with("format", it)))
            }
            assertEquals(
                none,
                parse(item.toDocument().with("perSide", null).with("barGrams", null))
            )
        }
    }

    @Test
    fun `a bar outside 0 to 100 kg is dropped`() {
        perSide.forEach { item ->
            listOf(-1L, 100_001L, Long.MAX_VALUE).forEach {
                assertEquals(
                    Parsed.Item(item.loaded(true, null)),
                    parse(item.toDocument().with("barGrams", it))
                )
            }
            listOf(0L, 100_000L).forEach {
                assertEquals(
                    Parsed.Item(item.loaded(true, it)),
                    parse(item.toDocument().with("barGrams", it))
                )
            }
        }
    }

    @Test
    fun `a per-side mark or a bar of another type is named`() {
        perSide.forEach { item ->
            assertEquals(
                Parsed.Failed("perSide"),
                parse(item.toDocument().with("perSide", "true"))
            )
            assertEquals(
                Parsed.Failed("barGrams"),
                parse(item.toDocument().with("barGrams", "20000"))
            )
        }
    }

    private fun CloudItem.withoutNote(): CloudItem = when (this) {
        is CloudItem.Workout -> copy(workout = workout.copy(note = null))
        is CloudItem.OwnExercise -> copy(exercise = exercise.copy(note = null))
        is CloudItem.BuiltInExercise -> copy(note = null)
        else -> this
    }
}
