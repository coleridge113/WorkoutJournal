package com.luna.workoutjournal.data

import com.luna.workoutjournal.data.cloud.Account
import com.luna.workoutjournal.data.cloud.AccountError
import com.luna.workoutjournal.data.cloud.AccountException
import com.luna.workoutjournal.data.cloud.CloudDocument
import com.luna.workoutjournal.data.cloud.CloudItem
import com.luna.workoutjournal.data.cloud.CloudStore
import com.luna.workoutjournal.data.cloud.CloudUnreachableException
import com.luna.workoutjournal.data.cloud.DocumentReader
import com.luna.workoutjournal.data.cloud.FakeAccountService
import com.luna.workoutjournal.data.cloud.FakeCloudStore
import com.luna.workoutjournal.data.cloud.FakeSyncMemory
import com.luna.workoutjournal.data.cloud.Proof
import com.luna.workoutjournal.data.cloud.SyncMerger
import com.luna.workoutjournal.data.cloud.Uploader
import com.luna.workoutjournal.data.cloud.toDocument
import com.luna.workoutjournal.data.db.PlaylistEntity
import com.luna.workoutjournal.data.db.SettingsEntity
import com.luna.workoutjournal.data.db.SyncKind
import com.luna.workoutjournal.data.db.WorkoutEntity
import com.luna.workoutjournal.data.db.rows
import com.luna.workoutjournal.data.db.testDatabase
import com.luna.workoutjournal.domain.HeatLevel
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val ANA = "ana@example.com"
private const val BEN = "ben@example.com"

@OptIn(ExperimentalCoroutinesApi::class)
class AccountRepositoryTest {
    private val dispatcher = StandardTestDispatcher()
    private val database = testDatabase(dispatcher)
    private val sync = database.syncDao()
    private val playlists = database.playlistDao()
    private val seeder = ExerciseSeeder(database) { "[]" }
    private val reader = DocumentReader(database, seeder)
    private val cloud = FakeCloudStore()
    private val memory = FakeSyncMemory()
    private val service = FakeAccountService().apply {
        add("ana")
        add("ben")
    }

    /** What was asked of the cloud, in order. */
    private val calls = mutableListOf<String>()

    /** Run before the server answers a read or a delete. */
    private var onRead: suspend (String) -> Unit = {}
    private var onDelete: suspend (String) -> Unit = {}

    private val store =
        object : CloudStore by cloud {
            override fun send(uid: String, document: CloudDocument, onResult: (Boolean) -> Unit) {
                calls += "send $uid"
                cloud.send(uid, document, onResult)
            }

            override suspend fun readAll(uid: String): List<CloudDocument> {
                calls += "read $uid"
                onRead(uid)
                return cloud.readAll(uid)
            }

            override suspend fun deleteAll(uid: String) {
                calls += "delete $uid"
                onDelete(uid)
                cloud.deleteAll(uid)
            }
        }

    private val scopes = mutableListOf<CoroutineScope>()

    private var restStops = 0

    @Test
    fun `a merge that ends the open workout stops its rest`() = test {
        openWorkout()
        val ended = WorkoutEntity(
            "open",
            "pull",
            LocalDate.of(2026, 12, 1),
            startedAt = 1,
            finishedAt = 2,
            volumeGrams = 0,
            level = HeatLevel.ONE
        )
        cloud.put("ana", CloudItem.Workout(ended, emptyList(), emptyList(), 100).toDocument())

        signIn()

        assertEquals(1, restStops)
    }

    @Test
    fun `a merge leaves the rest of a workout still open`() = test {
        openWorkout()

        signIn()

        assertEquals(0, restStops)
    }

    private suspend fun openWorkout() {
        playlists.insert(PlaylistEntity("pull", "pull"))
        database.workoutDao().insert(
            WorkoutEntity("open", "pull", LocalDate.of(2026, 12, 1), startedAt = 1)
        )
    }

    /** One run of the app: what is saved outlives it. */
    private inner class App {
        val scope = CoroutineScope(SupervisorJob() + dispatcher).also(scopes::add)
        val merger =
            SyncMerger(database, reader, seeder, store, service, memory) {
                Instant.ofEpochMilli(10_000)
            }
        val uploader = Uploader(sync, reader, store, service, memory, scope)
        val accounts =
            AccountRepository(
                service,
                database,
                reader,
                store,
                merger,
                uploader,
                memory,
                scope,
                stopRest = { restStops++ }
            )

        init {
            uploader.start()
        }

        fun kill() = scope.cancel()
    }

