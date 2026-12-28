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

    override fun send(uid: String, document: CloudDocument, onResult: (Boolean) -> Unit) {
        failure?.let { throw it }
        sent += Sent(uid, document, onResult) { put(uid, document) }
    }

    override suspend fun readAll(uid: String): List<CloudDocument> {
        failure?.let { throw it }
        return accounts[uid]?.values?.toList().orEmpty()
    }

    override suspend fun deleteAll(uid: String) {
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
