package com.luna.workoutjournal.ui

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** What came of reading something a screen shows. */
sealed interface Read<out T> {
    data class Loaded<T>(val value: T) : Read<T>

    data object Failed : Read<Nothing>
}

/** Reads [source], and reads it again on [retry] after a failure. */
class Reading<T>(private val source: () -> Flow<T>) {
    private val attempt = MutableStateFlow(0)

    @OptIn(ExperimentalCoroutinesApi::class)
    val reads: Flow<Read<T>> =
        attempt.flatMapLatest {
            source()
                .map<T, Read<T>> { Read.Loaded(it) }
                .catch { emit(Read.Failed) }
        }

    fun retry() = attempt.update { it + 1 }
}