    private val app by lazy { App() }
    private val accounts get() = app.accounts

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

    /** Lets everything started run to its end. */
    private suspend fun TestScope.settle(app: App = this@AccountRepositoryTest.app) {
        testScheduler.advanceUntilIdle()
        app.accounts.awaitMerge()
        testScheduler.advanceUntilIdle()
    }

    private suspend fun TestScope.signIn(email: String = ANA): AccountResult {
        val password = "password-" + email.substringBefore('@')
        return accounts.signIn(email, password).also { settle() }
    }

    private suspend fun TestScope.restart(): App {
        app.kill()
        val next = App()
        next.accounts.resume().join()
        settle(next)
        return next
    }

    private suspend fun playlist(id: String) {
        playlists.insert(PlaylistEntity(id, id))
        sync.mark(SyncKind.PLAYLIST, id, now = 1_000)
    }

    /** The phone was merged with Ana, who signed out. */
    private suspend fun TestScope.afterAna() {
        playlist("pull")
        signIn(ANA)
        acceptAll()
        accounts.signOut()
        settle()
        calls.clear()
        cloud.sent.clear()
    }

    private fun TestScope.acceptAll() {
        cloud.sent.toList().forEach { it.accept() }
        testScheduler.advanceUntilIdle()
    }

    private suspend fun pending() = sync.pending().map { it.itemId }.toSet()

    private fun cloudHas(uid: String) = cloud.accounts[uid]?.keys?.map { it.second }.orEmpty()

    private suspend fun status() = accounts.syncStatus.first()

    @Test
    fun `a guest has no account and no sync status`() = test {
        assertNull(accounts.account.first())
        assertNull(status())
        assertNull(accounts.switchQuestion.value)
    }

    @Test
    fun `the first sign in on a phone merges and uploads without asking`() = test {
        playlist("pull")

        assertEquals(AccountResult.Done, signIn())

        assertEquals("read ana", calls.first())
        assertEquals("ana", memory.mergedAccount)
        assertTrue("send ana" in calls)
        assertEquals(Account("ana", ANA, hasPassword = true), accounts.account.first())
    }

    @Test
    fun `switching accounts merges and uploads nothing before the answer`() = test {
        afterAna()

        val result = signIn(BEN)
        app.uploader.uploadPending()
        accounts.resume().join()
        settle()
        playlist("push")
        settle()

        assertEquals(AccountResult.AskToAdd(BEN), result)
        assertEquals("ben", accounts.switchQuestion.value?.uid)
        assertEquals(emptyList<String>(), calls)
        assertNull(memory.mergedAccount)
        assertNull(status())
    }

    @Test
    fun `adding merges the phone into the other account`() = test {
        afterAna()
        signIn(BEN)

        accounts.answerSwitch(add = true)
        settle()
        acceptAll()

        assertEquals("read ben", calls.first())
        assertEquals("ben", memory.mergedAccount)
        assertTrue("pull" in cloudHas("ben"))
        assertNull(accounts.switchQuestion.value)
    }

    @Test
    fun `cancel signs out and keeps the phone as it was`() = test {
        afterAna()
        val before = database.rows()
        signIn(BEN)

        accounts.answerSwitch(add = false)
        settle()

        assertNull(service.current())
        assertNull(accounts.switchQuestion.value)
        assertNull(memory.mergedAccount)
        assertEquals("ana", memory.lastAccount)
        assertEquals(emptyList<String>(), calls)
        assertEquals(before, database.rows())
    }

    @Test
    fun `an app killed with the question open signs out and merges nothing`() = test {
        afterAna()
        signIn(BEN)

        val next = restart()

        assertNull(service.current())
        assertNull(next.accounts.switchQuestion.value)
        assertEquals(emptyList<String>(), calls)
        assertNull(memory.mergedAccount)
    }

    @Test
    fun `an app killed before the question was worked out signs out too`() = test {
        afterAna()
        // Signed in by the service, and nothing more.
        service.signIn(BEN, "password-ben")

        restart()

        assertNull(service.current())
        assertEquals(emptyList<String>(), calls)
    }

    @Test
    fun `a merge the person agreed to runs again at the next start without asking`() = test {
        afterAna()
        signIn(BEN)
        cloud.failure = CloudUnreachableException()
        accounts.answerSwitch(add = true)
        settle()
        cloud.failure = null

        restart()

        assertEquals("ben", service.uid())
        assertEquals("ben", memory.mergedAccount)
    }

