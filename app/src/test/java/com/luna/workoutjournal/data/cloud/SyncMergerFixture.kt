package com.luna.workoutjournal.data.cloud

import com.luna.workoutjournal.data.ExerciseSeeder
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
import com.luna.workoutjournal.data.db.rows
import com.luna.workoutjournal.data.db.testDatabase
import com.luna.workoutjournal.domain.HeatLevel
import com.luna.workoutjournal.domain.WeightUnit
import java.time.Instant
import java.time.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull

/** A phone, a cloud and the merge between them, with what tests put in both. */
abstract class SyncMergerFixture {
    protected val database = testDatabase()
    protected val exercises = database.exerciseDao()
    protected val playlists = database.playlistDao()
    protected val workouts = database.workoutDao()
    protected val sync = database.syncDao()

    protected val list =
        """[{"id":"bench","name":"Bench","muscle":"chest","equipment":"barbell","share":0},
            {"id":"pullup","name":"Pull-up","muscle":"lats","equipment":"body only","share":100}]"""
    protected val seeder = ExerciseSeeder(database) { list }
    protected val reader = DocumentReader(database, seeder)
    protected val cloud = FakeCloudStore()
    protected val memory = FakeSyncMemory()
    protected val logged = mutableListOf<String>()
    protected var uid: String? = "ana"

    /** Run after the server has answered and before the merge hears of it. */
    protected var during by cloud::afterRead
    protected val merger =
        SyncMerger(database, reader, seeder, cloud, { uid }, memory, logged::add) {
            Instant.ofEpochMilli(NOW)
        }

    @After
    fun close() = database.close()

    protected fun inCloud(vararg items: CloudItem) =
        items.forEach { cloud.put("ana", it.toDocument()) }

    /** Saves [item] as the phone would hold it, marked at its `changedAt` unless that is 0. */
    protected suspend fun onPhone(vararg items: CloudItem) {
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

    protected suspend fun merge() = merger.merge("ana")

    protected suspend fun merged() = assertEquals(MergeResult.Done, merge())

    protected suspend fun phone(kind: SyncKind, id: String): CloudItem? =
        reader.read(kind, id)?.let { (parse(it) as Parsed.Item).item }

    protected suspend fun phonePlaylist(id: String) =
        phone(SyncKind.PLAYLIST, id) as CloudItem.Playlist

    protected suspend fun phoneWorkout(id: String) =
        phone(SyncKind.WORKOUT, id) as CloudItem.Workout

    protected suspend fun phoneSettings() =
        phone(SyncKind.SETTINGS, SETTINGS_SYNC_ID) as CloudItem.Settings

    protected suspend fun pending() = sync.pending().map { it.kind to it.itemId }.toSet()

    protected suspend fun isPending(kind: SyncKind, id: String) =
        sync.get(kind, id)?.pending == true

    /** Everything pending reaches the cloud and is confirmed. */
    protected suspend fun upload() = sync.pending().forEach {
        cloud.put("ana", checkNotNull(reader.read(it.kind, it.itemId)))
        sync.confirm(it.kind, it.itemId, it.changedAt)
    }

    /** Merged here before: settings are no longer the cloud's just for being there. */
    protected fun mergedBefore() {
        memory.lastAccount = "ana"
    }

    protected val settingsKey = SyncKind.SETTINGS to SETTINGS_SYNC_ID

    protected suspend fun openRows() = database.rows().filter { "open" in it }

    protected suspend fun stops(result: MergeResult) {
        val rows = database.rows()

        assertEquals(result, merge())

        assertEquals(rows, database.rows())
        assertNull(memory.mergedAccount)
        assertNull(memory.lastAccount)
    }

    protected fun entries(playlistId: String, exerciseIds: List<String>) =
        exerciseIds.mapIndexed { position, exerciseId ->
            val id = "$playlistId-$exerciseId"
            PlaylistExerciseEntity(id, playlistId, exerciseId, position, 3, 8)
        }

    protected fun playlist(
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

    protected fun workout(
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

    protected fun own(
        id: String,
        name: String = id,
        changedAt: Long = 100,
        hiddenAt: Long? = null
    ) = CloudItem.OwnExercise(
        ExerciseEntity(id, name, "lats", "other", 40, hiddenAt = hiddenAt, isCustom = true),
        changedAt
    )

    protected fun places(vararg playlistIds: String) = playlistIds.mapIndexed { position, id ->
        RotationItemEntity("place-$id", id, position)
    }

    protected fun settings(
        changedAt: Long = 100,
        bodyWeight: Long? = 70_000,
        rest: Int = 90,
        rotation: List<RotationItemEntity> = emptyList(),
        next: String? = rotation.firstOrNull()?.id,
        unit: WeightUnit = WeightUnit.KG
    ) = CloudItem.Settings(bodyWeight, rest, unit, rotation, next, changedAt)

    protected companion object {
        const val NOW = 10_000L
    }
}
