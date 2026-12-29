package com.luna.workoutjournal.data.cloud

import com.luna.workoutjournal.data.ExerciseSeeder
import com.luna.workoutjournal.data.RoomPlaylistRepository
import com.luna.workoutjournal.data.db.ExerciseEntity
import com.luna.workoutjournal.data.db.LoggedSetEntity
import com.luna.workoutjournal.data.db.PlaylistEntity
import com.luna.workoutjournal.data.db.PlaylistExerciseEntity
import com.luna.workoutjournal.data.db.RotationItemEntity
import com.luna.workoutjournal.data.db.SETTINGS_SYNC_ID
import com.luna.workoutjournal.data.db.SettingsEntity
import com.luna.workoutjournal.data.db.SyncItemEntity
import com.luna.workoutjournal.data.db.SyncKind
import com.luna.workoutjournal.data.db.WorkoutEntity
import com.luna.workoutjournal.data.db.WorkoutExerciseEntity
import com.luna.workoutjournal.data.db.failWhen
import com.luna.workoutjournal.data.db.rows
import com.luna.workoutjournal.data.db.testDatabase
import com.luna.workoutjournal.domain.HeatLevel
import com.luna.workoutjournal.domain.WeightUnit
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val NOW = 10_000L

private fun entries(playlistId: String, exerciseIds: List<String>) =
    exerciseIds.mapIndexed { position, exerciseId ->
        PlaylistExerciseEntity("$playlistId-$exerciseId", playlistId, exerciseId, position, 3, 8)
    }

private fun playlist(
    id: String,
    name: String = id,
    changedAt: Long = 100,
    exercises: List<String> = listOf("bench"),
    hiddenAt: Long? = null
) = CloudItem.Playlist(
    PlaylistEntity(id, name, hiddenAt),
    entries(id, exercises),
    changedAt
)

private fun workout(
    id: String,
    playlistId: String = "pull",
    changedAt: Long = 100,
    reps: Int = 8,
    exerciseId: String = "bench",
    level: HeatLevel = HeatLevel.THREE,
    volumeGrams: Long = 320_000
) = CloudItem.Workout(
    WorkoutEntity(
        id = id,
        playlistId = playlistId,
        date = LocalDate.of(2026, 12, 1),
        startedAt = 100,
        finishedAt = 200,
        volumeGrams = volumeGrams,
        usualGrams = 7,
        level = level
    ),
    listOf(WorkoutExerciseEntity("$id-list", id, exerciseId, 0, 3, 8)),
    listOf(LoggedSetEntity("$id-set", id, exerciseId, 1, 40_000, reps, 0, 0, 150, 1)),
    changedAt
)

private fun own(id: String, name: String = id, changedAt: Long = 100, hiddenAt: Long? = null) =
    CloudItem.OwnExercise(
        ExerciseEntity(id, name, "lats", "other", 40, hiddenAt = hiddenAt, isCustom = true),
        changedAt
    )

/** An own exercise "curl", deleted at [changedAt]. */
private fun deleted(changedAt: Long = 100) = own("curl", changedAt = changedAt, hiddenAt = 50)

private fun places(vararg playlistIds: String) = playlistIds.mapIndexed { position, id ->
    RotationItemEntity("place-$id", id, position)
}

private fun settings(
    changedAt: Long = 100,
    bodyWeight: Long? = 70_000,
    rest: Int = 90,
    rotation: List<RotationItemEntity> = emptyList(),
    next: String? = rotation.firstOrNull()?.id,
    unit: WeightUnit = WeightUnit.KG
) = CloudItem.Settings(bodyWeight, rest, unit, rotation, next, changedAt)

class SyncMergerTest {
    private val database = testDatabase()
    private val exercises = database.exerciseDao()
    private val playlists = database.playlistDao()
    private val workouts = database.workoutDao()
    private val sync = database.syncDao()

    private val list =
        """[{"id":"bench","name":"Bench","muscle":"chest","equipment":"barbell","share":0},
            {"id":"pullup","name":"Pull-up","muscle":"lats","equipment":"body only","share":100}]"""
    private val seeder = ExerciseSeeder(database) { list }
    private val reader = DocumentReader(database, seeder)
    private val cloud = FakeCloudStore()
    private val memory = FakeSyncMemory()
    private val logged = mutableListOf<String>()
    private var uid: String? = "ana"

    /** Run after the server has answered and before the merge hears of it. */
    private var during by cloud::afterRead
    private val merger =
        SyncMerger(database, reader, seeder, cloud, { uid }, memory, logged::add) {
            Instant.ofEpochMilli(NOW)
        }

    @After
    fun close() = database.close()

    private fun inCloud(vararg items: CloudItem) =
        items.forEach { cloud.put("ana", it.toDocument()) }

    /** Saves [item] as the phone would hold it, marked at its `changedAt` unless that is 0. */
    private suspend fun onPhone(vararg items: CloudItem) {
        seeder.seed()
        for (item in items) {
            when (item) {
                is CloudItem.Playlist -> {
                    playlists.insert(item.playlist)
                    item.exercises.forEach { playlists.insert(it) }
                }

                is CloudItem.Workout -> {
                    workouts.insert(item.workout)
                    item.exercises.forEach { workouts.insert(it) }
                    item.sets.forEach { workouts.insert(it) }
                }

                is CloudItem.DeletedWorkout -> Unit

                is CloudItem.OwnExercise -> exercises.insert(item.exercise)

                is CloudItem.BuiltInExercise -> exercises.update(
                    checkNotNull(exercises.get(item.id))
                        .copy(
                            bodyWeightSharePercent = item.sharePercent,
                            note = item.note,
                            weightUnit = item.weightUnit,
                            perSide = item.perSide,
                            barGrams = item.barGrams
                        )
                )

                is CloudItem.Settings -> {
                    item.rotation.forEach { database.rotationDao().insert(it) }
                    database.settingsDao().save(
                        SettingsEntity(
                            bodyWeightGrams = item.bodyWeightGrams,
                            defaultRestSeconds = item.defaultRestSeconds,
                            unit = item.unit,
                            nextRotationItemId = item.nextRotationItemId,
                            exerciseListVersion = 1
                        )
                    )
                }
            }
            val kind = item.toDocument().kind
            if (item.changedAt != 0L) {
                val deleted = item is CloudItem.DeletedWorkout
                sync.save(SyncItemEntity(kind, item.id, item.changedAt, deleted, pending = false))
            }
        }
    }

