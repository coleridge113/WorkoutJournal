package com.luna.workoutjournal.data

import com.luna.workoutjournal.data.db.AppDatabase
import com.luna.workoutjournal.data.db.SETTINGS_SYNC_ID
import com.luna.workoutjournal.data.db.SyncKind
import com.luna.workoutjournal.domain.RotationItem
import com.luna.workoutjournal.domain.nextAfterFinish
import java.time.Instant

/**
 * Works out what is next with [after], from the rotation as it is before [edit],
 * and moves the marker there if that is another place. True if it moved. Only
 * inside a write transaction.
 */
internal suspend fun AppDatabase.moveNext(
    after: (items: List<RotationItem>, nextId: String?) -> String?,
    edit: suspend () -> Unit = {}
): Boolean {
    val items = rotationDao().items().map { RotationItem(it.id, it.playlistId) }
    val nextId = settingsDao().get()?.nextRotationItemId
    val movedTo = after(items, nextId)
    edit()
    if (movedTo != nextId) settingsDao().moveMarker(movedTo)
    return movedTo != nextId
}

/**
 * Moves the marker on for a workout of [finishedPlaylistId] that is now finished,
 * and marks the settings if it moved. Only inside a write transaction.
 */
internal suspend fun AppDatabase.moveRotationOn(finishedPlaylistId: String, now: () -> Instant) {
    val moved = moveNext({ items, next -> nextAfterFinish(items, next, finishedPlaylistId) })
    if (moved) syncDao().markNow(SyncKind.SETTINGS, SETTINGS_SYNC_ID, now)
}
