package com.luna.workoutjournal.data.db

import androidx.room3.Entity

/** The [SyncItemEntity.itemId] of the settings, of which there is one. */
const val SETTINGS_SYNC_ID = "main"

/**
 * What can be copied to the cloud, one document per item. Saved by name, so
 * renaming one needs a database migration.
 */
enum class SyncKind {
    PLAYLIST,
    WORKOUT,
    EXERCISE,
    SETTINGS
}

/** When an item last changed, and whether the cloud still has to hear of it. */
@Entity(tableName = "sync_item", primaryKeys = ["kind", "itemId"])
data class SyncItemEntity(
    val kind: SyncKind,
    val itemId: String,
    /** Milliseconds, and later than the item's last change even if the clock isn't. */
    val changedAt: Long,
    val deleted: Boolean,
    val pending: Boolean
)