    private suspend fun merge() = merger.merge("ana")

    private suspend fun merged() = assertEquals(MergeResult.Done, merge())

    private suspend fun phone(kind: SyncKind, id: String): CloudItem? =
        reader.read(kind, id)?.let { (parse(it) as Parsed.Item).item }

    private suspend fun phonePlaylist(id: String) =
        phone(SyncKind.PLAYLIST, id) as CloudItem.Playlist

    private suspend fun phoneWorkout(id: String) = phone(SyncKind.WORKOUT, id) as CloudItem.Workout

    private suspend fun phoneSettings() =
        phone(SyncKind.SETTINGS, SETTINGS_SYNC_ID) as CloudItem.Settings

    private suspend fun pending() = sync.pending().map { it.kind to it.itemId }.toSet()

    private suspend fun isPending(kind: SyncKind, id: String) = sync.get(kind, id)?.pending == true

    /** Everything pending reaches the cloud and is confirmed. */
    private suspend fun upload() = sync.pending().forEach {
        cloud.put("ana", checkNotNull(reader.read(it.kind, it.itemId)))
        sync.confirm(it.kind, it.itemId, it.changedAt)
    }

    /** Merged here before: settings are no longer the cloud's just for being there. */
    private fun mergedBefore() {
        memory.lastAccount = "ana"
    }

    @Test
    fun `an empty phone gets everything`() = runTest {
        val items = arrayOf(
            own("mine"),
            CloudItem.BuiltInExercise("pullup", 90, null, null, 100),
            playlist("pull", "Pull", exercises = listOf("pullup", "mine")),
            playlist("old", "Old", hiddenAt = 50),
            workout("done"),
            CloudItem.DeletedWorkout("gone", 100),
            settings(rest = 60, rotation = places("pull"), unit = WeightUnit.LBS)
        )
        inCloud(*items)

        merged()

        items.forEach {
            val document = it.toDocument()
            assertEquals(document, reader.read(document.kind, document.id))
        }
        assertEquals(items.size, reader.readAll().size)
        assertEquals(emptySet<Any>(), pending())
    }

    /** [workout]'s document as the version of the app before warm-ups wrote it. */
    private fun beforeWarmUps(workout: CloudItem.Workout): CloudDocument {
        val document = workout.toDocument()
        val sets = (document.fields["sets"] as List<*>).map { (it as Map<*, *>) - "isWarmUp" }
        return document.copy(
            fields = document.fields + ("format" to 1L) + ("sets" to sets) - "note"
        )
    }

    @Test
    fun `an empty phone gets a warm-up 1 beside a set 1`() = runTest {
        val set = workout("done").sets.single()
        val done = workout("done").copy(
            sets = listOf(set.copy(id = "warm", isWarmUp = true), set.copy(sequence = 2))
        )
        inCloud(playlist("pull"), done)

        merged()

        assertEquals(done, phoneWorkout("done"))
    }

    @Test
    fun `a workout from before warm-ups comes as working sets`() = runTest {
        inCloud(playlist("pull"))
        cloud.put("ana", beforeWarmUps(workout("done")))

        merged()

        assertEquals(workout("done"), phoneWorkout("done"))
    }

    @Test
    fun `a workout from before warm-ups is the same as the phone's`() = runTest {
        onPhone(playlist("pull"), workout("done"))
        inCloud(playlist("pull"))
        cloud.put("ana", beforeWarmUps(workout("done")))
        mergedBefore()
        val before = sync.get(SyncKind.WORKOUT, "done")

        merged()

        assertEquals(before, sync.get(SyncKind.WORKOUT, "done"))
        assertEquals(workout("done"), phoneWorkout("done"))
    }

    @Test
    fun `a newer workout from before warm-ups with the same sets isn't written again`() = runTest {
        onPhone(playlist("pull"), workout("done", changedAt = 100))
        inCloud(playlist("pull"))
        cloud.put("ana", beforeWarmUps(workout("done", changedAt = 200)))
        mergedBefore()
        // Writing the cloud's over the phone's would start by removing its sets.
        database.failWhen("DELETE ON logged_set")

        merged()

        assertEquals(false, isPending(SyncKind.WORKOUT, "done"))
        assertEquals(200L, sync.get(SyncKind.WORKOUT, "done")?.changedAt)
    }

    @Test
    fun `an empty cloud gets everything`() = runTest {
        onPhone(
            own("mine", changedAt = 0),
            CloudItem.BuiltInExercise("pullup", 90, null, null, 0),
            playlist("pull", changedAt = 0),
            workout("done", changedAt = 0),
            CloudItem.DeletedWorkout("gone", 100),
            settings(changedAt = 0, rotation = places("pull"))
        )
        val documents = reader.readAll().map { it.kind to it.id }.toSet()

        merged()

        assertEquals(documents, pending())
        // Marked, so none goes up as old as never changed.
        assertTrue(sync.pending().all { it.changedAt >= NOW })
        assertEquals(true, sync.get(SyncKind.WORKOUT, "gone")?.deleted)
    }

