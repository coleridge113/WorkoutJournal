package com.luna.workoutjournal.data.cloud

import com.luna.workoutjournal.data.db.ExerciseEntity
import com.luna.workoutjournal.data.db.LoggedSetEntity
import com.luna.workoutjournal.data.db.PlaylistEntity
import com.luna.workoutjournal.data.db.PlaylistExerciseEntity
import com.luna.workoutjournal.data.db.RotationItemEntity
import com.luna.workoutjournal.data.db.SyncKind
import com.luna.workoutjournal.data.db.WorkoutEntity
import com.luna.workoutjournal.data.db.WorkoutExerciseEntity
import com.luna.workoutjournal.domain.BAR_GRAMS
import com.luna.workoutjournal.domain.HeatLevel
import com.luna.workoutjournal.domain.WeightUnit
import com.luna.workoutjournal.domain.weightOf
import java.time.LocalDate
import java.time.format.DateTimeParseException

/**
 * Fields this app doesn't know are ignored. A field added later has to be read
 * as optional, because documents already in the cloud don't have it.
 *
 * An older app that edits an item replaces its whole document, so the new field
 * would be lost. Raising [DOCUMENT_FORMAT] stops it: at its next merge, and for
 * one already merged, at its send, as the cloud's rules refuse a lower format.
 */
fun parse(document: CloudDocument): Parsed = try {
    val fields = Fields(document.fields)
    val format = fields.long("format")
    when {
        format > DOCUMENT_FORMAT -> Parsed.Newer
        format < 1 -> Parsed.Failed("format")
        else -> Parsed.Item(fields.item(document.kind, document.id))
    }
} catch (bad: BadField) {
    Parsed.Failed(bad.field)
}

private fun Fields.item(kind: SyncKind, id: String): CloudItem {
    val changedAt = long("changedAt")
    val deleted = boolean("deleted")
    // Nothing else is ever removed: playlists and exercises are only hidden.
    if (deleted && kind != SyncKind.WORKOUT) throw BadField("deleted")
    return when (kind) {
        SyncKind.PLAYLIST -> playlist(id, changedAt)

        SyncKind.WORKOUT ->
            if (deleted) CloudItem.DeletedWorkout(id, changedAt) else workout(id, changedAt)

        SyncKind.EXERCISE -> exercise(id, changedAt)

        SyncKind.SETTINGS -> settings(changedAt)
    }
}

private fun Fields.playlist(id: String, changedAt: Long) = CloudItem.Playlist(
    PlaylistEntity(id, string("name"), longOrNull("hiddenAt")),
    list("exercises") {
        PlaylistExerciseEntity(
            id = it.string("id"),
            playlistId = id,
            exerciseId = it.string("exerciseId"),
            position = it.int("position"),
            plannedSets = it.int("plannedSets"),
            plannedReps = it.intOrNull("plannedReps"),
            plannedWeightGrams = it.longOrNull("plannedWeightGrams"),
            restSeconds = it.intOrNull("restSeconds")
        )
    },
    changedAt
)

private fun Fields.workout(id: String, changedAt: Long) = CloudItem.Workout(
    WorkoutEntity(
        id = id,
        playlistId = string("playlistId"),
        date = date("date"),
        startedAt = long("startedAt"),
        // Only finished workouts are copied, and those have their results.
        finishedAt = long("finishedAt"),
        volumeGrams = long("volumeGrams"),
        usualGrams = longOrNull("usualGrams"),
        level = enum<HeatLevel>("level"),
        note = stringOrNone("note")
    ),
    list("exercises") {
        WorkoutExerciseEntity(
            id = it.string("id"),
            workoutId = id,
            exerciseId = it.string("exerciseId"),
            position = it.int("position"),
            plannedSets = it.int("plannedSets"),
            plannedReps = it.intOrNull("plannedReps"),
            plannedWeightGrams = it.longOrNull("plannedWeightGrams"),
            restSeconds = it.intOrNull("restSeconds")
        )
    },
    list("sets") {
        val weight = weightOf(it.long("weightGrams"), it.longOrNone("lbPartGrams"))
        LoggedSetEntity(
            id = it.string("id"),
            workoutId = id,
            exerciseId = it.string("exerciseId"),
            setNumber = it.int("setNumber"),
            weightGrams = weight.grams,
            reps = it.int("reps"),
            bodyWeightGrams = it.long("bodyWeightGrams"),
            sharePercent = it.int("sharePercent"),
            loggedAt = it.long("loggedAt"),
            sequence = it.int("sequence"),
            isWarmUp = it.booleanOr("isWarmUp", false),
            lbPartGrams = weight.lbPartGrams
        )
    },
    changedAt
)

