package com.luna.workoutjournal.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.launch

/** What [write] made, or why it failed. A cancellation isn't a failure. */
internal suspend fun <T> attempt(write: suspend () -> T): Result<T> = try {
    Result.success(write())
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    Result.failure(e)
}

/** Runs [write] on [appScope], to its end even if the screen is left, then reports to it. */
internal fun <T> ViewModel.save(
    appScope: CoroutineScope,
    write: suspend () -> T,
    failed: () -> Unit,
    done: (T) -> Unit
) {
    val result = appScope.async { attempt(write) }
    viewModelScope.launch {
        result.await().fold(onSuccess = done, onFailure = { failed() })
    }
}
