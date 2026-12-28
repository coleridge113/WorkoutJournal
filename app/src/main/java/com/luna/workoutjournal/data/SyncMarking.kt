package com.luna.workoutjournal.data

import com.luna.workoutjournal.data.db.SyncDao
import com.luna.workoutjournal.data.db.SyncKind
import java.time.Instant

/** [SyncDao.mark] at the time [now] gives. Only inside a write transaction. */
internal suspend fun SyncDao.markNow(
    kind: SyncKind,
    itemId: String,
    now: () -> Instant,
    deleted: Boolean = false
) = mark(kind, itemId, now().toEpochMilli(), deleted)

/**
 * Runs [edit], and marks the item only if what [read] gives is then different.
 * Only inside a write transaction.
 */
internal suspend fun <T> SyncDao.markingChange(
    kind: SyncKind,
    itemId: String,
    now: () -> Instant,
    read: suspend () -> Any?,
    edit: suspend () -> T
): T {
    val before = read()
    val result = edit()
    if (read() != before) markNow(kind, itemId, now)
    return result
}
