package com.luna.workoutjournal.ui.workout

import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * One queue for every workout write, outliving the screen that asked. Writes run
 * one at a time in the order asked. Call it from the main thread only, on a
 * [scope] that runs there.
 */
class WorkoutQueue(private val scope: CoroutineScope) {
    private val turn = Mutex()

    fun <T> submit(write: suspend () -> T): Deferred<Result<T>> = scope.async {
        turn.withLock {
            try {
                Result.success(write())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }
}
