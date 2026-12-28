package com.luna.workoutjournal.data.db

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SyncDaoTest {
    private val database = testDatabase()
    private val sync = database.syncDao()

    @After
    fun close() = database.close()

    private suspend fun changedAt() = sync.get(SyncKind.PLAYLIST, "pull")?.changedAt

    @Test
    fun `a first mark is pending at the time given`() = runTest {
        sync.mark(SyncKind.PLAYLIST, "pull", now = 1_000)

        assertEquals(
            SyncItemEntity(SyncKind.PLAYLIST, "pull", 1_000, deleted = false, pending = true),
            sync.get(SyncKind.PLAYLIST, "pull")
        )
    }

    @Test
    fun `the same id of another kind is its own item`() = runTest {
        sync.mark(SyncKind.PLAYLIST, "same", now = 1_000)
        sync.mark(SyncKind.WORKOUT, "same", now = 2_000, deleted = true)

        assertEquals(1_000L, sync.get(SyncKind.PLAYLIST, "same")?.changedAt)
        assertEquals(true, sync.get(SyncKind.WORKOUT, "same")?.deleted)
        assertEquals(2, sync.all().size)
        assertNull(sync.get(SyncKind.EXERCISE, "same"))
    }

    @Test
    fun `two marks in the same millisecond differ`() = runTest {
        sync.mark(SyncKind.PLAYLIST, "pull", now = 1_000)
        sync.mark(SyncKind.PLAYLIST, "pull", now = 1_000)

        assertEquals(1_001L, changedAt())
    }

    @Test
    fun `a clock that went back still moves the mark forward`() = runTest {
        sync.mark(SyncKind.PLAYLIST, "pull", now = 5_000)
        sync.mark(SyncKind.PLAYLIST, "pull", now = 1_000)

        assertEquals(5_001L, changedAt())
    }

    @Test
    fun `a later mark takes the time given`() = runTest {
        sync.mark(SyncKind.PLAYLIST, "pull", now = 1_000)
        sync.mark(SyncKind.PLAYLIST, "pull", now = 9_000)

        assertEquals(9_000L, changedAt())
    }

    @Test
    fun `a confirmation clears the mark it was sent for`() = runTest {
        sync.mark(SyncKind.PLAYLIST, "pull", now = 1_000)

        sync.confirm(SyncKind.PLAYLIST, "pull", changedAt = 1_000)

        assertEquals(emptyList<SyncItemEntity>(), sync.pending())
        assertEquals(1_000L, changedAt())
    }

    @Test
    fun `a late confirmation leaves a newer change pending`() = runTest {
        sync.mark(SyncKind.PLAYLIST, "pull", now = 1_000)
        sync.mark(SyncKind.PLAYLIST, "pull", now = 2_000)

        sync.confirm(SyncKind.PLAYLIST, "pull", changedAt = 1_000)

        assertEquals(listOf(2_000L), sync.pending().map { it.changedAt })
    }

    @Test
    fun `a confirmation clears its own item only`() = runTest {
        sync.mark(SyncKind.PLAYLIST, "same", now = 1_000)
        sync.mark(SyncKind.WORKOUT, "same", now = 1_000)
        sync.mark(SyncKind.PLAYLIST, "other", now = 1_000)

        sync.confirm(SyncKind.PLAYLIST, "same", changedAt = 1_000)

        assertEquals(
            setOf(SyncKind.WORKOUT to "same", SyncKind.PLAYLIST to "other"),
            sync.pending().map { it.kind to it.itemId }.toSet()
        )
    }

    @Test
    fun `counts what is pending as it changes`() = runTest {
        assertEquals(0, sync.pendingCount().first())

        sync.mark(SyncKind.PLAYLIST, "pull", now = 1_000)
        sync.mark(SyncKind.SETTINGS, SETTINGS_SYNC_ID, now = 1_000)
        assertEquals(2, sync.pendingCount().first())

        sync.confirm(SyncKind.PLAYLIST, "pull", changedAt = 1_000)
        assertEquals(1, sync.pendingCount().first())
    }

    @Test
    fun `saves a merged item over the one there`() = runTest {
        sync.mark(SyncKind.WORKOUT, "done", now = 5_000)
        val merged =
            SyncItemEntity(SyncKind.WORKOUT, "done", 2_000, deleted = true, pending = false)

        sync.save(merged)
        // Twice: a plain insert or an upsert would fail here.
        sync.save(merged)

        assertEquals(listOf(merged), sync.all())
    }
}
