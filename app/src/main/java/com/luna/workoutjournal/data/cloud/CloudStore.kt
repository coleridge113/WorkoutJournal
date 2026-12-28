package com.luna.workoutjournal.data.cloud

import com.luna.workoutjournal.data.db.SyncKind
import java.io.IOException

/** The server didn't answer in time, or couldn't be reached. */
class CloudUnreachableException(cause: Throwable? = null) :
    IOException("Couldn't reach the server", cause)

/**
 * The order kinds go up in: each may refer to those before it, so a run that
 * stops partway leaves nothing referring to what isn't there.
 */
val UPLOAD_ORDER =
    listOf(SyncKind.EXERCISE, SyncKind.PLAYLIST, SyncKind.WORKOUT, SyncKind.SETTINGS)

/**
 * The same, backwards, for deleting. The settings stay until last: a playlist
 * missing from their rotation is dropped by the next merge.
 */
val DELETE_ORDER = UPLOAD_ORDER.filter { it != SyncKind.SETTINGS }.reversed() + SyncKind.SETTINGS

/** The cloud copy of each account's documents. */
interface CloudStore {
    /**
     * Writes [document] over the one with its kind and id, and returns at once.
     * [onResult] gets true when the server has it and false if it refuses. With
     * no connection it isn't called until there is one.
     */
    fun send(uid: String, document: CloudDocument, onResult: (accepted: Boolean) -> Unit)

    /**
     * Every document of [uid], asked of the server, so it fails with no connection.
     * Writes and deletes this process hasn't had an answer for show in it too.
     *
     * @throws CloudUnreachableException if the server doesn't answer.
     */
    suspend fun readAll(uid: String): List<CloudDocument>

    /**
     * Deletes every document of [uid], and returns once the server has confirmed
     * it. A failure can leave some of them: calling it again deletes the rest.
     *
     * @throws CloudUnreachableException if the server doesn't answer.
     */
    suspend fun deleteAll(uid: String)
}