    @Test
    fun `an empty phone isn't asked`() = test {
        memory.lastAccount = "ana"

        assertEquals(AccountResult.Done, signIn(BEN))

        assertEquals("ben", memory.mergedAccount)
    }

    @Test
    fun `any of the phone's own data is worth asking about`() = test {
        memory.lastAccount = "ana"
        database.settingsDao().save(SettingsEntity(bodyWeightGrams = 70_000))

        assertEquals(AccountResult.AskToAdd(BEN), signIn(BEN))
    }

    @Test
    fun `an open workout is worth asking about`() = test {
        memory.lastAccount = "ana"
        playlists.insert(PlaylistEntity("pull", "Pull", hiddenAt = null))
        database.workoutDao().insert(
            WorkoutEntity("open", "pull", LocalDate.of(2026, 12, 1), startedAt = 1)
        )

        assertEquals(AccountResult.AskToAdd(BEN), signIn(BEN))
    }

    @Test
    fun `the same account isn't asked, and merges before it uploads`() = test {
        afterAna()
        playlist("push")
        settle()

        assertEquals(AccountResult.Done, signIn(ANA))

        assertEquals("read ana", calls.first())
        assertTrue("send ana" in calls)
        assertEquals("ana", memory.mergedAccount)
    }

    @Test
    fun `signing out keeps all data and marks and forgets the merged account`() = test {
        playlist("pull")
        signIn()
        val before = database.rows()

        accounts.signOut()
        settle()

        assertNull(service.current())
        assertNull(memory.mergedAccount)
        assertEquals("ana", memory.lastAccount)
        assertEquals(before, database.rows())
        assertTrue("pull" in pending())
    }

    @Test
    fun `signing out while a merge downloads saves nothing`() = test {
        val answer = CompletableDeferred<Unit>()
        onRead = { answer.await() }
        accounts.signIn(ANA, "password-ana")
        testScheduler.advanceUntilIdle()
        // The merge reads off the test's clock before it asks the cloud.
        while (calls.isEmpty()) testScheduler.runCurrent()

        accounts.signOut()
        answer.complete(Unit)
        settle()

        assertNull(memory.mergedAccount)
        assertNull(memory.lastAccount)
    }

    @Test
    fun `a sign in carries on when the screen that asked is gone`() = test {
        val asking = launch { accounts.signIn(ANA, "password-ana") }
        testScheduler.runCurrent()

        asking.cancel()
        settle()

        assertEquals("ana", memory.mergedAccount)
    }

    @Test
    fun `giving up on waiting for a merge doesn't cancel it`() = test {
        val answer = CompletableDeferred<Unit>()
        onRead = { answer.await() }
        accounts.signIn(ANA, "password-ana")
        val waiting = launch { accounts.awaitMerge() }
        testScheduler.advanceUntilIdle()

        waiting.cancel()
        answer.complete(Unit)
        settle()

        assertEquals("ana", memory.mergedAccount)
    }

    @Test
    fun `a merge that failed runs again at the next start`() = test {
        cloud.failure = CloudUnreachableException()
        assertEquals(AccountResult.Done, signIn())
        assertNull(memory.mergedAccount)
        assertEquals(SyncStatus.CouldntSync, status())
        cloud.failure = null

        val next = restart()

        assertEquals("ana", memory.mergedAccount)
        assertEquals(listOf("read ana", "read ana"), calls.filter { it.startsWith("read") })
        assertTrue(next.accounts.syncStatus.first() is SyncStatus.Waiting)
    }

    @Test
    fun `a merge that failed runs again when the app returns to view`() = test {
        cloud.failure = IllegalStateException("Permission denied")
        signIn()
        assertEquals(SyncStatus.CouldntSync, status())
        cloud.failure = null

        accounts.resume().join()
        settle()

        assertEquals("ana", memory.mergedAccount)
    }

    @Test
    fun `a merged account only uploads when the app returns to view`() = test {
        signIn()
        calls.clear()

        accounts.resume().join()
        settle()

        assertFalse("read ana" in calls)
    }

    @Test
    fun `a cloud from a later version asks for an update`() = test {
        cloud.put(
            "ana",
            CloudDocument(
                SyncKind.PLAYLIST,
                "new",
                mapOf("format" to 2L, "changedAt" to 1L, "deleted" to false)
            )
        )

        signIn()

        assertEquals(SyncStatus.NeedsUpdate, status())
        assertNull(memory.mergedAccount)
    }

