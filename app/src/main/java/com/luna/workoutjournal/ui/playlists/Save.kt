package com.luna.workoutjournal.ui.playlists

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.launch

/** Runs [write] on [appScope], to its end even if the screen is left, then reports to it. */
internal fun <T> ViewModel.save(
    appScope: CoroutineScope,
    write: suspend () -> T,
    failed: () -> Unit,
    done: (T) -> Unit
) {
    val result = appScope.async {
        try {
            Result.success(write())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    viewModelScope.launch {
        result.await().fold(onSuccess = done, onFailure = { failed() })
    }
}
