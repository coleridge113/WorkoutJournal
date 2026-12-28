package com.luna.workoutjournal.data.cloud

import com.google.android.gms.tasks.Task
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.MemoryCacheSettings
import com.google.firebase.firestore.Source
import com.luna.workoutjournal.data.db.SyncKind
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout

/** How long each request to the server is waited for. */
private const val TIMEOUT_MILLIS = 30_000L

/** The most writes Firestore takes in one batch. */
private const val BATCH_LIMIT = 500

private val SyncKind.collection: String
    get() = when (this) {
        SyncKind.PLAYLIST -> "playlists"
        SyncKind.WORKOUT -> "workouts"
        SyncKind.EXERCISE -> "exercises"
        SyncKind.SETTINGS -> "settings"
    }

/** Documents at `users/{uid}/{collection}/{id}`, as `firestore.rules` allows them. */
class FirestoreCloudStore : CloudStore {
    private val firestore by lazy {
        FirebaseFirestore.getInstance().apply {
            // Nothing is kept on disk: the `sync_item` table is the only queue of writes.
            firestoreSettings =
                FirebaseFirestoreSettings.Builder()
                    .setLocalCacheSettings(MemoryCacheSettings.newBuilder().build())
                    .build()
        }
    }

    private fun collection(uid: String, kind: SyncKind) =
        firestore.collection("users").document(uid).collection(kind.collection)

    override fun send(uid: String, document: CloudDocument, onResult: (Boolean) -> Unit) {
        collection(uid, document.kind)
            .document(document.id)
            .set(document.fields)
            .addOnCompleteListener { onResult(it.isSuccessful) }
    }

    /** The collections are fetched together. One that fails fails the whole read. */
    override suspend fun readAll(uid: String): List<CloudDocument> = coroutineScope {
        SyncKind.entries
            .map { kind ->
                async {
                    fromServer(collection(uid, kind).get(Source.SERVER)).documents.map {
                        CloudDocument(kind, it.id, it.data.orEmpty())
                    }
                }
            }.awaitAll()
            .flatten()
    }

    /**
     * A batch holds [BATCH_LIMIT] deletes, so a collection with more takes several,
     * one after the other. Each has its own time limit, so a long history isn't
     * cut off for being long.
     */
    override suspend fun deleteAll(uid: String) {
        for (kind in DELETE_ORDER) {
            val found = fromServer(collection(uid, kind).get(Source.SERVER)).documents
            for (part in found.chunked(BATCH_LIMIT)) {
                val batch = firestore.batch()
                part.forEach { batch.delete(it.reference) }
                fromServer(batch.commit())
            }
        }
    }

    private suspend fun <T> fromServer(request: Task<T>): T = try {
        withTimeout(TIMEOUT_MILLIS) { request.await() }
    } catch (e: TimeoutCancellationException) {
        // The caller's own time limit is its business, not a server that didn't answer.
        currentCoroutineContext().ensureActive()
        throw CloudUnreachableException(e)
    } catch (e: FirebaseFirestoreException) {
        if (e.code != FirebaseFirestoreException.Code.UNAVAILABLE) throw e
        throw CloudUnreachableException(e)
    }
}