    @Test
    fun `a phone item never marked is older than any cloud one`() = runTest {
        onPhone(playlist("pull", "Mine", changedAt = 0, exercises = listOf("pullup")))
        inCloud(playlist("pull", "Theirs", changedAt = 1))

        merged()

        assertEquals(playlist("pull", "Theirs", changedAt = 1), phonePlaylist("pull"))
        assertEquals(false, isPending(SyncKind.PLAYLIST, "pull"))
    }

    @Test
    fun `a newer cloud item wins whole`() = runTest {
        onPhone(playlist("pull", "Old", changedAt = 100, exercises = listOf("bench", "pullup")))
        sync.mark(SyncKind.PLAYLIST, "pull", now = 150)
        val theirs = playlist("pull", "New", changedAt = 200, exercises = listOf("pullup"))
        inCloud(theirs)

        merged()

        assertEquals(theirs, phonePlaylist("pull"))
        assertEquals(false, isPending(SyncKind.PLAYLIST, "pull"))
    }

    @Test
    fun `a newer phone item wins whole and goes up again`() = runTest {
        val mine = playlist("pull", "New", changedAt = 300, exercises = listOf("pullup"))
        onPhone(mine)
        inCloud(playlist("pull", "Old", changedAt = 200, exercises = listOf("bench")))

        merged()

        assertEquals(mine.copy(changedAt = NOW), phonePlaylist("pull"))
        assertEquals(true, isPending(SyncKind.PLAYLIST, "pull"))
    }

    @Test
    fun `an item already as the cloud has it is left alone`() = runTest {
        onPhone(playlist("pull", changedAt = 200))
        sync.mark(SyncKind.PLAYLIST, "pull", now = 300)
        inCloud(playlist("pull", changedAt = 300))
        val before = sync.get(SyncKind.PLAYLIST, "pull")

        merged()

        // Still pending: the server may not have it yet, only this app's own cache.
        assertEquals(before, sync.get(SyncKind.PLAYLIST, "pull"))
    }

    @Test
    fun `the newer side of a workout wins whole`() = runTest {
        onPhone(
            playlist("pull"),
            workout("theirs", changedAt = 100, reps = 1),
            workout("mine", changedAt = 300, reps = 2)
        )
        val newer = workout("theirs", changedAt = 200, reps = 12, exerciseId = "pullup")
        inCloud(playlist("pull"), newer, workout("mine", changedAt = 200, reps = 9))

        merged()

        assertEquals(newer, phoneWorkout("theirs"))
        assertEquals(2, phoneWorkout("mine").sets.single().reps)
        assertEquals(true, isPending(SyncKind.WORKOUT, "mine"))
    }

    @Test
    fun `the newer side of an exercise wins`() = runTest {
        onPhone(
            own("theirs", "Before", changedAt = 100),
            own("mine", "Kept", changedAt = 300),
            CloudItem.BuiltInExercise("pullup", 80, null, null, 100)
        )
        inCloud(
            own("theirs", "After", changedAt = 200),
            own("mine", "Dropped", changedAt = 200),
            CloudItem.BuiltInExercise("pullup", 70, null, null, 200),
            CloudItem.BuiltInExercise("bench", 10, null, null, 200)
        )

        merged()

        assertEquals("After", exercises.get("theirs")?.name)
        assertEquals("Kept", exercises.get("mine")?.name)
        assertEquals(70, exercises.get("pullup")?.bodyWeightSharePercent)
        assertEquals(10, exercises.get("bench")?.bodyWeightSharePercent)
        assertEquals("Bench", exercises.get("bench")?.name)
        assertEquals(true, isPending(SyncKind.EXERCISE, "mine"))
    }

    @Test
    fun `an empty phone gets every kind of note`() = runTest {
        val done = workout("done")
        val mine = own("mine")
        inCloud(
            mine.copy(exercise = mine.exercise.copy(note = "Own note")),
            CloudItem.BuiltInExercise("pullup", 100, "Built-in note", null, 100),
            playlist("pull"),
            settings(),
            done.copy(workout = done.workout.copy(note = "Slept badly"))
        )

        merged()

        assertEquals("Own note", exercises.get("mine")?.note)
        assertEquals("Built-in note", exercises.get("pullup")?.note)
        assertEquals("Slept badly", phoneWorkout("done").workout.note)
        assertEquals(emptySet<Any>(), pending())
    }

    @Test
    fun `the newer copy of a built-in exercise wins share and note together`() = runTest {
        onPhone(
            CloudItem.BuiltInExercise("pullup", 80, "Phone", null, 100),
            CloudItem.BuiltInExercise("bench", 5, "Kept", null, 300)
        )
        inCloud(
            CloudItem.BuiltInExercise("pullup", 70, null, null, 200),
            CloudItem.BuiltInExercise("bench", 10, "Dropped", null, 200)
        )

        merged()

        assertEquals(
            70 to null,
            exercises.get("pullup")?.let {
                it.bodyWeightSharePercent to it.note
            }
        )
        assertEquals(
            5 to "Kept",
            exercises.get("bench")?.let {
                it.bodyWeightSharePercent to it.note
            }
        )
    }