    @Test
    fun `the status counts what waits, then says it is all uploaded`() = test {
        playlist("pull")
        signIn()

        val waiting = pending().size
        assertEquals(SyncStatus.Waiting(waiting), status())
        assertEquals(waiting, accounts.waitingCount.first())

        acceptAll()

        assertEquals(SyncStatus.Uploaded, status())
    }

    @Test
    fun `a refused upload is a failed sync`() = test {
        playlist("pull")
        signIn()

        cloud.sent.first().refuse()
        settle()

        assertEquals(SyncStatus.CouldntSync, status())
    }

    @Test
    fun `a login that expired is told apart from signing out`() = test {
        signIn()
        assertFalse(accounts.loginExpired.first())

        service.expire()
        assertTrue(accounts.loginExpired.first())

        signIn()
        accounts.signOut()
        assertFalse(accounts.loginExpired.first())
    }

    // What another phone saved meanwhile arrives at sign-in, before anything here
    // can be written over it.
    @Test
    fun `signing in again after a login expired merges before it uploads`() = test {
        signIn()
        acceptAll()
        service.expire()
        playlist("push")
        calls.clear()

        signIn()

        assertEquals("read ana", calls.first())
    }

    @Test
    fun `an old yes doesn't stand once another account has signed in`() = test {
        afterAna()
        onRead = { if (it == "ben") throw CloudUnreachableException() }
        signIn(BEN)
        accounts.answerSwitch(add = true)
        settle()
        service.expire()
        signIn(ANA)
        service.expire()

        assertEquals(AccountResult.AskToAdd(BEN), signIn(BEN))
    }

    @Test
    fun `a sign in that needed no question isn't undone later`() = test {
        signIn()
        accounts.signOut()
        onRead = { if (it == "ben") throw CloudUnreachableException() }
        assertEquals(AccountResult.Done, signIn(BEN))
        playlist("push")

        accounts.resume().join()
        settle()

        assertEquals("ben", service.current()?.uid)
    }

    @Test
    fun `a workout started while the merge ran keeps its rest`() = test {
        openWorkout()
        onRead = {
            val workouts = database.workoutDao()
            workouts.delete(checkNotNull(workouts.open()))
            workouts.insert(
                WorkoutEntity("next", "pull", LocalDate.of(2026, 12, 2), startedAt = 3)
            )
        }

        signIn()

        assertEquals(0, restStops)
    }

    @Test
    fun `an app killed while signing in again still merges before it uploads`() = test {
        signIn()
        acceptAll()
        service.expire()
        playlist("push")
        service.afterSignIn = { CompletableDeferred<Unit>().await() }
        backgroundScope.launch { accounts.signIn(ANA, "password-ana") }
        testScheduler.advanceUntilIdle()
        calls.clear()

        restart()

        assertEquals("read ana", calls.first())
    }

    @Test
    fun `a sign in that fails leaves an expired login told apart`() = test {
        signIn()
        service.expire()

        accounts.signIn(ANA, "wrong")

        assertTrue(accounts.loginExpired.first())
    }

    // Settings can be opened while a sign-in is still waiting for its answer.
    @Test
    fun `a login is still expired to a screen opened during a sign in that fails`() = test {
        signIn()
        service.expire()
        val answer = CompletableDeferred<Unit>()
        service.beforeSignIn = { answer.await() }
        backgroundScope.launch { accounts.signIn(ANA, "wrong") }
        testScheduler.runCurrent()
        // The sign-in is waiting, with the merged account forgotten for now.
        assertNull(memory.mergedAccount)
        var expired: Boolean? = null
        backgroundScope.launch { accounts.loginExpired.collect { expired = it } }
        testScheduler.runCurrent()

        answer.complete(Unit)
        testScheduler.advanceUntilIdle()
        testScheduler.runCurrent()

        assertEquals(true, expired)
    }

    @Test
    fun `a sign in that needs no question drops one left showing`() = test {
        afterAna()
        signIn(BEN)
        service.expire()

        signIn(ANA)

        assertNull(accounts.switchQuestion.value)
    }

    @Test
    fun `each refusal to sign in has its message`() = test {
        assertEquals(
            AccountResult.Failed(AccountError.WRONG_CREDENTIALS),
            accounts.signIn(ANA, "wrong")
        )
        for (error in listOf(AccountError.OFFLINE, AccountError.TOO_MANY_TRIES)) {
            service.failures["signIn"] = AccountException(error)
            assertEquals(AccountResult.Failed(error), accounts.signIn(ANA, "password-ana"))
        }
        service.failures["signIn"] = IllegalStateException()
        assertEquals(
            AccountResult.Failed(AccountError.OTHER),
            accounts.signIn(ANA, "password-ana")
        )
        settle()
        assertNull(service.current())
        assertEquals(emptyList<String>(), calls)
    }

