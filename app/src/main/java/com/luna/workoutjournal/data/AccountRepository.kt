package com.luna.workoutjournal.data

import com.luna.workoutjournal.data.cloud.Account
import com.luna.workoutjournal.data.cloud.AccountError
import com.luna.workoutjournal.data.cloud.AccountException
import com.luna.workoutjournal.data.cloud.AccountService
import com.luna.workoutjournal.data.cloud.CloudItem
import com.luna.workoutjournal.data.cloud.CloudStore
import com.luna.workoutjournal.data.cloud.CloudUnreachableException
import com.luna.workoutjournal.data.cloud.DocumentReader
import com.luna.workoutjournal.data.cloud.MergeResult
import com.luna.workoutjournal.data.cloud.Proof
import com.luna.workoutjournal.data.cloud.SyncMemory
import com.luna.workoutjournal.data.cloud.SyncMerger
import com.luna.workoutjournal.data.cloud.Uploader
import com.luna.workoutjournal.data.db.AppDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

sealed interface AccountResult {
    data object Done : AccountResult

    /** Signed in, and nothing is merged until [AccountRepository.answerSwitch]. */
    data class AskToAdd(val email: String) : AccountResult {
        override fun toString() = "AskToAdd"
    }

    data class Failed(val error: AccountError) : AccountResult
}

sealed interface DeleteResult {
    data object Done : DeleteResult

    /** Nothing was deleted. */
    data class NotStarted(val error: AccountError) : DeleteResult

    /** Some of the cloud copy may be gone. The login is still there: offer it again. */
    data class Stopped(val offline: Boolean) : DeleteResult
}

sealed interface SyncStatus {
    data object Uploaded : SyncStatus

    data class Waiting(val count: Int) : SyncStatus

    data object CouldntSync : SyncStatus

    data object NeedsUpdate : SyncStatus
}

/** What the Log in and Create account screens ask of accounts. */
interface AccountSignIn {
    val switchQuestion: StateFlow<Account?>

    /** False for a guest. */
    val signedIn: Boolean

    suspend fun signIn(email: String, password: String): AccountResult

    suspend fun createAccount(email: String, password: String): AccountResult

    suspend fun signInWithGoogle(idToken: String): AccountResult

    /** [AccountResult.Done] for an email with no account too. */
    suspend fun sendReset(email: String): AccountResult

    /** Answers [switchQuestion]. Adding merges; not adding signs out. */
    suspend fun answerSwitch(add: Boolean)

    /**
     * Returns once a change of account under way is done, such as the answer to
     * [switchQuestion] and the start of its merge.
     */
    suspend fun awaitChange()

    /**
     * Returns when the merge running now ends. Giving up on the wait, as after a
     * time limit, leaves the merge running.
     */
    suspend fun awaitMerge()
}

/** What Settings shows of the account, and asks of it. */
interface AccountSettings {
    /** Null for a guest. */
    val account: Flow<Account?>

    /** The login ran out or was disabled, rather than being signed out of here. */
    val loginExpired: Flow<Boolean>

    /** Null for a guest, and while the merge after a sign-in runs. */
    val syncStatus: Flow<SyncStatus?>

    /** Changes not uploaded yet, for the question before signing out. */
    val waitingCount: Flow<Int>

    /** The phone keeps its data and marks. */
    suspend fun signOut()

    /**
     * A fresh sign-in, then every document, then the login. The phone keeps its
     * data. Nothing uploads once the documents start to go.
     */
    suspend fun deleteAccount(proof: Proof): DeleteResult
}

/** How far the merge with the account signed in has got. */
private sealed interface Merging {
    data object NotStarted : Merging

    data object Running : Merging

    data class Ended(val result: MergeResult) : Merging
}

/**
 * Signing in and out, deleting the account, and when the phone's data is merged
 * with an account's.
 *
 * The sign-in service signs a person in before anything is asked about the
 * phone's data, so being signed in allows nothing: a merge starts only from
 * [mergeIfNeeded], and uploads wait for the merge.
 *
 * [scope] has to run on one thread. Everything that changes the account runs in
 * it, so it finishes even if the screen that asked is gone.
 */