    @Test
    fun `an empty phone gets every lb part and exercise unit`() = runTest {
        val done = workout("done")
        val mine = own("mine")
        val parts = done.sets.map { it.copy(weightGrams = 40_412, lbPartGrams = 20_412) }
        inCloud(
            mine.copy(exercise = mine.exercise.copy(weightUnit = WeightUnit.LBS)),
            CloudItem.BuiltInExercise("pullup", 100, null, WeightUnit.KG, 100),
            playlist("pull"),
            settings(),
            done.copy(sets = parts)
        )

        merged()

        assertEquals(WeightUnit.LBS, exercises.get("mine")?.weightUnit)
        assertEquals(WeightUnit.KG, exercises.get("pullup")?.weightUnit)
        assertEquals(parts, phoneWorkout("done").sets)
        assertEquals(emptySet<Any>(), pending())
    }

    @Test
    fun `the newer copy of an exercise wins its unit with the rest`() = runTest {
        val mine = own("mine", changedAt = 100)
        onPhone(
            mine.copy(exercise = mine.exercise.copy(weightUnit = WeightUnit.LBS)),
            CloudItem.BuiltInExercise("pullup", 100, null, WeightUnit.LBS, 100),
            CloudItem.BuiltInExercise("bench", 0, null, WeightUnit.KG, 300)
        )
        inCloud(
            own("mine", changedAt = 200),
            CloudItem.BuiltInExercise("pullup", 100, null, WeightUnit.KG, 200),
            CloudItem.BuiltInExercise("bench", 0, null, null, 200)
        )

        merged()

        assertNull(exercises.get("mine")?.weightUnit)
        assertEquals(WeightUnit.KG, exercises.get("pullup")?.weightUnit)
        assertEquals(WeightUnit.KG, exercises.get("bench")?.weightUnit)
    }

    @Test
    fun `newer documents from before mixed weights merge without writing what is the same`() =
        runTest {
            fun items(changedAt: Long) = listOf(
                workout("done", changedAt = changedAt),
                own("mine", changedAt = changedAt),
                CloudItem.BuiltInExercise("pullup", 90, null, null, changedAt)
            )
            onPhone(playlist("pull"), *items(100).toTypedArray())
            inCloud(playlist("pull"))
            items(200).forEach {
                val document = it.toDocument()
                val sets = (document.fields["sets"] as List<*>?)
                    ?.map { set -> (set as Map<*, *>) - "lbPartGrams" }
                val older = document.fields - "weightUnit" + ("format" to 3L) +
                    (if (sets == null) emptyMap() else mapOf("sets" to sets))
                cloud.put("ana", document.copy(fields = older))
            }
            mergedBefore()
            listOf("exercise", "workout", "logged_set").forEach { table ->
                listOf("INSERT", "UPDATE", "DELETE").forEach {
                    database.failWhen("$it ON $table", name = "fail_${it}_$table")
                }
            }

            merged()

            items(200).forEach {
                val mark = sync.get(it.kind, it.id)
                assertEquals(200L to false, mark?.changedAt to mark?.pending)
            }
        }

    @Test
    fun `newer documents from before notes merge without writing what is the same`() = runTest {
        fun items(changedAt: Long) = listOf(
            workout("done", changedAt = changedAt),
            own("mine", changedAt = changedAt),
            CloudItem.BuiltInExercise("pullup", 90, null, null, changedAt)
        )
        onPhone(playlist("pull"), *items(100).toTypedArray())
        inCloud(playlist("pull"))
        items(200).forEach {
            val document = it.toDocument()
            cloud.put("ana", document.copy(fields = document.fields - "note" + ("format" to 2L)))
        }
        mergedBefore()
        listOf("exercise", "workout").forEach { table ->
            listOf("INSERT", "UPDATE", "DELETE").forEach {
                database.failWhen("$it ON $table", name = "fail_${it}_$table")
            }
        }

        merged()

        items(200).forEach {
            val mark = sync.get(it.kind, it.id)
            assertEquals(200L to false, mark?.changedAt to mark?.pending)
        }
    }

    @Test
    fun `a workout the cloud deleted goes, even when edited here later`() = runTest {
        onPhone(playlist("pull"), workout("done", changedAt = 500))
        inCloud(playlist("pull"), CloudItem.DeletedWorkout("done", 200))

        merged()

        assertNull(workouts.get("done"))
        assertEquals(emptyList<LoggedSetEntity>(), workouts.sets("done"))
        assertEquals(CloudItem.DeletedWorkout("done", 200), phone(SyncKind.WORKOUT, "done"))
        assertEquals(false, isPending(SyncKind.WORKOUT, "done"))
    }

    @Test
    fun `a workout deleted here stays gone, even when edited in the cloud later`() = runTest {
        onPhone(playlist("pull"), CloudItem.DeletedWorkout("done", 200))
        inCloud(playlist("pull"), workout("done", changedAt = 500))

        merged()

        assertNull(workouts.get("done"))
        assertEquals(true, sync.get(SyncKind.WORKOUT, "done")?.deleted)
        assertEquals(true, isPending(SyncKind.WORKOUT, "done"))
    }

    @Test
    fun `at the first merge the cloud's settings and rotation win, however old`() = runTest {
        onPhone(
            playlist("pull"),
            playlist("push"),
            settings(changedAt = 900, rest = 30, rotation = places("push", "pull"))
        )
        val theirs = settings(
            changedAt = 100,
            rest = 120,
            rotation = places("pull", "push"),
            unit = WeightUnit.LBS
        )
        inCloud(playlist("pull"), playlist("push"), theirs)

        merged()

        assertEquals(theirs, phoneSettings())
        assertEquals(false, isPending(SyncKind.SETTINGS, SETTINGS_SYNC_ID))
    }

