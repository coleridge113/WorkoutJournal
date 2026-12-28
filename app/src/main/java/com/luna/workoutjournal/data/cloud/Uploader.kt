package com.luna.workoutjournal.data.cloud

import com.luna.workoutjournal.data.db.SyncDao
import com.luna.workoutjournal.data.db.SyncItemEntity
import com.luna.workoutjournal.data.db.SyncKind
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

/** The rest after a pass, in which every request for another becomes one. */
private const val PASS_GAP_MILLIS = 500L

/** Who is signed in. */
fun interface SignedInAccount {
    /** The account's Firebase uid, or null for a guest. */
    fun uid(): String?
}

/**
 * Sends what is pending to the signed-in account, once this phone's data is
 * merged with it. An item is pending until the server confirms the change that
 * was sent, so anything left over is sent by the next run of the app.
 *
 * [scope] has to run on one thread: all that is remembered here is kept on it.
 */
class Uploader(
    private val sync: SyncDao,
    private val reader: DocumentReader,
    private val cloud: CloudStore,
    private val account: SignedInAccount,
    private val memory: SyncMemory,
    private val scope: CoroutineScope,
    private val log: SyncLog = SyncLog {}
) {
    private data class Item(val uid: String, val kind: SyncKind, val id: String)

    /** The `changedAt` last sent of each item the server hasn't answered for. */
    private val onTheWay = mutableMapOf<Item, Long>()

    /** The `changedAt` of each item that was refused. It waits for [uploadPending]. */
    private val refusals = mutableMapOf<Item, Long>()

    private val refusedState = MutableStateFlow(false)

    /** A write was refused and hasn't gone through since. */
    val refused: StateFlow<Boolean> = refusedState.asStateFlow()

    /** Holds one request for a pass, however many ask while one runs. */
    private val wanted = Channel<Unit>(Channel.CONFLATED)

    /** Call once. From then on every change is sent as it is saved. */
    fun start() {
        scope.launch {
            for (request in wanted) {
                sendPending()
                // Each confirmation writes to the table, and so asks for a pass.
                delay(PASS_GAP_MILLIS)
            }
        }
        scope.launch {
            // Every write to the table, not only one that changes the count: an item
            // marked again while it was pending has to go again. If watching fails,
            // [uploadPending] still works.
            sync.pendingCount().catch {}.collect { wanted.trySend(Unit) }
        }
    }

    /**
     * Tries everything pending, refused items too. For when the app comes into
     * view and after a merge.
     */
    fun uploadPending() {
        scope.launch {
            refusals.clear()
            refusedState.value = false
            wanted.trySend(Unit)
        }
    }

    /** Null while nothing may be sent. */
    private fun target(): String? = account.uid()?.takeIf { it == memory.mergedAccount }

    private suspend fun sendPending() {
        val uid = target() ?: return
        val pending =
            try {
                sync.pending()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log.error("Can't read what is pending: ${e.javaClass.simpleName}")
                // The next trigger reads it again.
                return
            }
        for (mark in pending.sortedBy { UPLOAD_ORDER.indexOf(it.kind) }) send(uid, mark)
    }

    private suspend fun send(uid: String, mark: SyncItemEntity) {
        val item = Item(uid, mark.kind, mark.itemId)
        if (onTheWay[item] == mark.changedAt || refusals[item] == mark.changedAt) return
        try {
            val document = reader.read(mark.kind, mark.itemId) ?: return
            // Reading takes a while: the account may have been signed out or be
            // being deleted by now.
            if (target() != uid) return
            // The document's, which is newer than the mark's if it changed just now.
            val changedAt = document.fields["changedAt"] as Long
            forgetRefusal(item)
            onTheWay[item] = changedAt
            cloud.send(uid, document) { accepted ->
                scope.launch { answered(item, changedAt, accepted) }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.error("Upload failed: ${mark.kind} ${mark.itemId}: ${e.javaClass.simpleName}")
            onTheWay.remove(item)
            refuse(item, mark.changedAt)
        }
    }

    private suspend fun answered(item: Item, changedAt: Long, accepted: Boolean) {
        if (accepted) {
            forgetRefusal(item)
            // After a switch of account the change still has to reach the new one.
            if (target() == item.uid) {
                try {
                    sync.confirm(item.kind, item.id, changedAt)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    log.error("Can't confirm ${item.kind} ${item.id}: ${e.javaClass.simpleName}")
                    // Still pending, so the next trigger sends it again.
                }
            }
        } else {
            log.error("Upload refused: ${item.kind} ${item.id}")
            refuse(item, changedAt)
        }
        // Only now: until the mark is cleared, a pass would send it again.
        if (onTheWay[item] == changedAt) onTheWay.remove(item)
    }

    private fun refuse(item: Item, changedAt: Long) {
        refusals[item] = changedAt
        refusedState.value = true
    }

    private fun forgetRefusal(item: Item) {
        refusals.remove(item)
        refusedState.value = refusals.isNotEmpty()
    }
}
