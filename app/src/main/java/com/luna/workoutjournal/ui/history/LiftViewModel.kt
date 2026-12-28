package com.luna.workoutjournal.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.luna.workoutjournal.data.ResultRepository
import com.luna.workoutjournal.domain.LiftHistory
import com.luna.workoutjournal.domain.Today
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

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

private sealed interface LiftRead {
    data object Failed : LiftRead

    /** A null lift has no session. */
    data class Loaded(val lift: LiftHistory?) : LiftRead
}

/** One exercise's page. */
@OptIn(ExperimentalCoroutinesApi::class)
class LiftViewModel(
    private val exerciseId: String,
    private val results: ResultRepository,
    today: Today
) : ViewModel() {
    private val attempt = MutableStateFlow(0)

    /** The lift as last read. */
    private var saved: LiftHistory? = null

    val uiState: StateFlow<LiftUiState> =
        combine(
            attempt.flatMapLatest { read() }
                .onEach { if (it is LiftRead.Loaded && it.lift != null) saved = it.lift },
            today.date
        ) { read, date ->
            LiftUiState(
                lift = saved,
                failed = read == LiftRead.Failed,
                gone = read is LiftRead.Loaded && read.lift == null,
                today = date
            )
        }.stateIn(viewModelScope, SharingStarted.Lazily, LiftUiState())

    private fun read(): Flow<LiftRead> = results.lift(exerciseId)
        .map<LiftHistory?, LiftRead> { LiftRead.Loaded(it) }
        .catch { emit(LiftRead.Failed) }

    fun retry() {
        attempt.update { it + 1 }
    }
}