    @Test
    fun `a phone that last had another account takes this one's settings`() = runTest {
        memory.lastAccount = "ben"
        onPhone(settings(changedAt = 900, rest = 30))
        inCloud(settings(changedAt = 100, rest = 120))

        merged()

        assertEquals(120, phoneSettings().defaultRestSeconds)
    }

    @Test
    fun `a new phone's defaults don't replace the cloud's settings`() = runTest {
        onPhone(settings(changedAt = 0, bodyWeight = null))
        val theirs = settings(rest = 120, unit = WeightUnit.LBS)
        inCloud(theirs)

        merged()

        assertEquals(theirs, phoneSettings())
        assertEquals(emptySet<Any>(), pending())
    }

    @Test
    fun `at the first merge the phone's own playlists keep their places, at the end`() = runTest {
        val rotation = places("new", "both", "gone-from-rotation") +
            RotationItemEntity("again", "new", 3)
        onPhone(
            playlist("new", changedAt = 0),
            playlist("both", changedAt = 0),
            playlist("gone-from-rotation", changedAt = 0),
            playlist("unplaced", changedAt = 0),
            settings(changedAt = 0, rotation = rotation, next = "place-new")
        )
        inCloud(
            playlist("theirs"),
            playlist("both", "both"),
            // In the cloud, but out of its rotation: not the phone's to put back.
            playlist("gone-from-rotation", "gone-from-rotation"),
            settings(rotation = places("theirs", "both"), next = "place-both")
        )

        merged()

        assertEquals(
            listOf(
                RotationItemEntity("place-theirs", "theirs", 0),
                RotationItemEntity("place-both", "both", 1),
                RotationItemEntity("place-new", "new", 2),
                RotationItemEntity("again", "new", 3)
            ),
            phoneSettings().rotation
        )
        assertEquals("place-both", phoneSettings().nextRotationItemId)
        assertEquals(true, isPending(SyncKind.SETTINGS, SETTINGS_SYNC_ID))
    }

    @Test
    fun `at the first merge the phone's body weight fills an empty one`() = runTest {
        onPhone(settings(changedAt = 0, bodyWeight = 80_000, rest = 30))
        inCloud(settings(bodyWeight = null, rest = 120))

        merged()

        assertEquals(80_000L, phoneSettings().bodyWeightGrams)
        assertEquals(120, phoneSettings().defaultRestSeconds)
        assertEquals(true, isPending(SyncKind.SETTINGS, SETTINGS_SYNC_ID))
    }

    @Test
    fun `later, the newer settings win whole`() = runTest {
        mergedBefore()
        onPhone(playlist("pull"), settings(changedAt = 300, bodyWeight = null, rest = 30))
        inCloud(playlist("pull"), settings(changedAt = 200, rest = 120, rotation = places("pull")))

        merged()

        assertEquals(
            settings(changedAt = NOW, bodyWeight = null, rest = 30),
            phoneSettings()
        )
        assertEquals(true, isPending(SyncKind.SETTINGS, SETTINGS_SYNC_ID))
    }

    @Test
    fun `later, newer cloud settings replace the phone's`() = runTest {
        mergedBefore()
        onPhone(
            playlist("pull"),
            settings(changedAt = 200, rest = 30, rotation = places("pull"))
        )
        val theirs = settings(changedAt = 300, bodyWeight = null, rest = 120)
        inCloud(playlist("pull"), theirs)

        merged()

        assertEquals(theirs, phoneSettings())
        assertEquals(false, isPending(SyncKind.SETTINGS, SETTINGS_SYNC_ID))
    }

    @Test
    fun `places of deleted playlists are dropped, and the first is next if it was one`() = runTest {
        mergedBefore()
        val rotation = places("first", "second", "third")
        onPhone(
            playlist("first"),
            playlist("second"),
            playlist("third"),
            settings(rotation = rotation, next = "place-second")
        )
        inCloud(
            playlist("first"),
            playlist("second", changedAt = 200, hiddenAt = 150),
            playlist("third"),
            settings(rotation = rotation, next = "place-second")
        )

        merged()

        assertEquals(
            places("first", "second", "third") - rotation[1],
            phoneSettings().rotation
        )
        assertEquals("place-first", phoneSettings().nextRotationItemId)
        assertEquals(true, isPending(SyncKind.SETTINGS, SETTINGS_SYNC_ID))
    }

    @Test
    fun `a place for a playlist that is nowhere is dropped`() = runTest {
        inCloud(playlist("pull"), settings(rotation = places("lost", "pull")))

        merged()

        assertEquals(listOf("pull"), phoneSettings().rotation.map { it.playlistId })
        assertEquals("place-pull", phoneSettings().nextRotationItemId)
    }

    @Test
    fun `the phone's playlist with a taken name is numbered and goes up`() = runTest {
        onPhone(playlist("mine", "push day", changedAt = 900))
        inCloud(playlist("theirs", "Push day"))

        merged()

        assertEquals("push day (2)", playlists.get("mine")?.name)
        assertEquals("Push day", playlists.get("theirs")?.name)
        assertEquals(setOf(SyncKind.PLAYLIST to "mine"), pending() - settingsKey)
    }

    private val settingsKey = SyncKind.SETTINGS to SETTINGS_SYNC_ID

    @Test
    fun `the number is the next free one`() = runTest {
        onPhone(playlist("mine", "Push", changedAt = 0))
        inCloud(playlist("one", "Push"), playlist("two", "Push (2)"))

        merged()

        assertEquals("Push (3)", playlists.get("mine")?.name)
    }

    @Test
    fun `a newer phone rename gives way to a cloud playlist of that name`() = runTest {
        onPhone(playlist("both", "Legs", changedAt = 900))
        inCloud(playlist("both", "Old", changedAt = 100), playlist("theirs", "Legs"))

        merged()

        assertEquals("Legs (2)", playlists.get("both")?.name)
        assertEquals("Legs", playlists.get("theirs")?.name)
    }

