package com.luna.workoutjournal.data.cloud

import com.luna.workoutjournal.data.db.SyncKind

/** A cloud that answers a write only when the test says, as the server does when it can. */
class FakeCloudStore : CloudStore {
    class Sent(
        val uid: String,
        val document: CloudDocument,
        private val onResult: (Boolean) -> Unit,
        private val save: () -> Unit
    ) {
        fun accept() {
            save()
            onResult(true)
        }

        fun refuse() = onResult(false)
    }

    /** Every write asked for, in order. */
    val sent = mutableListOf<Sent>()

    /** What each account's cloud holds. */
    val accounts = mutableMapOf<String, MutableMap<Pair<SyncKind, String>, CloudDocument>>()

    /** Thrown by every call while set. */
    var failure: Exception? = null

    fun put(uid: String, document: CloudDocument) {
        accounts.getOrPut(uid, ::mutableMapOf)[document.kind to document.id] = document
    }

    /** What was asked of the cloud, in order. */
    val calls = mutableListOf<String>()

    /** Run before the server answers a read or a delete. */
    var onRead: suspend (uid: String) -> Unit = {}
    var onDelete: suspend (uid: String) -> Unit = {}

    /** Run after the server has answered a read and before the caller hears of it. */
    var afterRead: suspend () -> Unit = {}

    override fun send(uid: String, document: CloudDocument, onResult: (Boolean) -> Unit) {
        calls += "send $uid"
        failure?.let { throw it }
        sent += Sent(uid, document, onResult) { put(uid, document) }
    }

    override suspend fun readAll(uid: String): List<CloudDocument> {
        calls += "read $uid"
        onRead(uid)
        failure?.let { throw it }
        val documents = accounts[uid]?.values?.toList().orEmpty()
        afterRead()
        return documents
    }

    override suspend fun deleteAll(uid: String) {
        calls += "delete $uid"
        onDelete(uid)
        failure?.let { throw it }
        accounts.remove(uid)
    }
}

class FakeSyncMemory : SyncMemory {
    override var mergedAccount: String? = null
    override var lastAccount: String? = null
    override var launchChoiceMade = false
    override var approvedAccount: String? = null
}