class AccountRepository(
    private val service: AccountService,
    private val database: AppDatabase,
    private val reader: DocumentReader,
    private val cloud: CloudStore,
    private val merger: SyncMerger,
    private val uploader: Uploader,
    private val memory: SyncMemory,
    private val scope: CoroutineScope,
    /** For when a merge ends the open workout: its rest has nothing to lead to. */
    private val stopRest: () -> Unit
) : AccountSignIn,
    AccountSettings {
    /** One change of account, or look at it, at a time. */
    private val operations = Mutex()

    private val merging = MutableStateFlow<Merging>(Merging.NotStarted)
    private var mergeJob: Job? = null
    private var merges = 0

    private val asking = MutableStateFlow<Account?>(null)

    /** Counted because putting the merged account back is otherwise unseen. */
    private val failedSignIns = MutableStateFlow(0)

    override val account: Flow<Account?> = service.account

    /**
     * The account waiting to hear whether this phone's data is added to it. Show
     * the question while this isn't null, and answer with [answerSwitch].
     */
    override val switchQuestion: StateFlow<Account?> = asking.asStateFlow()

    override val waitingCount: Flow<Int> = database.syncDao().pendingCount()

    override val loginExpired: Flow<Boolean> =
        combine(service.account, failedSignIns) { account, _ ->
            account == null && memory.mergedAccount != null
        }.distinctUntilChanged()

    override val syncStatus: Flow<SyncStatus?> =
        combine(service.account, merging, waitingCount, uploader.refused) {
                account,
                merge,
                waiting,
                refused
            ->
            when {
                account == null -> null

                memory.mergedAccount == account.uid ->
                    when {
                        refused -> SyncStatus.CouldntSync
                        waiting > 0 -> SyncStatus.Waiting(waiting)
                        else -> SyncStatus.Uploaded
                    }

                merge !is Merging.Ended -> null

                merge.result == MergeResult.NeedsUpdate -> SyncStatus.NeedsUpdate

                else -> SyncStatus.CouldntSync
            }
        }.distinctUntilChanged()

    override val signedIn: Boolean
        get() = service.current() != null

    override suspend fun signIn(email: String, password: String): AccountResult =
        enter({ it }) { service.signIn(email.trim(), password) }

    override suspend fun createAccount(email: String, password: String): AccountResult = enter(
        // There is no password to be wrong yet.
        { if (it == AccountError.WRONG_CREDENTIALS) AccountError.OTHER else it }
    ) {
        service.createAccount(email.trim(), password)
        // The account is made: a confirmation that can't be asked for changes nothing.
        attempt { service.sendConfirmation() }
    }

    override suspend fun signInWithGoogle(idToken: String): AccountResult = enter(::asGoogle) {
        service.signInWithGoogle(idToken)
    }

    override suspend fun sendReset(email: String): AccountResult =
        when (val error = attempt { service.sendReset(email.trim()) }) {
            null, AccountError.WRONG_CREDENTIALS -> AccountResult.Done
            else -> AccountResult.Failed(error)
        }

    override suspend fun answerSwitch(add: Boolean): Unit = inScope {
        val asked = asking.value ?: return@inScope
        if (!add) {
            leave()
        } else {
            asking.value = null
            if (service.uid() == asked.uid) {
                memory.approvedAccount = asked.uid
                mergeIfNeeded()
            }
        }
    }

    override suspend fun signOut(): Unit = inScope { leave() }

    override suspend fun deleteAccount(proof: Proof): DeleteResult = inScope {
        val uid = service.uid() ?: return@inScope DeleteResult.NotStarted(AccountError.OTHER)
        val result = merger.changeAccount { delete(uid, proof) }
        when (result) {
            // The change stopped any merge that was running.
            is DeleteResult.NotStarted -> mergeIfNeeded()

            // Left until the next start or return to view.
            is DeleteResult.Stopped -> merging.value = Merging.Ended(MergeResult.Failed)

            DeleteResult.Done -> Unit
        }
        result
    }

    /**
     * For when the app starts or returns to view: merges if that hasn't worked
     * yet, and uploads.
     */
    fun resume(): Job = scope.launch {
        // A change under way does this itself. Waiting for it would upload the
        // phone again right after a deletion that stopped.
        if (operations.isLocked) return@launch
        operations.withLock {
            val uid = service.uid() ?: return@withLock
            // The question was never answered and nothing is showing it, as after
            // the app was killed: that is a no.
            if (asking.value?.uid != uid && needsAnswer(uid)) leave() else mergeIfNeeded()
        }
    }

    override suspend fun awaitChange() = operations.withLock {}

    override suspend fun awaitMerge() {
        mergeJob?.join()
    }

    private suspend fun <T> inScope(block: suspend () -> T): T =
        scope.async { operations.withLock { block() } }.await()

    private suspend fun enter(
        message: (AccountError) -> AccountError,
        signIn: suspend () -> Unit
    ): AccountResult = inScope {
        val result =
            merger.changeAccount {
                forgetMerge()
                // Every sign-in merges first, one after an expired login too: the
                // cloud may have moved on since. Forgotten before the sign-in, so
                // that nothing uploads to it even if the app is killed in between.
                // Killed there, an expired login then reads as a guest.
                val merged = memory.mergedAccount
                memory.mergedAccount = null
                val error = attempt(signIn)
                if (error != null) {
                    memory.mergedAccount = merged
                    failedSignIns.value++
                }
                val account = service.current()
                when {
                    error != null -> AccountResult.Failed(message(error))

                    account == null -> AccountResult.Failed(AccountError.OTHER)

                    else -> {
                        if (needsAnswer(account.uid)) {
                            asking.value = account
                            AccountResult.AskToAdd(account.email)
                        } else {
                            // No question stays no question, and this replaces
                            // the yes of any account before.
                            memory.approvedAccount = account.uid
                            asking.value = null
                            AccountResult.Done
                        }
                    }
                }
            }
        // Outside the change, which a merge would wait for.
        mergeIfNeeded()
        result
    }

    private suspend fun leave() = merger.changeAccount {
        forgetMerge()
        // Before signing out, so a login that is gone never looks expired.
        memory.mergedAccount = null
        memory.approvedAccount = null
        asking.value = null
        service.signOut()
    }

    /** Only inside [SyncMerger.changeAccount]. */
    private suspend fun delete(uid: String, proof: Proof): DeleteResult {
        forgetMerge()
        attempt { service.reauthenticate(proof) }?.let {
            val error = if (proof is Proof.Google) asGoogle(it) else it
            return DeleteResult.NotStarted(error)
        }
        memory.mergedAccount = null
        val stopped =
            attempt {
                cloud.deleteAll(uid)
                service.delete()
            }
        if (stopped != null) return DeleteResult.Stopped(stopped == AccountError.OFFLINE)
        memory.lastAccount = null
        memory.approvedAccount = null
        asking.value = null
        // The account is gone either way, and rows left over do no harm.
        attempt { database.syncDao().forgetDeletedWorkouts() }
        return DeleteResult.Done
    }

    /** Runs [call], and says why it failed if it did. */
    private suspend fun attempt(call: suspend () -> Unit): AccountError? = try {
        call()
        null
    } catch (e: Exception) {
        currentCoroutineContext().ensureActive()
        when (e) {
            is AccountException -> e.error
            is CloudUnreachableException -> AccountError.OFFLINE
            else -> AccountError.OTHER
        }
    }

    private fun asGoogle(error: AccountError) = when (error) {
        AccountError.OFFLINE, AccountError.TOO_MANY_TRIES -> error
        else -> AccountError.GOOGLE
    }

    /**
     * Another account's data is on this phone, and the person hasn't agreed to
     * add it to [uid].
     */
    private suspend fun needsAnswer(uid: String): Boolean {
        val last = memory.lastAccount
        if (last == null || last == uid || memory.approvedAccount == uid) return false
        return try {
            hasData()
        } catch (e: Exception) {
            currentCoroutineContext().ensureActive()
            // Asking when there was no need does no harm.
            true
        }
    }

    private suspend fun hasData() = database.workoutDao().open() != null ||
        reader.items().any { it !is CloudItem.Settings || it.bodyWeightGrams != null }

    /** Never inside [SyncMerger.changeAccount]. */
    private suspend fun mergeIfNeeded() {
        val uid = service.uid() ?: return
        when {
            memory.mergedAccount == uid -> uploader.uploadPending()
            asking.value?.uid != uid && !needsAnswer(uid) -> merge(uid)
        }
    }

    private fun merge(uid: String) {
        if (mergeJob?.isActive == true) return
        val number = ++merges
        merging.value = Merging.Running
        mergeJob =
            scope.launch {
                val open = openWorkoutId()
                val result = merger.merge(uid)
                // Not if another is open by now: its rest is the one running.
                if (result == MergeResult.Done && open != null && openWorkoutId() == null) {
                    stopRest()
                }
                if (number == merges) merging.value = Merging.Ended(result)
                if (result == MergeResult.Done) uploader.uploadPending()
            }
    }

    /** Null if none is open, or if that can't be read: it only decides about the rest. */
    private suspend fun openWorkoutId(): String? = try {
        database.workoutDao().open()?.id
    } catch (e: Exception) {
        currentCoroutineContext().ensureActive()
        null
    }

    /** A change of account stops what a running merge would save. */
    private fun forgetMerge() {
        merges++
        mergeJob = null
        merging.value = Merging.NotStarted
    }
}