    @Test
    fun `a deleted playlist's name is free`() = runTest {
        onPhone(playlist("mine", "Push", changedAt = 0))
        inCloud(playlist("theirs", "Push", hiddenAt = 5))

        merged()

        assertEquals("Push", playlists.get("mine")?.name)
    }

    @Test
    fun `the phone's exercise with a taken name is numbered and goes up`() = runTest {
        onPhone(own("mine", "Curl", changedAt = 0))
        inCloud(own("theirs", "curl"))

        merged()

        assertEquals("Curl (2)", exercises.get("mine")?.name)
        assertEquals("curl", exercises.get("theirs")?.name)
        assertEquals(setOf(SyncKind.EXERCISE to "mine"), pending() - settingsKey)
    }

    @Test
    fun `per side and the bar reach an empty phone`() = runTest {
        val mine = own("mine", "Curl")
        inCloud(
            mine.copy(exercise = mine.exercise.copy(perSide = true, barGrams = 15_000)),
            CloudItem.BuiltInExercise("pullup", 100, null, null, 100, true, 0)
        )

        merged()

        assertEquals(
            listOf(true to 15_000L, true to 0L),
            listOf("mine", "pullup").map { id ->
                exercises.get(id)?.let { it.perSide to it.barGrams }
            }
        )
    }

    @Test
    fun `newer documents from before per side merge without writing what is the same`() = runTest {
        fun items(changedAt: Long) = listOf(
            own("mine", changedAt = changedAt),
            CloudItem.BuiltInExercise("pullup", 90, null, null, changedAt)
        )
        onPhone(*items(100).toTypedArray())
        items(200).forEach {
            val document = it.toDocument()
            val older = document.fields - "perSide" - "barGrams" + ("format" to 4L)
            cloud.put("ana", document.copy(fields = older))
        }
        mergedBefore()
        listOf("INSERT", "UPDATE", "DELETE").forEach {
            database.failWhen("$it ON exercise", name = "fail_$it")
        }

        merged()

        items(200).forEach {
            val mark = sync.get(it.kind, it.id)
            assertEquals(200L to false, mark?.changedAt to mark?.pending)
        }
    }

    @Test
    fun `an exercise numbered by a merge keeps its loading`() = runTest {
        val mine = own("mine", "Curl", changedAt = 0)
        onPhone(mine.copy(exercise = mine.exercise.copy(perSide = true, barGrams = 15_000)))
        inCloud(own("theirs", "curl"))

        merged()

        assertEquals(
            "Curl (2)" to (true to 15_000L),
            exercises.get("mine")?.let { it.name to (it.perSide to it.barGrams) }
        )
    }

    @Test
    fun `an exercise numbered by a merge keeps its unit`() = runTest {
        val mine = own("mine", "Curl", changedAt = 0)
        onPhone(mine.copy(exercise = mine.exercise.copy(weightUnit = WeightUnit.LBS)))
        inCloud(own("theirs", "curl"))

        merged()

        assertEquals(
            "Curl (2)" to WeightUnit.LBS,
            exercises.get("mine")?.let { it.name to it.weightUnit }
        )
    }

    @Test
    fun `an exercise numbered by a merge keeps its note`() = runTest {
        val mine = own("mine", "Curl", changedAt = 0)
        onPhone(mine.copy(exercise = mine.exercise.copy(note = "Seat 4")))
        inCloud(own("theirs", "curl"))

        merged()

        assertEquals("Curl (2)" to "Seat 4", exercises.get("mine")?.let { it.name to it.note })
    }

    @Test
    fun `an open workout is left as it is`() = runTest {
        onPhone(playlist("pull"), settings(rotation = places("pull")))
        val open = WorkoutEntity("open", "pull", LocalDate.of(2026, 12, 2), 300)
        workouts.insert(open)
        workouts.insert(WorkoutExerciseEntity("open-list", "open", "bench", 0, 3, 8))
        workouts.insert(LoggedSetEntity("open-set", "open", "bench", 1, 1, 1, 50_000, 0, 1, 1))
        val rows = openRows()
        inCloud(
            playlist("pull", "Renamed", changedAt = 500, exercises = listOf("pullup")),
            settings(changedAt = 500, bodyWeight = 90_000, rotation = places("pull"))
        )

        merged()

        assertEquals(rows, openRows())
        assertEquals("Renamed", playlists.get("pull")?.name)
    }

    private suspend fun openRows() = database.rows().filter { "open" in it }

    @Test
    fun `an open workout's playlist the cloud deleted stays and goes up again`() = runTest {
        val mine = playlist("pull")
        onPhone(mine, settings(rotation = places("pull")))
        workouts.insert(WorkoutEntity("open", "pull", LocalDate.of(2026, 12, 2), 300))
        workouts.insert(WorkoutExerciseEntity("open-list", "open", "bench", 0, 3, 8))
        val rows = openRows()
        inCloud(playlist("pull", changedAt = 500, hiddenAt = 400))

        merged()

        assertEquals(mine.copy(changedAt = NOW), phonePlaylist("pull"))
        assertEquals(true, isPending(SyncKind.PLAYLIST, "pull"))
        assertEquals(rows, openRows())
    }

