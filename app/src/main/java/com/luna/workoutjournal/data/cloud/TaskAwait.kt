package com.luna.workoutjournal.data.cloud

import com.google.android.gms.tasks.Task
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

/** Waits for a Firebase request. Giving up on the wait doesn't stop the request. */
internal suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { continuation ->
    addOnCompleteListener { task ->
        val failure = task.exception
        when {
            task.isSuccessful -> continuation.resume(task.result)
            failure != null -> continuation.resumeWithException(failure)
            else -> continuation.cancel()
        }
    }
}
