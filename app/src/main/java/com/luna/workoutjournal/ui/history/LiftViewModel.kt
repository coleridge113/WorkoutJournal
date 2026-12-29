package com.luna.workoutjournal.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.luna.workoutjournal.data.ResultRepository
import com.luna.workoutjournal.domain.LiftHistory
import com.luna.workoutjournal.domain.Today
import com.luna.workoutjournal.ui.Read
import com.luna.workoutjournal.ui.Reading
import java.time.LocalDate
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn

data class LiftUiState(
    /** Null while loading. Kept once it is gone, so the page leaves with it. */
    val lift: LiftHistory? = null,
    /** The lift couldn't be read. */
    val failed: Boolean = false,
    /** No session is left: close the page. */
    val gone: Boolean = false,
    /** Null while loading. */
    val today: LocalDate? = null
)

/** One exercise's page. */
class LiftViewModel(
    private val exerciseId: String,
    private val results: ResultRepository,
    today: Today
) : ViewModel() {
    /** A null lift has no session. */
    private val reading = Reading { results.lift(exerciseId) }

    /** The lift as last read. */
    private var saved: LiftHistory? = null

    val uiState: StateFlow<LiftUiState> =
        combine(
            reading.reads
                .onEach { if (it is Read.Loaded && it.value != null) saved = it.value },
            today.date
        ) { read, date ->
            LiftUiState(
                lift = saved,
                failed = read == Read.Failed,
                gone = read is Read.Loaded && read.value == null,
                today = date
            )
        }.stateIn(viewModelScope, SharingStarted.Lazily, LiftUiState())

    fun retry() = reading.retry()
}