    // A workout in the cloud has ended. It is open here only on a phone restored
    // from a backup made while it was.
    @Test
    fun `the cloud's finished copy of the open workout replaces it`() = runTest {
        onPhone(playlist("pull"))
        workouts.insert(WorkoutEntity("open", "pull", LocalDate.of(2026, 12, 2), 300))
        workouts.insert(WorkoutExerciseEntity("open-list", "open", "bench", 0, 3, 8))
        val theirs = workout("open")
        inCloud(playlist("pull"), theirs)

        merged()

        assertNull(workouts.open())
        assertEquals(theirs, phoneWorkout("open"))
        assertEquals(false, isPending(SyncKind.WORKOUT, "open"))
    }

    // The stale workout was finished on the restored phone before it signed in, so
    // it looks newer. Two finish times show it isn't an edit of the cloud's.
    @Test
    fun `a workout finished a second time gives way to the cloud's`() = runTest {
        val theirs = workout("done", changedAt = 100)
        val stale = theirs.copy(
            workout = theirs.workout.copy(finishedAt = theirs.workout.finishedAt!! - 1),
            sets = emptyList(),
            changedAt = 900
        )
        onPhone(playlist("pull"), stale)
        inCloud(playlist("pull"), theirs)

        merged()

        assertEquals(theirs, phoneWorkout("done"))
        assertEquals(false, isPending(SyncKind.WORKOUT, "done"))
    }

    @Test
    fun `a cloud deletion of the open workout removes it`() = runTest {
        onPhone(playlist("pull"))
        workouts.insert(WorkoutEntity("open", "pull", LocalDate.of(2026, 12, 2), 300))
        workouts.insert(WorkoutExerciseEntity("open-list", "open", "bench", 0, 3, 8))
        inCloud(playlist("pull"), CloudItem.DeletedWorkout("open", 100))

        merged()

        assertNull(workouts.get("open"))
        assertEquals(true, sync.get(SyncKind.WORKOUT, "open")?.deleted)
        assertEquals(false, isPending(SyncKind.WORKOUT, "open"))
    }

    @Test
    fun `a playlist deleted in the cloud isn't kept for a workout that has ended`() = runTest {
        onPhone(playlist("pull"))
        workouts.insert(WorkoutEntity("open", "pull", LocalDate.of(2026, 12, 2), 300))
        inCloud(playlist("pull", changedAt = 500, hiddenAt = 400), workout("open"))

        merged()

        assertEquals(400L, playlists.get("pull")?.hiddenAt)
    }

    @Test
    fun `saved results are kept as they are`() = runTest {
        // No sets add up to this volume, and it has no earlier workouts to be a best of.
        val theirs = workout("done", level = HeatLevel.NEW_BEST, volumeGrams = 1)
        inCloud(playlist("pull"), theirs)

        merged()

        assertEquals(theirs, phoneWorkout("done"))
    }

    private suspend fun stops(result: MergeResult) {
        val rows = database.rows()

        assertEquals(result, merge())

        assertEquals(rows, database.rows())
        assertNull(memory.mergedAccount)
        assertNull(memory.lastAccount)
    }

    /** A phone and a cloud with something to merge, that one more document can spoil. */
    private suspend fun somethingToMerge() {
        onPhone(playlist("mine", "Mine", changedAt = 0))
        inCloud(own("theirs"), playlist("pull", "Pull"), workout("done"), settings())
    }

    @Test
    fun `a newer format stops it`() = runTest {
        somethingToMerge()
        val later = playlist("later").toDocument()
        cloud.put("ana", later.copy(fields = later.fields + ("format" to 6L)))

        stops(MergeResult.NeedsUpdate)
    }

    @Test
    fun `an exercise this app doesn't have stops it`() = runTest {
        somethingToMerge()
        for (document in listOf(
            playlist("x", exercises = listOf("new-one")),
            workout("x", exerciseId = "new-one"),
            CloudItem.BuiltInExercise("new-one", 50, null, null, 100)
        )) {
            cloud.accounts.getValue("ana").keys.removeAll { it.second == "x" }
            inCloud(document)

            stops(MergeResult.NeedsUpdate)
        }
    }

    @Test
    fun `a document that can't be read stops it`() = runTest {
        somethingToMerge()
        val whole = playlist("broken").toDocument()
        cloud.put("ana", whole.copy(fields = whole.fields - "name"))

        stops(MergeResult.Failed)
        assertEquals(listOf("Can't read PLAYLIST broken: name"), logged)
    }

    @Test
    fun `a workout whose playlist is nowhere stops it`() = runTest {
        somethingToMerge()
        inCloud(workout("orphan", playlistId = "lost"))

        stops(MergeResult.Failed)
    }

    @Test
    fun `a failure halfway leaves every table as it was`() = runTest {
        somethingToMerge()
        // Exercises and playlists are in by the time the first set is written.
        database.failWhen("INSERT ON logged_set")

        stops(MergeResult.Failed)
    }

    @Test
    fun `no connection is offline, and any other error a failure`() = runTest {
        somethingToMerge()
        cloud.failure = CloudUnreachableException()
        stops(MergeResult.Offline)

        cloud.failure = IllegalStateException("permission denied")
        stops(MergeResult.Failed)
        // The class only: a message could hold what was saved.
        assertEquals(listOf("Merge failed: IllegalStateException"), logged)
    }

    @Test
    fun `a cancelled merge is cancelled, not failed`() = runTest {
        val reading = CompletableDeferred<Unit>()
        during = {
            reading.complete(Unit)
            awaitCancellation()
        }
        var result: MergeResult? = null
        val running = launch { result = merge() }
        reading.await()

        running.cancelAndJoin()

        assertNull(result)
        assertNull(memory.mergedAccount)
    }

