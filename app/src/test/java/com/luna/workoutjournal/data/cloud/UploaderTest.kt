package com.luna.workoutjournal.data.cloud

import com.luna.workoutjournal.data.ExerciseSeeder
import com.luna.workoutjournal.data.db.ExerciseEntity
import com.luna.workoutjournal.data.db.PlaylistEntity
import com.luna.workoutjournal.data.db.SETTINGS_SYNC_ID
import com.luna.workoutjournal.data.db.SyncDao
import com.luna.workoutjournal.data.db.SyncKind
import com.luna.workoutjournal.data.db.testDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class UploaderTest {
    private val dispatcher = StandardTestDispatcher()
    private val database = testDatabase(dispatcher)
    private val sync = database.syncDao()
    private val seeder = ExerciseSeeder(database) { "[]" }
    private val reader = DocumentReader(database, seeder)
    private val cloud = FakeCloudStore()
    private val memory = FakeSyncMemory().apply { mergedAccount = "ana" }
    private var uid: String? = "ana"
    private var account = SignedInAccount { uid }
    private val scopes = mutableListOf<CoroutineScope>()
    private val logged = mutableListOf<String>()

    @After
    fun close() {
        scopes.forEach { it.cancel() }
        database.close()
    }

    private fun test(body: suspend TestScope.() -> Unit) = runTest(dispatcher) {
        // Read off the test's clock the first time, which settling wouldn't wait for.
        seeder.bundledShares()
        body()
    }

    /** An uploader as the app starts one. */
    private fun TestScope.started(cloud: CloudStore = this@UploaderTest.cloud): Uploader {
        val scope = CoroutineScope(dispatcher).also(scopes::add)
        val uploader = Uploader(sync, reader, cloud, account, memory, scope, logged::add)
        uploader.start()
        settle()
        return uploader
    }

    private fun TestScope.settle() = testScheduler.advanceUntilIdle()

    private suspend fun TestScope.change(id: String, name: String = id) {
        database.playlistDao().insert(PlaylistEntity(id, name))
        sync.mark(SyncKind.PLAYLIST, id, now = 1_000)
        settle()
    }

    private suspend fun TestScope.rename(id: String, name: String) {
        database.playlistDao().rename(id, name)
        sync.mark(SyncKind.PLAYLIST, id, now = 1_000)
        settle()
    }

    private fun TestScope.accept(sent: FakeCloudStore.Sent) {
        sent.accept()
        settle()
    }

    private fun TestScope.refuse(sent: FakeCloudStore.Sent) {
        sent.refuse()
        settle()
    }

    private suspend fun pending() = sync.pending().map { it.itemId }.toSet()

    private val sentIds get() = cloud.sent.map { it.document.id }

    @Test
    fun `nothing is sent as a guest`() = test {
        uid = null
        val uploader = started()

        change("pull")
        uploader.uploadPending()
        settle()

        assertEquals(emptyList<String>(), sentIds)
        assertEquals(setOf("pull"), pending())
    }

    @Test
    fun `nothing is sent before the account is merged`() = test {
        memory.mergedAccount = null
        val uploader = started()

        change("pull")
        uploader.uploadPending()
        settle()

        assertEquals(emptyList<String>(), sentIds)
    }

    @Test
    fun `nothing is sent to an account other than the merged one`() = test {
        uid = "ben"
        started()

        change("pull")

        assertEquals(emptyList<String>(), sentIds)
    }

    @Test
    fun `a change is sent as its document and stays pending until confirmed`() = test {
        started()

        change("pull")

        val sent = cloud.sent.single()
        assertEquals("ana", sent.uid)
        assertEquals(reader.read(SyncKind.PLAYLIST, "pull"), sent.document)
        assertEquals(setOf("pull"), pending())

        accept(sent)

        assertEquals(emptySet<String>(), pending())
        assertEquals(1, cloud.sent.size)
    }

    @Test
    fun `a change on its way isn't sent again`() = test {
        val uploader = started()
        change("pull")

        change("push")
        uploader.uploadPending()
        settle()

        assertEquals(listOf("pull", "push"), sentIds)
    }

    @Test
    fun `an edit while sending goes again and stays pending until it is confirmed`() = test {
        started()
        change("pull", "Pull")

        rename("pull", "Back")

        val (first, second) = cloud.sent
        assertEquals("Pull", first.document.fields["name"])
        assertEquals("Back", second.document.fields["name"])

        accept(first)
        assertEquals(setOf("pull"), pending())

        accept(second)
        assertEquals(emptySet<String>(), pending())
        assertEquals(2, cloud.sent.size)
    }

    @Test
    fun `confirmations close together are read for once`() = test {
        var reads = 0
        val counting =
            object : SyncDao by sync {
                override suspend fun pending() = sync.pending().also { reads++ }
            }
        val scope = CoroutineScope(dispatcher).also(scopes::add)
        Uploader(counting, reader, cloud, account, memory, scope).start()
        change("pull")
        change("push")
        change("legs")
        reads = 0

        // One pass for the first, and one for the two that come just after it.
        cloud.sent.toList().forEach {
            it.accept()
            testScheduler.advanceTimeBy(100)
        }
        settle()

        assertEquals(2, reads)
        assertEquals(3, cloud.sent.size)
    }

    @Test
    fun `a refused write stays pending and isn't sent in a loop`() = test {
        val uploader = started()
        change("pull")

        refuse(cloud.sent.single())

        assertEquals(setOf("pull"), pending())
        assertEquals(listOf("pull"), sentIds)
        assertTrue(uploader.refused.value)
        assertEquals(listOf("Upload refused: PLAYLIST pull"), logged)
        // Writes to the table that aren't a change to it don't retry it either.
        change("push")
        accept(cloud.sent.last())
        assertEquals(listOf("pull", "push"), sentIds)
        assertTrue(uploader.refused.value)
    }

    @Test
    fun `a refused write is tried again at the next trigger`() = test {
        val uploader = started()
        change("pull")
        refuse(cloud.sent.single())

        uploader.uploadPending()
        settle()

        assertEquals(listOf("pull", "pull"), sentIds)
        assertFalse(uploader.refused.value)
        accept(cloud.sent.last())
        assertEquals(emptySet<String>(), pending())
    }

    @Test
    fun `a confirmation that can't be saved leaves the item to be sent again`() = test {
        val full =
            object : SyncDao by sync {
                override suspend fun confirm(kind: SyncKind, itemId: String, changedAt: Long) =
                    error("disk full")
            }
        val scope = CoroutineScope(dispatcher).also(scopes::add)
        val uploader = Uploader(full, reader, cloud, account, memory, scope)
        uploader.start()
        change("pull")

        accept(cloud.sent.single())

        assertEquals(setOf("pull"), pending())
        uploader.uploadPending()
        settle()
        assertEquals(listOf("pull", "pull"), sentIds)
    }

    @Test
    fun `a refused item is sent when it changes again`() = test {
        val uploader = started()
        change("pull")
        refuse(cloud.sent.single())

        rename("pull", "Back")

        assertEquals(listOf("pull", "pull"), sentIds)
        accept(cloud.sent.last())
        assertFalse(uploader.refused.value)
    }

    @Test
    fun `a write that fails at once is a refusal`() = test {
        cloud.failure = IllegalArgumentException("Too big")
        val uploader = started()

        change("pull")

        assertTrue(uploader.refused.value)
        assertEquals(setOf("pull"), pending())
        cloud.failure = null
        uploader.uploadPending()
        settle()
        assertEquals(listOf("pull"), sentIds)
    }

    @Test
    fun `a late confirmation after switching accounts clears nothing`() = test {
        val uploader = started()
        change("pull")
        uid = "ben"

        accept(cloud.sent.single())

        assertEquals(setOf("pull"), pending())
        // Nor is anything sent to the new account before its merge.
        uploader.uploadPending()
        settle()
        assertEquals(1, cloud.sent.size)

        memory.mergedAccount = "ben"
        uploader.uploadPending()
        settle()
        assertEquals(listOf("ana", "ben"), cloud.sent.map { it.uid })
    }

    @Test
    fun `a confirmation after the merged account is forgotten clears nothing`() = test {
        started()
        change("pull")
        memory.mergedAccount = null

        accept(cloud.sent.single())

        assertEquals(setOf("pull"), pending())
    }

    @Test
    fun `an account that leaves while a document is read is sent nothing`() = test {
        var asked = 0
        account = SignedInAccount { if (asked++ == 0) "ana" else null }
        database.playlistDao().insert(PlaylistEntity("pull", "Pull"))
        sync.mark(SyncKind.PLAYLIST, "pull", now = 1_000)

        started()

        assertEquals(emptyList<String>(), sentIds)
    }

    @Test
    fun `a deleted workout sends its three fields`() = test {
        started()

        sync.mark(SyncKind.WORKOUT, "gone", now = 3_000, deleted = true)
        settle()

        assertEquals(
            mapOf("format" to 1L, "changedAt" to 3_000L, "deleted" to true),
            cloud.sent.single().document.fields
        )
    }

    @Test
    fun `an item goes up after what it refers to`() = test {
        memory.mergedAccount = null
        val uploader = started()
        sync.mark(SyncKind.SETTINGS, SETTINGS_SYNC_ID, now = 1_000)
        sync.mark(SyncKind.WORKOUT, "gone", now = 1_000, deleted = true)
        change("pull")
        database.exerciseDao().insert(
            ExerciseEntity("mine", "Mine", "lats", "other", 0, isCustom = true)
        )
        sync.mark(SyncKind.EXERCISE, "mine", now = 1_000)

        memory.mergedAccount = "ana"
        uploader.uploadPending()
        settle()

        assertEquals(listOf("mine", "pull", "gone", SETTINGS_SYNC_ID), sentIds)
    }

    @Test
    fun `documents are deleted before what they refer to, and the settings last`() {
        assertEquals(
            listOf(SyncKind.WORKOUT, SyncKind.PLAYLIST, SyncKind.EXERCISE, SyncKind.SETTINGS),
            DELETE_ORDER
        )
    }

    @Test
    fun `a new uploader sends what was left`() = test {
        started()
        change("pull")
        sync.mark(SyncKind.SETTINGS, SETTINGS_SYNC_ID, now = 1_000)
        settle()
        scopes.single().cancel()
        val next = FakeCloudStore()

        started(next)

        assertEquals(setOf("pull", SETTINGS_SYNC_ID), next.sent.map { it.document.id }.toSet())
        assertEquals(2, next.sent.size)
    }
}
