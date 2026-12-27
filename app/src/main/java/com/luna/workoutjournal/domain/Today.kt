package com.luna.workoutjournal.domain

import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Today's date, for anything on screen that depends on it. */
class Today(private val clock: () -> LocalDate) {
    private val current = MutableStateFlow(clock())
    val date: StateFlow<LocalDate> = current

    /** For when the app is in front again: the day may have changed. */
    fun refresh() {
        current.value = clock()
    }
}