    @Test
    fun `a change made during the download survives`() = runTest {
        mergedBefore()
        onPhone(
            playlist("pull", "Pull", changedAt = 100),
            settings(changedAt = 100, rotation = places("pull"))
        )
        // Newer than what the phone held when the download began, older than the edits.
        inCloud(
            playlist("pull", "Theirs", changedAt = 200),
            settings(changedAt = 200, rotation = places("pull"))
        )
        val repository =
            RoomPlaylistRepository(database, seeder) { Instant.ofEpochMilli(5_000) }
        during = {
            repository.rename("pull", "Back")
            repository.create("Legs")
        }

        merged()

        assertEquals("Back", playlists.get("pull")?.name)
        assertEquals(true, isPending(SyncKind.PLAYLIST, "pull"))
        assertEquals(setOf("Back", "Legs"), playlists.visible().map { it.name }.toSet())
        // The new playlist's place in the rotation too.
        assertEquals(2, phoneSettings().rotation.size)
    }

    @Test
    fun `a playlist made while the first merge downloads keeps its place`() = runTest {
        inCloud(playlist("pull"), settings(rotation = places("pull")))
        val repository =
            RoomPlaylistRepository(database, seeder) { Instant.ofEpochMilli(5_000) }
        during = { repository.create("Legs") }

        merged()

        assertEquals(2, phoneSettings().rotation.size)
        assertEquals("place-pull", phoneSettings().nextRotationItemId)
    }

    @Test
    fun `the account is remembered once merged`() = runTest {
        merged()

        assertEquals("ana", memory.mergedAccount)
        assertEquals("ana", memory.lastAccount)
    }

    /** A process killed between the two then merges again, and not as a first time. */
    @Test
    fun `the last account is remembered before the merged one`() = runTest {
        val written = mutableListOf<String>()
        val recording =
            object : SyncMemory by memory {
                override var mergedAccount: String?
                    get() = memory.mergedAccount
                    set(value) {
                        written += "merged"
                        memory.mergedAccount = value
                    }
                override var lastAccount: String?
                    get() = memory.lastAccount
                    set(value) {
                        written += "last"
                        memory.lastAccount = value
                    }
            }

        SyncMerger(database, reader, seeder, cloud, { uid }, recording) {
            Instant.ofEpochMilli(NOW)
        }.merge("ana")

        assertEquals(listOf("last", "merged"), written)
    }

    @Test
    fun `merging twice changes nothing`() = runTest {
        onPhone(
            own("mine", "Curl", changedAt = 0),
            playlist("push", "Push", changedAt = 0),
            workout("local", playlistId = "push", changedAt = 0),
            settings(changedAt = 0, bodyWeight = 80_000, rotation = places("push"))
        )
        inCloud(
            own("theirs", "Curl"),
            playlist("pull", "Push"),
            workout("done"),
            CloudItem.DeletedWorkout("gone", 100),
            CloudItem.BuiltInExercise("pullup", 90, null, null, 100),
            settings(bodyWeight = null, rotation = places("pull"))
        )
        merged()
        upload()
        val rows = database.rows()

        merged()

        assertEquals(rows, database.rows())
    }

    @Test
    fun `items a half-finished deletion took from the cloud are marked anew`() = runTest {
        mergedBefore()
        onPhone(
            playlist("pull", changedAt = 500),
            workout("done", changedAt = 20_000),
            settings(changedAt = 500, rotation = places("pull"))
        )
        sync.mark(SyncKind.WORKOUT, "done", now = 30_000)

        merged()

        assertEquals(
            setOf(SyncKind.PLAYLIST to "pull", SyncKind.WORKOUT to "done", settingsKey),
            pending()
        )
        assertEquals(30_001L, sync.get(SyncKind.WORKOUT, "done")?.changedAt)
        assertEquals(NOW, sync.get(SyncKind.PLAYLIST, "pull")?.changedAt)
    }

    @Test
    fun `nothing is read or merged for an account that isn't signed in`() = runTest {
        somethingToMerge()
        during = { throw AssertionError("asked") }

        for (other in listOf(null, "ben")) {
            uid = other
            stops(MergeResult.Failed)
        }
    }

    @Test
    fun `signing out or switching during the download merges nothing`() = runTest {
        somethingToMerge()
        for (other in listOf(null, "ben")) {
            uid = "ana"
            during = { uid = other }

            stops(MergeResult.Failed)
        }
    }

    @Test
    fun `an account change during the download stops it, even back to the same one`() = runTest {
        somethingToMerge()
        during = { merger.changeAccount { uid = "ana" } }

        stops(MergeResult.Failed)
    }

    @Test
    fun `a merge waits for an account change to end before it downloads`() = runTest {
        somethingToMerge()
        val changing = CompletableDeferred<Unit>()
        val done = CompletableDeferred<Unit>()
        val change = launch {
            merger.changeAccount {
                changing.complete(Unit)
                done.await()
                uid = null
            }
        }
        changing.await()
        var asked = false
        during = { asked = true }

        val result = async { merge() }
        repeat(10) { yield() }
        assertEquals(false, asked)
        done.complete(Unit)

        assertEquals(MergeResult.Failed, result.await())
        assertEquals(false, asked)
        change.join()
    }

    @Test
    fun `one merge at a time`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val reading = CompletableDeferred<Unit>()
        var reads = 0
        during = {
            reads++
            reading.complete(Unit)
            gate.await()
        }
        val first = async { merge() }
        val second = async { merge() }
        reading.await()
        repeat(10) { yield() }

        assertEquals(1, reads)
        gate.complete(Unit)

        assertEquals(MergeResult.Done, first.await())
        assertEquals(MergeResult.Done, second.await())
        assertEquals(2, reads)
        assertNotNull(memory.mergedAccount)
    }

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
