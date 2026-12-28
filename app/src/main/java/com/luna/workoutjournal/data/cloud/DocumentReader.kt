package com.luna.workoutjournal.data.cloud

import androidx.room3.withReadTransaction
import com.luna.workoutjournal.data.ExerciseSeeder
import com.luna.workoutjournal.data.db.AppDatabase
import com.luna.workoutjournal.data.db.ExerciseEntity
import com.luna.workoutjournal.data.db.PlaylistEntity
import com.luna.workoutjournal.data.db.SETTINGS_SYNC_ID
import com.luna.workoutjournal.data.db.SyncItemEntity
import com.luna.workoutjournal.data.db.SyncKind
import com.luna.workoutjournal.data.db.WorkoutEntity
import com.luna.workoutjournal.data.db.current

/**
 * The phone's data as cloud documents. Unfinished workouts are left out. A
 * built-in exercise is in once it has a note, its share differs from the bundled
 * one, or it has a mark: a share put back still has to reach the cloud.
 */
class DocumentReader(private val database: AppDatabase, private val seeder: ExerciseSeeder) {
    private val exercises = database.exerciseDao()
    private val playlists = database.playlistDao()
    private val workouts = database.workoutDao()
    private val sync = database.syncDao()

    /** Null if there is nothing to copy under this kind and id. */
    suspend fun read(kind: SyncKind, id: String): CloudDocument? {
        val bundled = seeder.bundledShares()
        return database.withReadTransaction {
            val mark = sync.get(kind, id)
            when (kind) {
                SyncKind.PLAYLIST -> playlists.get(id)?.let { item(it, mark) }

                SyncKind.WORKOUT ->
                    if (mark?.deleted == true) {
                        CloudItem.DeletedWorkout(id, mark.changedAt)
                    } else {
                        workouts.get(id)?.takeIf { it.finishedAt != null }?.let { item(it, mark) }
                    }

                SyncKind.EXERCISE -> exercises.get(id)?.let { item(it, mark, bundled) }

                SyncKind.SETTINGS -> if (id == SETTINGS_SYNC_ID) settingsItem(mark) else null
            }?.toDocument()
        }
    }

    /** Every item there is, as [read] gives each, in as few queries as there are tables. */
    suspend fun items(): List<CloudItem> {
        val bundled = seeder.bundledShares()
        return database.withReadTransaction {
            val marks = sync.all().associateBy { it.kind to it.itemId }
            val deleted =
                marks.values.filter { it.kind == SyncKind.WORKOUT && it.deleted }
            val gone = deleted.map { it.itemId }.toSet()
            val items = buildList {
                exercises.all().forEach {
                    add(item(it, marks[SyncKind.EXERCISE to it.id], bundled))
                }
                val entries = playlists.allExercises().groupBy { it.playlistId }
                playlists.all().forEach {
                    val changedAt = marks[SyncKind.PLAYLIST to it.id].changedAt()
                    add(CloudItem.Playlist(it, entries[it.id].orEmpty(), changedAt))
                }
                val lists = workouts.finishedExercises().groupBy { it.workoutId }
                val sets = workouts.finishedSets().groupBy { it.workoutId }
                workouts.finished().filterNot { it.id in gone }.forEach {
                    add(
                        CloudItem.Workout(
                            it,
                            lists[it.id].orEmpty(),
                            sets[it.id].orEmpty(),
                            marks[SyncKind.WORKOUT to it.id].changedAt()
                        )
                    )
                }
                deleted.forEach { add(CloudItem.DeletedWorkout(it.itemId, it.changedAt)) }
                add(settingsItem(marks[SyncKind.SETTINGS to SETTINGS_SYNC_ID]))
            }
            items.filterNotNull()
        }
    }

    private suspend fun item(playlist: PlaylistEntity, mark: SyncItemEntity?) =
        CloudItem.Playlist(playlist, playlists.exercises(playlist.id), mark.changedAt())

    private suspend fun item(workout: WorkoutEntity, mark: SyncItemEntity?) = CloudItem.Workout(
        workout,
        workouts.exercises(workout.id),
        workouts.sets(workout.id),
        mark.changedAt()
    )

    private fun item(
        exercise: ExerciseEntity,
        mark: SyncItemEntity?,
        bundled: Map<String, Int?>
    ): CloudItem? {
        val share = exercise.bodyWeightSharePercent
        return when {
            exercise.isCustom -> CloudItem.OwnExercise(exercise, mark.changedAt())

            exercise.id in bundled &&
                (mark != null || share != bundled[exercise.id] || exercise.note != null) ->
                CloudItem.BuiltInExercise(exercise.id, share, exercise.note, mark.changedAt())

            else -> null
        }
    }

    /** There are settings to copy even before any is saved: the defaults. */
    private suspend fun settingsItem(mark: SyncItemEntity?): CloudItem {
        val saved = database.settingsDao().current()
        return CloudItem.Settings(
            bodyWeightGrams = saved.bodyWeightGrams,
            defaultRestSeconds = saved.defaultRestSeconds,
            unit = saved.unit,
            rotation = database.rotationDao().items(),
            nextRotationItemId = saved.nextRotationItemId,
            changedAt = mark.changedAt()
        )
    }

    /** 0 for an item never marked, which makes it older than any marked one. */
    private fun SyncItemEntity?.changedAt() = this?.changedAt ?: 0
}
