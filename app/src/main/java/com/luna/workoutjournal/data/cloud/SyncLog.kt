package com.luna.workoutjournal.data.cloud

/**
 * Where sync says what went wrong, since the app only says that it did. A message
 * names the kind, id and field at most: never who is signed in or what was saved.
 */
fun interface SyncLog {
    fun error(message: String)
}
