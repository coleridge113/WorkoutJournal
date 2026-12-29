package com.luna.workoutjournal.data.cloud

import com.luna.workoutjournal.data.db.AppDatabase
import com.luna.workoutjournal.data.db.ExerciseEntity
import com.luna.workoutjournal.data.db.RotationItemEntity
import com.luna.workoutjournal.data.db.SETTINGS_SYNC_ID
import com.luna.workoutjournal.data.db.SyncItemEntity
import com.luna.workoutjournal.data.db.SyncKind
import com.luna.workoutjournal.data.db.WorkoutEntity
import com.luna.workoutjournal.data.db.current
import com.luna.workoutjournal.data.db.takeOutDeleted
import com.luna.workoutjournal.domain.Named
import com.luna.workoutjournal.domain.RotationPlace
import com.luna.workoutjournal.domain.Side
import com.luna.workoutjournal.domain.SyncedSettings
import com.luna.workoutjournal.domain.mergeSettings
import com.luna.workoutjournal.domain.newerSide
import com.luna.workoutjournal.domain.renames
import com.luna.workoutjournal.domain.workoutSide
import java.time.Instant

private typealias Key = Pair<SyncKind, String>

private val CloudItem.key: Key
    get() = kind to id

/**
 * One merge of the cloud's items into the phone's data. Only inside a write
 * transaction. Playlist and exercise rows are updated where they are and never
 * removed, because history refers to them.
 */
