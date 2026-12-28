package com.luna.workoutjournal.data

import com.luna.workoutjournal.data.db.AppDatabase
import com.luna.workoutjournal.domain.RotationItem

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
