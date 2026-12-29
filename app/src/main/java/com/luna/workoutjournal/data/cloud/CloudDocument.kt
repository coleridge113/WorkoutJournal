package com.luna.workoutjournal.data.cloud

import com.luna.workoutjournal.data.db.ExerciseEntity
import com.luna.workoutjournal.data.db.LoggedSetEntity
import com.luna.workoutjournal.data.db.PlaylistEntity
import com.luna.workoutjournal.data.db.PlaylistExerciseEntity
import com.luna.workoutjournal.data.db.RotationItemEntity
import com.luna.workoutjournal.data.db.SETTINGS_SYNC_ID
import com.luna.workoutjournal.data.db.SyncKind
import com.luna.workoutjournal.data.db.WorkoutEntity
import com.luna.workoutjournal.data.db.WorkoutExerciseEntity
import com.luna.workoutjournal.domain.WeightUnit

/** The newest shape of document this app writes and understands. */
const val DOCUMENT_FORMAT = 5L

/**
 * One item as the cloud holds it. [id] is the item's `sync_item.itemId`. [fields]
 * holds only strings, `Long`, `Boolean`, lists, maps and nulls.
 */
data class CloudDocument(val kind: SyncKind, val id: String, val fields: Map<String, Any?>)

/** What [parse] makes of a document. */
sealed interface Parsed {
    data class Item(val item: CloudItem) : Parsed

    /** Written by a later version of the app. */
    data object Newer : Parsed

    /** [field] is missing or holds something unexpected, as in `sets[0].reps`. */
    data class Failed(val field: String) : Parsed
}

/** A whole item, as the rows it is made of. */
sealed interface CloudItem {
    val id: String

    /** As in the item's `sync_item` mark, or 0 if it was never marked. */
    val changedAt: Long

    /** A deleted playlist is here too: it is only hidden. */
    data class Playlist(
        val playlist: PlaylistEntity,
        val exercises: List<PlaylistExerciseEntity>,
        override val changedAt: Long
    ) : CloudItem {
        override val id get() = playlist.id
    }

    /** A finished workout. An unfinished one never leaves the phone. */
    data class Workout(
        val workout: WorkoutEntity,
        val exercises: List<WorkoutExerciseEntity>,
        val sets: List<LoggedSetEntity>,
        override val changedAt: Long
    ) : CloudItem {
        override val id get() = workout.id
    }

    data class DeletedWorkout(override val id: String, override val changedAt: Long) : CloudItem

    data class OwnExercise(val exercise: ExerciseEntity, override val changedAt: Long) : CloudItem {
        override val id get() = exercise.id
    }

    /** All that is copied of a built-in exercise. */
    data class BuiltInExercise(
        override val id: String,
        val sharePercent: Int?,
        val note: String?,
        val weightUnit: WeightUnit?,
        override val changedAt: Long,
        val perSide: Boolean = false,
        val barGrams: Long? = null
    ) : CloudItem

    /** The settings and the rotation. */
    data class Settings(
        val bodyWeightGrams: Long?,
        val defaultRestSeconds: Int,
        val unit: WeightUnit,
        val rotation: List<RotationItemEntity>,
        val nextRotationItemId: String?,
        override val changedAt: Long
    ) : CloudItem {
        override val id get() = SETTINGS_SYNC_ID
    }
}

val CloudItem.kind: SyncKind
    get() = when (this) {
        is CloudItem.Playlist -> SyncKind.PLAYLIST
        is CloudItem.Workout, is CloudItem.DeletedWorkout -> SyncKind.WORKOUT
        is CloudItem.OwnExercise, is CloudItem.BuiltInExercise -> SyncKind.EXERCISE
        is CloudItem.Settings -> SyncKind.SETTINGS
    }

fun CloudItem.toDocument(): CloudDocument {
    val common =
        mapOf(
            "format" to DOCUMENT_FORMAT,
            "changedAt" to changedAt,
            "deleted" to (this is CloudItem.DeletedWorkout)
        )
    return CloudDocument(kind, id, common + content())
}

// The names below are what the cloud holds: changing one, or an enum value's,
// needs a new [DOCUMENT_FORMAT].
private fun CloudItem.content(): Map<String, Any?> = when (this) {
    is CloudItem.Playlist ->
        mapOf(
            "name" to playlist.name,
            "hiddenAt" to playlist.hiddenAt,
            "exercises" to exercises.map { it.toFields() }
        )

    is CloudItem.Workout ->
        mapOf(
            "playlistId" to workout.playlistId,
            "date" to workout.date.toString(),
            "startedAt" to workout.startedAt,
            "finishedAt" to workout.finishedAt,
            "volumeGrams" to workout.volumeGrams,
            "usualGrams" to workout.usualGrams,
            "level" to workout.level?.name,
            "note" to workout.note,
            "exercises" to exercises.map { it.toFields() },
            "sets" to sets.map { it.toFields() }
        )

    is CloudItem.DeletedWorkout -> emptyMap()

    is CloudItem.OwnExercise ->
        mapOf(
            "isCustom" to true,
            "name" to exercise.name,
            "muscle" to exercise.muscle,
            "equipment" to exercise.equipment,
            "sharePercent" to exercise.bodyWeightSharePercent?.toLong(),
            "hiddenAt" to exercise.hiddenAt,
            "note" to exercise.note,
            "weightUnit" to exercise.weightUnit?.name,
            "perSide" to exercise.perSide,
            "barGrams" to exercise.barGrams
        )

    is CloudItem.BuiltInExercise ->
        mapOf(
            "isCustom" to false,
            "sharePercent" to sharePercent?.toLong(),
            "note" to note,
            "weightUnit" to weightUnit?.name,
            "perSide" to perSide,
            "barGrams" to barGrams
        )

    is CloudItem.Settings ->
        mapOf(
            "bodyWeightGrams" to bodyWeightGrams,
            "defaultRestSeconds" to defaultRestSeconds.toLong(),
            "unit" to unit.name,
            "rotation" to rotation.map { it.toFields() },
            "nextRotationItemId" to nextRotationItemId
        )
}

private fun PlaylistExerciseEntity.toFields() =
    planFields(id, exerciseId, position, plannedSets, plannedReps, plannedWeightGrams, restSeconds)

private fun WorkoutExerciseEntity.toFields() =
    planFields(id, exerciseId, position, plannedSets, plannedReps, plannedWeightGrams, restSeconds)

/** What a playlist's exercise and a workout's exercise both hold. */
private fun planFields(
    id: String,
    exerciseId: String,
    position: Int,
    plannedSets: Int,
    plannedReps: Int?,
    plannedWeightGrams: Long?,
    restSeconds: Int?
) = mapOf(
    "id" to id,
    "exerciseId" to exerciseId,
    "position" to position.toLong(),
    "plannedSets" to plannedSets.toLong(),
    "plannedReps" to plannedReps?.toLong(),
    "plannedWeightGrams" to plannedWeightGrams,
    "restSeconds" to restSeconds?.toLong()
)

private fun LoggedSetEntity.toFields() = mapOf(
    "id" to id,
    "exerciseId" to exerciseId,
    "setNumber" to setNumber.toLong(),
    "weightGrams" to weightGrams,
    "reps" to reps.toLong(),
    "bodyWeightGrams" to bodyWeightGrams,
    "sharePercent" to sharePercent.toLong(),
    "loggedAt" to loggedAt,
    "sequence" to sequence.toLong(),
    "isWarmUp" to isWarmUp,
    "lbPartGrams" to lbPartGrams
)

private fun RotationItemEntity.toFields() =
    mapOf("id" to id, "playlistId" to playlistId, "position" to position.toLong())