    @Test
    fun `an email is taken without the spaces around it`() = test {
        assertEquals(AccountResult.Done, accounts.signIn("  $ANA ", "password-ana"))
        settle()
    }

    @Test
    fun `a new account is sent a confirmation and merged`() = test {
        assertEquals(AccountResult.Done, accounts.createAccount(" cy@example.com ", "long enough"))
        settle()

        assertEquals(listOf("cy@example.com"), service.confirmations)
        assertEquals("cy", memory.mergedAccount)
    }

    @Test
    fun `a confirmation that can't be asked for doesn't fail the sign up`() = test {
        service.failures["sendConfirmation"] = IllegalStateException()

        assertEquals(AccountResult.Done, accounts.createAccount("cy@example.com", "long enough"))
        settle()
    }

    @Test
    fun `a new account asks before taking another's data`() = test {
        afterAna()

        val result = accounts.createAccount("cy@example.com", "long enough")
        settle()

        assertEquals(AccountResult.AskToAdd("cy@example.com"), result)
        assertEquals(emptyList<String>(), calls)
    }

    @Test
    fun `each refusal to create an account has its message`() = test {
        assertEquals(
            AccountResult.Failed(AccountError.EMAIL_IN_USE),
            accounts.createAccount(ANA, "long enough")
        )
        for (error in listOf(AccountError.EASY_PASSWORD, AccountError.OFFLINE)) {
            service.failures["createAccount"] = AccountException(error)
            assertEquals(AccountResult.Failed(error), accounts.createAccount(ANA, "long enough"))
        }
        service.failures["createAccount"] = AccountException(AccountError.WRONG_CREDENTIALS)
        assertEquals(
            AccountResult.Failed(AccountError.OTHER),
            accounts.createAccount(ANA, "long enough")
        )
    }

    @Test
    fun `Google signs in, and its failures are Google's`() = test {
        service.failures["signInWithGoogle"] = AccountException(AccountError.EMAIL_IN_USE)
        assertEquals(AccountResult.Failed(AccountError.GOOGLE), accounts.signInWithGoogle(ANA))
        service.failures["signInWithGoogle"] = AccountException(AccountError.OFFLINE)
        assertEquals(AccountResult.Failed(AccountError.OFFLINE), accounts.signInWithGoogle(ANA))
        service.failures.clear()

        assertEquals(AccountResult.Done, accounts.signInWithGoogle(ANA))
        settle()

        assertEquals("ana", memory.mergedAccount)
    }

    @Test
    fun `a reset answers the same for an unknown email`() = test {
        assertEquals(AccountResult.Done, accounts.sendReset(" $ANA "))
        assertEquals(AccountResult.Done, accounts.sendReset("nobody@example.com"))
        assertEquals(listOf(ANA), service.resets)

        service.failures["sendReset"] = AccountException(AccountError.OFFLINE)
        assertEquals(AccountResult.Failed(AccountError.OFFLINE), accounts.sendReset(ANA))
    }

    /** Ana is signed in with everything uploaded, and has deleted a workout. */
    private suspend fun TestScope.signedInWithACopy() {
        playlist("pull")
        sync.mark(SyncKind.WORKOUT, "gone", now = 1_000, deleted = true)
        signIn()
        acceptAll()
        calls.clear()
        cloud.sent.clear()
    }

    private suspend fun TestScope.delete(password: String = "password-ana"): DeleteResult =
        accounts.deleteAccount(Proof.Password(password)).also { settle() }

    @Test
    fun `deleting an account removes the documents and then the login`() = test {
        signedInWithACopy()
        var loginThere = false
        var merged: String? = "unset"
        onDelete = {
            loginThere = service.has(ANA)
            merged = memory.mergedAccount
        }

        assertEquals(DeleteResult.Done, delete())

        assertTrue(loginThere)
        assertNull(merged)
        assertEquals(emptyList<String>(), cloudHas("ana").toList())
        assertFalse(service.has(ANA))
        assertNull(service.current())
        assertNull(memory.mergedAccount)
        assertNull(memory.lastAccount)
        assertNull(sync.get(SyncKind.WORKOUT, "gone"))
        assertEquals("pull", playlists.get("pull")?.name)
        assertEquals(listOf("delete ana"), calls)
        assertNull(status())
    }