internal class Merge(
    private val database: AppDatabase,
    private val now: () -> Instant,
    private val firstMerge: Boolean
) {
    private val exercises = database.exerciseDao()
    private val playlists = database.playlistDao()
    private val workouts = database.workoutDao()
    private val sync = database.syncDao()

    /** The items the phone now holds as the cloud does. */
    private val asInCloud = mutableSetOf<Key>()

    /** [phone] and [cloud] are each side's items. */
    suspend fun run(phone: List<CloudItem>, cloud: List<CloudItem>): MergeResult {
        if (!hasExercisesFor(cloud)) return MergeResult.NeedsUpdate

        val marks = sync.all().associateBy { it.kind to it.itemId }
        val mine = phone.associateBy { it.key }
        // An open workout is never touched, unless the cloud has it. Then it has
        // ended, and this phone was restored from a backup made while it was open.
        val open = workouts.open()?.takeIf { open ->
            cloud.none { it.kind == SyncKind.WORKOUT && it.id == open.id }
        }

        // Each may refer to those before it. The settings are merged last, on their own.
        for (kind in UPLOAD_ORDER - SyncKind.SETTINGS) {
            for (theirs in cloud.filter { it.kind == kind }) {
                take(theirs, mine[theirs.key], marks[theirs.key], open)
            }
        }

        val inCloud = cloud.map { it.key }.toSet()
        phone.filter {
            it !is CloudItem.Settings && it.key !in inCloud
        }.forEach { markToUpload(it) }

        removeDeletedExercises()
        numberPlaylists()
        numberExercises()
        settings(
            phone.filterIsInstance<CloudItem.Settings>().single(),
            cloud.filterIsInstance<CloudItem.Settings>().singleOrNull(),
            marks[SyncKind.SETTINGS to SETTINGS_SYNC_ID],
            cloud.filterIsInstance<CloudItem.Playlist>().map { it.id }.toSet()
        )
        return MergeResult.Done
    }

    /** False if the cloud refers to an exercise neither side has. */
    private suspend fun hasExercisesFor(cloud: List<CloudItem>): Boolean {
        val known =
            exercises.all().map { it.id }.toSet() +
                cloud.filterIsInstance<CloudItem.OwnExercise>().map { it.id }
        val used =
            cloud.flatMap { item ->
                when (item) {
                    is CloudItem.Playlist -> item.exercises.map { it.exerciseId }

                    is CloudItem.Workout ->
                        item.exercises.map { it.exerciseId } + item.sets.map { it.exerciseId }

                    is CloudItem.BuiltInExercise -> listOf(item.id)

                    else -> emptyList()
                }
            }
        return known.containsAll(used)
    }

    /** Merges one of the cloud's items with the phone's, which is [mine]. */
    private suspend fun take(
        theirs: CloudItem,
        mine: CloudItem?,
        mark: SyncItemEntity?,
        open: WorkoutEntity?
    ) {
        var side =
            when {
                mine == null -> Side.CLOUD

                theirs.kind == SyncKind.WORKOUT ->
                    workoutSide(
                        mine is CloudItem.DeletedWorkout,
                        theirs is CloudItem.DeletedWorkout,
                        mine is CloudItem.Workout && theirs is CloudItem.Workout &&
                            mine.workout.finishedAt != theirs.workout.finishedAt,
                        mark?.changedAt,
                        theirs.changedAt
                    )

                else -> newerSide(mark?.changedAt, theirs.changedAt)
            }
        // The playlist of the open workout can't be deleted from under it.
        val deletesOpen =
            theirs is CloudItem.Playlist && theirs.playlist.hiddenAt != null &&
                theirs.id == open?.playlistId
        if (side == Side.CLOUD && mine != null && deletesOpen) side = Side.PHONE

        when (side) {
            Side.CLOUD -> {
                if (mine == null || !mine.holdsTheSameAs(theirs)) write(theirs)
                val deleted = theirs is CloudItem.DeletedWorkout
                sync.save(
                    SyncItemEntity(theirs.kind, theirs.id, theirs.changedAt, deleted, false)
                )
                asInCloud += theirs.key
            }

            Side.PHONE -> markToUpload(checkNotNull(mine))

            // The mark stays: a pending one may not have reached the server yet.
            Side.SAME -> asInCloud += theirs.key
        }
    }

    private fun CloudItem.holdsTheSameAs(other: CloudItem) =
        toDocument().fields - "changedAt" == other.toDocument().fields - "changedAt"

    /** A new `changedAt`, so it goes up even if it was sent or confirmed before. */
    private suspend fun markToUpload(item: CloudItem) =
        mark(item.kind, item.id, item is CloudItem.DeletedWorkout)

    private suspend fun mark(kind: SyncKind, id: String, deleted: Boolean = false) =
        sync.mark(kind, id, now().toEpochMilli(), deleted)

    private suspend fun write(item: CloudItem) {
        when (item) {
            is CloudItem.OwnExercise -> write(item.exercise)

            is CloudItem.BuiltInExercise -> {
                val saved = checkNotNull(exercises.get(item.id))
                check(!saved.isCustom) { "Not a built-in exercise" }
                exercises.update(
                    saved.copy(
                        bodyWeightSharePercent = item.sharePercent,
                        note = item.note,
                        weightUnit = item.weightUnit,
                        perSide = item.perSide,
                        barGrams = item.barGrams
                    )
                )
            }

            is CloudItem.Playlist -> {
                if (playlists.get(item.id) == null) {
                    playlists.insert(item.playlist)
                } else {
                    playlists.update(item.playlist)
                    playlists.removeExercises(item.id)
                }
                item.exercises.forEach { playlists.insert(it) }
            }

            is CloudItem.Workout -> {
                if (workouts.get(item.id) == null) {
                    workouts.insert(item.workout)
                } else {
                    workouts.update(item.workout)
                    workouts.removeSets(item.id)
                    workouts.removeExercises(item.id)
                }
                item.exercises.forEach { workouts.insert(it) }
                item.sets.forEach { workouts.insert(it) }
            }

            is CloudItem.DeletedWorkout -> workouts.get(item.id)?.let { workouts.delete(it) }

            // Merged by [settings].
            is CloudItem.Settings -> error("Not an item of its own")
        }
    }

    private suspend fun write(exercise: ExerciseEntity) {
        val saved = exercises.get(exercise.id)
        if (saved == null) {
            exercises.insert(exercise)
        } else {
            check(saved.isCustom) { "Not an own exercise" }
            exercises.update(exercise)
        }
    }

    /**
     * A newer copy of a playlist, or one the cloud never had, may still hold an
     * exercise that was deleted. Deleted playlists are left as they are.
     */
    private suspend fun removeDeletedExercises() {
        playlists.takeOutDeleted(playlists.visible()) { mark(SyncKind.PLAYLIST, it) }
    }

    private suspend fun numberPlaylists() {
        val (theirs, mine) =
            playlists.visible()
                .sortedBy { it.id }
                .partition { SyncKind.PLAYLIST to it.id in asInCloud }
        val renamed =
            renames(
                emptyList(),
                theirs.map { Named(it.id, it.name) },
                mine.map { Named(it.id, it.name) }
            )
        renamed.forEach { (id, name) ->
            playlists.rename(id, name)
            mark(SyncKind.PLAYLIST, id)
        }
    }

    private suspend fun numberExercises() {
        val (own, builtIn) =
            exercises.all().filter { it.hiddenAt == null }.sortedBy { it.id }
                .partition { it.isCustom }
        val (theirs, mine) = own.partition { SyncKind.EXERCISE to it.id in asInCloud }
        val renamed =
            renames(
                builtIn.map { it.name },
                theirs.map { Named(it.id, it.name) },
                mine.map { Named(it.id, it.name) }
            )
        renamed.forEach { (id, name) ->
            exercises.update(checkNotNull(exercises.get(id)).copy(name = name))
            mark(SyncKind.EXERCISE, id)
        }
    }

    /** After the playlists, which say what places can stay. */
    private suspend fun settings(
        mine: CloudItem.Settings,
        theirs: CloudItem.Settings?,
        mark: SyncItemEntity?,
        cloudPlaylists: Set<String>
    ) {
        val before = mine.synced()
        val merged =
            mergeSettings(
                phone = before,
                phoneChangedAt = mark?.changedAt,
                cloud = theirs?.synced(),
                cloudChangedAt = theirs?.changedAt ?: 0,
                firstMerge = firstMerge,
                cloudPlaylists = cloudPlaylists,
                visiblePlaylists = playlists.visible().map { it.id }.toSet()
            )
        if (merged != before) save(merged)

        if (merged != theirs?.synced()) {
            mark(SyncKind.SETTINGS, SETTINGS_SYNC_ID)
        } else if (firstMerge || newerSide(mark?.changedAt, theirs.changedAt) == Side.CLOUD) {
            sync.save(
                SyncItemEntity(
                    SyncKind.SETTINGS,
                    SETTINGS_SYNC_ID,
                    theirs.changedAt,
                    deleted = false,
                    pending = false
                )
            )
        }
    }

    private fun CloudItem.Settings.synced() = SyncedSettings(
        bodyWeightGrams,
        defaultRestSeconds,
        unit,
        rotation.map { RotationPlace(it.id, it.playlistId, it.position) },
        nextRotationItemId
    )

    private suspend fun save(merged: SyncedSettings) {
        val saved = database.settingsDao().current()
        database.settingsDao().save(
            saved.copy(
                bodyWeightGrams = merged.bodyWeightGrams,
                defaultRestSeconds = merged.defaultRestSeconds,
                unit = merged.unit,
                nextRotationItemId = merged.nextPlaceId
            )
        )
        val rotation = database.rotationDao()
        rotation.clear()
        merged.rotation.forEach {
            rotation.insert(RotationItemEntity(it.id, it.playlistId, it.position))
        }
    }
}
