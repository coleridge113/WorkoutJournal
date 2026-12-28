package com.luna.workoutjournal.domain

import java.util.Locale

/*
 * The rules for merging this phone's data with its cloud copy. Items are compared
 * whole, by when they last changed.
 */

/** Which side's version of an item is kept. */
enum class Side {
    PHONE,
    CLOUD,

    /** Both hold the same change, so there is nothing to do. */
    SAME
}

/** A null [phoneChangedAt] is an item never marked, older than any in the cloud. */
fun newerSide(phoneChangedAt: Long?, cloudChangedAt: Long): Side = when {
    phoneChangedAt == null || cloudChangedAt > phoneChangedAt -> Side.CLOUD
    cloudChangedAt < phoneChangedAt -> Side.PHONE
    else -> Side.SAME
}

/**
 * As [newerSide], but a deletion wins over any change. So does the cloud's copy
 * of a workout [finishedTwice]: the phone's was restored from a backup made while
 * it was open, and finished again. Editing a workout never moves its finish.
 */
fun workoutSide(
    phoneDeleted: Boolean,
    cloudDeleted: Boolean,
    finishedTwice: Boolean,
    phoneChangedAt: Long?,
    cloudChangedAt: Long
): Side = when {
    finishedTwice -> Side.CLOUD
    phoneDeleted == cloudDeleted -> newerSide(phoneChangedAt, cloudChangedAt)
    cloudDeleted -> Side.CLOUD
    else -> Side.PHONE
}

data class RotationPlace(val id: String, val playlistId: String, val position: Int)

/** The settings and the rotation, which are merged as one. */
data class SyncedSettings(
    val bodyWeightGrams: Long?,
    val defaultRestSeconds: Int,
    val unit: WeightUnit,
    /** In order. */
    val rotation: List<RotationPlace>,
    val nextPlaceId: String?
)

/**
 * The phone's settings and the cloud's as one. [cloud] is null when the cloud has
 * none. At the [firstMerge] of this phone with the account, the cloud's win
 * whatever their age, so that a new phone's defaults never replace them.
 *
 * [cloudPlaylists] are the ids of the playlists the cloud holds, and
 * [visiblePlaylists] those not deleted once the playlists are merged.
 */
fun mergeSettings(
    phone: SyncedSettings,
    phoneChangedAt: Long?,
    cloud: SyncedSettings?,
    cloudChangedAt: Long,
    firstMerge: Boolean,
    cloudPlaylists: Set<String>,
    visiblePlaylists: Set<String>
): SyncedSettings {
    val merged =
        when {
            cloud == null -> phone
            firstMerge -> joined(cloud, phone, cloudPlaylists)
            newerSide(phoneChangedAt, cloudChangedAt) == Side.CLOUD -> cloud
            else -> phone
        }
    val rotation = merged.rotation.filter { it.playlistId in visiblePlaylists }
    val next = merged.nextPlaceId?.takeIf { next -> rotation.any { it.id == next } }
    return merged.copy(rotation = rotation, nextPlaceId = next ?: rotation.firstOrNull()?.id)
}

/**
 * The cloud's, with the places of the phone's playlists the cloud didn't have at
 * the end, and the phone's body weight if the cloud has none.
 */
private fun joined(
    cloud: SyncedSettings,
    phone: SyncedSettings,
    cloudPlaylists: Set<String>
): SyncedSettings {
    val there = cloud.rotation.map { it.id }.toSet()
    val last = cloud.rotation.maxOfOrNull { it.position } ?: -1
    val added =
        phone.rotation
            .filter { it.playlistId !in cloudPlaylists && it.id !in there }
            .mapIndexed { index, place -> place.copy(position = last + 1 + index) }
    return cloud.copy(
        bodyWeightGrams = cloud.bodyWeightGrams ?: phone.bodyWeightGrams,
        rotation = cloud.rotation + added
    )
}

/** A visible playlist or exercise, by id. */
data class Named(val id: String, val name: String)

/**
 * The new names, by id, that leave no two of these alike. The phone's give way to
 * all others. The cloud's keep theirs unless a [builtIn] exercise, which can't be
 * renamed, has it.
 */
fun renames(
    builtIn: List<String>,
    fromCloud: List<Named>,
    fromPhone: List<Named>
): Map<String, String> {
    val fixed = builtIn.map { it.key() }.toSet()
    // A new name must also miss those that haven't had their turn yet.
    val every = fixed + (fromCloud + fromPhone).map { it.name.key() }
    val given = mutableSetOf<String>()
    val claimed = fixed.toMutableSet()
    val renamed = mutableMapOf<String, String>()

    fun rename(item: Named) {
        val name =
            generateSequence(2) { it + 1 }
                .map { numbered(item.name, it) }
                .first { it.key() !in every && it.key() !in given }
        given += name.key()
        claimed += name.key()
        renamed[item.id] = name
    }

    fromCloud.forEach { if (it.name.key() in fixed) rename(it) else claimed += it.name.key() }
    fromPhone.forEach { if (it.name.key() in claimed) rename(it) else claimed += it.name.key() }
    return renamed
}

/** Names alike by this are the same name, as in [checkName]. */
private fun String.key() = trim().lowercase(Locale.ROOT)

/** "[name] (2)", with the name cut short if the whole would be too long. */
private fun numbered(name: String, number: Int): String {
    val suffix = " ($number)"
    return name.take(NAME_MAX_LENGTH - suffix.length).trimEnd() + suffix
}