    @Test
    fun `a wrong password deletes nothing`() = test {
        signedInWithACopy()

        val result = delete("wrong")

        assertEquals(DeleteResult.NotStarted(AccountError.WRONG_CREDENTIALS), result)
        assertEquals(emptyList<String>(), calls)
        assertEquals("ana", memory.mergedAccount)
        assertTrue("pull" in cloudHas("ana"))
    }

    @Test
    fun `deleting offline stops before anything`() = test {
        signedInWithACopy()
        service.failures["reauthenticate"] = AccountException(AccountError.OFFLINE)

        assertEquals(DeleteResult.NotStarted(AccountError.OFFLINE), delete())

        assertEquals(emptyList<String>(), calls)
        assertEquals("ana", memory.mergedAccount)
    }

    @Test
    fun `documents that can't be deleted keep the login`() = test {
        signedInWithACopy()
        for (failure in listOf(CloudUnreachableException(), IllegalStateException("Denied"))) {
            onDelete = { throw failure }

            val result = delete()

            val offline = failure is CloudUnreachableException
            assertEquals(DeleteResult.Stopped(offline), result)
            assertTrue(service.has(ANA))
            assertNull(memory.mergedAccount)
            assertEquals("ana", memory.lastAccount)
            assertTrue(sync.get(SyncKind.WORKOUT, "gone") != null)
            assertEquals(SyncStatus.CouldntSync, status())
        }
        playlist("push")
        settle()
        // Nothing goes up to an account that is being deleted.
        assertFalse("send ana" in calls)
    }

    @Test
    fun `a login that can't be deleted stops after the documents`() = test {
        signedInWithACopy()
        service.failures["delete"] = AccountException(AccountError.OFFLINE)

        assertEquals(DeleteResult.Stopped(offline = true), delete())

        assertTrue(service.has(ANA))
        assertNull(memory.mergedAccount)
        assertEquals("ana", memory.lastAccount)

        service.failures.clear()
        assertEquals(DeleteResult.Done, delete())
        assertFalse(service.has(ANA))
    }

    @Test
    fun `a deletion that stopped uploads the phone again at the next start`() = test {
        signedInWithACopy()
        service.failures["delete"] = AccountException(AccountError.OTHER)
        delete()
        assertEquals(emptyList<String>(), cloudHas("ana").toList())

        restart()
        acceptAll()

        assertTrue("pull" in cloudHas("ana"))
        assertEquals("ana", memory.mergedAccount)
    }

    @Test
    fun `returning to view during a deletion starts no merge`() = test {
        signedInWithACopy()
        val answer = CompletableDeferred<Unit>()
        onDelete = {
            answer.await()
            throw CloudUnreachableException()
        }
        val deleting = launch { accounts.deleteAccount(Proof.Password("password-ana")) }
        testScheduler.advanceUntilIdle()

        accounts.resume()
        testScheduler.advanceUntilIdle()
        answer.complete(Unit)
        deleting.join()
        settle()

        assertEquals(listOf("delete ana"), calls)
    }

    @Test
    fun `a failed deletion before anything restarts the merge it stopped`() = test {
        val answer = CompletableDeferred<Unit>()
        onRead = { answer.await() }
        accounts.signIn(ANA, "password-ana")
        testScheduler.advanceUntilIdle()

        accounts.deleteAccount(Proof.Password("wrong"))
        answer.complete(Unit)
        settle()

        assertEquals("ana", memory.mergedAccount)
    }

    // The screen waits on this after the switch question, so the merge has started by then.
    @Test
    fun `waiting for a change returns once the answer has started its merge`() = test {
        afterAna()
        signIn(BEN)
        val answer = CompletableDeferred<Unit>()
        onRead = { answer.await() }

        val adding = launch { accounts.answerSwitch(add = true) }
        var merged = "unset" as String?
        // Runs the moment the question clears, as on the main thread, before the merge starts.
        val waiting = launch(UnconfinedTestDispatcher(testScheduler)) {
            accounts.switchQuestion.first { it == null }
            accounts.awaitChange()
            accounts.awaitMerge()
            merged = memory.mergedAccount
        }
        testScheduler.advanceUntilIdle()
        assertTrue(waiting.isActive)

        answer.complete(Unit)
        adding.join()
        settle()

        assertEquals("ben", merged)
    }
}