private fun Fields.exercise(id: String, changedAt: Long): CloudItem = if (boolean("isCustom")) {
    CloudItem.OwnExercise(
        ExerciseEntity(
            id = id,
            name = string("name"),
            muscle = string("muscle"),
            equipment = string("equipment"),
            bodyWeightSharePercent = intOrNull("sharePercent"),
            isCustom = true,
            hiddenAt = longOrNull("hiddenAt"),
            note = stringOrNone("note"),
            weightUnit = enumOrNone<WeightUnit>("weightUnit"),
            perSide = booleanOrNone("perSide"),
            barGrams = bar()
        ),
        changedAt
    )
} else {
    CloudItem.BuiltInExercise(
        id,
        intOrNull("sharePercent"),
        stringOrNone("note"),
        enumOrNone<WeightUnit>("weightUnit"),
        changedAt,
        perSide = booleanOrNone("perSide"),
        barGrams = bar()
    )
}

/** One no bar can be is dropped, so the rest of the exercise still arrives. */
private fun Fields.bar(): Long? = longOrNone("barGrams")?.takeIf { it in BAR_GRAMS }

private fun Fields.settings(changedAt: Long) = CloudItem.Settings(
    bodyWeightGrams = longOrNull("bodyWeightGrams"),
    defaultRestSeconds = int("defaultRestSeconds"),
    unit = enum<WeightUnit>("unit"),
    rotation =
        list("rotation") {
            RotationItemEntity(it.string("id"), it.string("playlistId"), it.int("position"))
        },
    nextRotationItemId = stringOrNull("nextRotationItemId"),
    changedAt = changedAt
)

private class BadField(val field: String) : Exception()

/**
 * Reads a map, naming what is wrong by its path from the document. A field that
 * can be null still has to be there.
 */
private class Fields(private val map: Map<*, *>, private val path: String = "") {
    fun string(name: String): String = required(name, stringOrNull(name))

    fun stringOrNull(name: String): String? = valueOrNull(name)

    /** For a field added later: absent or null is none, and anything but text is bad. */
    fun stringOrNone(name: String): String? =
        if (map.containsKey(name)) stringOrNull(name) else null

    /** As [stringOrNone], for one of an enum's names. */
    inline fun <reified T : Enum<T>> enumOrNone(name: String): T? =
        stringOrNone(name)?.let { enum<T>(name) }

    /** As [stringOrNone], for a whole number. */
    fun longOrNone(name: String): Long? = if (map.containsKey(name)) longOrNull(name) else null

    fun long(name: String): Long = required(name, longOrNull(name))

    fun longOrNull(name: String): Long? = valueOrNull(name)

    fun int(name: String): Int = required(name, intOrNull(name))

    fun intOrNull(name: String): Int? = longOrNull(name)?.let {
        if (it !in Int.MIN_VALUE..Int.MAX_VALUE) bad(name)
        it.toInt()
    }

    fun boolean(name: String): Boolean = required(name, valueOrNull<Boolean>(name))

    /** For a field added later: absent is [default], and anything but true or false is bad. */
    fun booleanOr(name: String, default: Boolean): Boolean =
        if (map.containsKey(name)) boolean(name) else default

    /** As [stringOrNone], for a mark that is off where there is none. */
    fun booleanOrNone(name: String): Boolean =
        map.containsKey(name) && valueOrNull<Boolean>(name) == true

    fun date(name: String): LocalDate = try {
        LocalDate.parse(string(name))
    } catch (_: DateTimeParseException) {
        bad(name)
    }

    inline fun <reified T : Enum<T>> enum(name: String): T {
        val saved = string(name)
        return enumValues<T>().firstOrNull { it.name == saved } ?: bad(name)
    }

    fun <T> list(name: String, read: (Fields) -> T): List<T> =
        required(name, valueOrNull<List<*>>(name)).mapIndexed { index, entry ->
            val place = "$name[$index]"
            read(Fields(entry as? Map<*, *> ?: bad(place), "$path$place."))
        }

    fun bad(name: String): Nothing = throw BadField(path + name)

    private fun <T : Any> required(name: String, value: T?): T = value ?: bad(name)

    private inline fun <reified T : Any> valueOrNull(name: String): T? {
        if (!map.containsKey(name)) bad(name)
        val value = map[name] ?: return null
        return value as? T ?: bad(name)
    }
}
