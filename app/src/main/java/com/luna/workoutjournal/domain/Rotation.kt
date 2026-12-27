package com.luna.workoutjournal.domain

data class RotationItem(val id: String, val playlistId: String)

/**
 * The next item once a workout is finished. It moves on only when the finished
 * playlist is the one that was next. [items] are in order.
 */
fun nextAfterFinish(
    items: List<RotationItem>,
    nextId: String?,
    finishedPlaylistId: String
): String? {
    val next = items.indexOfFirst { it.id == nextId }
    if (next < 0 || items[next].playlistId != finishedPlaylistId) return nextId
    return items[(next + 1) % items.size].id
}

/** The next item once [removedId] is gone. [items] still include it. */
fun nextAfterRemoving(items: List<RotationItem>, nextId: String?, removedId: String): String? {
    if (nextId != removedId) return nextId
    val removed = items.indexOfFirst { it.id == removedId }
    if (removed < 0 || items.size == 1) return null
    return items[(removed + 1) % items.size].id
}

/** The next item once every place of [playlistId] is gone. [items] still include them. */
fun nextAfterRemovingPlaylist(
    items: List<RotationItem>,
    nextId: String?,
    playlistId: String
): String? {
    val next = items.indexOfFirst { it.id == nextId }
    if (next < 0 || items[next].playlistId != playlistId) return nextId
    val fromNext = items.drop(next) + items.take(next)
    return fromNext.firstOrNull { it.playlistId != playlistId }?.id
}

/** The playlist names of the next [count] workouts, going round the [rotation] again. */
fun comingUp(rotation: List<RotationEntry>, count: Int = 6): List<String> {
    if (rotation.isEmpty()) return emptyList()
    val next = rotation.indexOfFirst { it.isNext }.coerceAtLeast(0)
    return List(count) { rotation[(next + it) % rotation.size].playlistName }
}
