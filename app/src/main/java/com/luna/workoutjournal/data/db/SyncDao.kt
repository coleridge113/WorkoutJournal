package com.luna.workoutjournal.data.db

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Transaction
import kotlinx.coroutines.flow.Flow

/** The upload marks. Call [mark] in the same transaction as the change it is for. */
@Dao
interface SyncDao {
    /**
     * The item changed and has to go up. Its `changedAt` always moves forward, so
     * a confirmation of the earlier change can't pass for one of this change.
     */
    @Transaction
    suspend fun mark(kind: SyncKind, itemId: String, now: Long, deleted: Boolean = false) {
        val last = get(kind, itemId)
        val changedAt = if (last == null) now else maxOf(now, last.changedAt + 1)
        save(SyncItemEntity(kind, itemId, changedAt, deleted, pending = true))
    }

    @Query("SELECT * FROM sync_item WHERE pending")
    suspend fun pending(): List<SyncItemEntity>

    @Query("SELECT COUNT(*) FROM sync_item WHERE pending")
    fun pendingCount(): Flow<Int>

    /** The cloud has the change made at [changedAt]. A newer one stays pending. */
    @Query(
        "UPDATE sync_item SET pending = 0 " +
            "WHERE kind = :kind AND itemId = :itemId AND changedAt = :changedAt"
    )
    suspend fun confirm(kind: SyncKind, itemId: String, changedAt: Long)

    @Query("SELECT * FROM sync_item WHERE kind = :kind AND itemId = :itemId")
    suspend fun get(kind: SyncKind, itemId: String): SyncItemEntity?

    @Query("SELECT * FROM sync_item")
    suspend fun all(): List<SyncItemEntity>

    /** For when the cloud copy is gone, and with it what had to hear of them. */
    @Query("DELETE FROM sync_item WHERE kind = 'WORKOUT' AND deleted")
    suspend fun forgetDeletedWorkouts()

    /** The whole row, as the merge leaves it: [mark] is for a change made here. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(item: SyncItemEntity)
}
