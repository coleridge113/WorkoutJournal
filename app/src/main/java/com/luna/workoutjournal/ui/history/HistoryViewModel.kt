package com.luna.workoutjournal.ui.history

import androidx.compose.foundation.lazy.LazyListState
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.luna.workoutjournal.data.PlaylistRepository
import com.luna.workoutjournal.data.ResultRepository
import com.luna.workoutjournal.domain.DayWorkout
import com.luna.workoutjournal.domain.LiftTrend
import com.luna.workoutjournal.domain.MuscleSets
import com.luna.workoutjournal.domain.PlaylistSummary
import com.luna.workoutjournal.domain.PlaylistWorkout
import com.luna.workoutjournal.domain.Today
import com.luna.workoutjournal.domain.WeeklySets
import com.luna.workoutjournal.domain.firstDayShown
import com.luna.workoutjournal.domain.weeklySets
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

enum class HistoryView {
    WORKOUTS,
    LIFTS,
    MUSCLES
}

data class PlaylistFilter(val id: String, val name: String)

sealed interface HistoryUiState {
    data object Loading : HistoryUiState

    data object Failed : HistoryUiState

    /** No workout has been finished. */
    data object Empty : HistoryUiState

    data class Page(
        val view: HistoryView,
        /** A to Z; empty hides the row. */
        val filters: List<PlaylistFilter>,
        /** A playlist id; null is all of them. */
        val chosen: String?,
        /** Those of [chosen], the latest start first. */
        val workouts: List<DayWorkout>,
        val lifts: List<LiftTrend>,
        val weekly: WeeklySets,
        val today: LocalDate
    ) : HistoryUiState
}

private sealed interface Read {
    data object Failed : Read

    data class Loaded(
        val history: List<PlaylistWorkout>,
        val lifts: List<LiftTrend>,
        val muscles: MuscleSets,
        val playlists: List<PlaylistSummary>
    ) : Read
}

private data class Choice(
    val view: HistoryView = HistoryView.WORKOUTS,
    val playlistId: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModel(
    private val playlists: PlaylistRepository,
    private val results: ResultRepository,
    private val today: Today
) : ViewModel() {
    private val attempt = MutableStateFlow(0)
    private val choice = MutableStateFlow(Choice())

    // Held with the choice and not saved, so a restored app starts all of them over.
    val workoutList = LazyListState()
    val liftList = LazyListState()
    val muscleList = LazyListState()

    val uiState: StateFlow<HistoryUiState> =
        combine(attempt.flatMapLatest { read() }, choice, today.date, ::state)
            // Stops reading once the tab is left, and keeps the last page for the return.
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HistoryUiState.Loading)

    fun show(view: HistoryView) = choice.update { it.copy(view = view) }

    fun filter(playlistId: String?) = choice.update { it.copy(playlistId = playlistId) }

    /** Reads again. The old answer stays until the new one arrives. */
    fun retry() = attempt.update { it + 1 }

    private fun read(): Flow<Read> = combine(
        results.history,
        results.lifts,
        muscles(),
        playlists.playlists
    ) { history, lifts, muscles, all ->
        val loaded: Read = Read.Loaded(history, lifts, muscles, all)
        loaded
    }.catch { emit(Read.Failed) }

    /** Asked for again only once a new week moves the first day shown. */
    private fun muscles(): Flow<MuscleSets> = today.date
        .map(::firstDayShown)
        .distinctUntilChanged()
        .flatMapLatest { results.muscleSets(it) }

    private fun state(read: Read, choice: Choice, today: LocalDate): HistoryUiState = when (read) {
        Read.Failed -> HistoryUiState.Failed

        is Read.Loaded ->
            if (read.history.isEmpty()) HistoryUiState.Empty else page(read, choice, today)
    }

    private fun page(read: Read.Loaded, choice: Choice, today: LocalDate): HistoryUiState.Page {
        val done = read.history.map { it.playlistId }.toSet()
        // Deleted playlists count towards two, but have no filter.
        val filters =
            if (done.size < 2) {
                emptyList()
            } else {
                read.playlists
                    .filter { it.id in done }
                    .map { PlaylistFilter(it.id, it.name) }
                    .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
            }
        val chosen = choice.playlistId?.takeIf { id -> filters.any { it.id == id } }
        return HistoryUiState.Page(
            view = choice.view,
            filters = filters,
            chosen = chosen,
            workouts =
                read.history
                    .filter { chosen == null || it.playlistId == chosen }
                    .map { it.workout },
            lifts = read.lifts,
            // Worked out from the days, so counts read before a new week can't sit
            // under the wrong one.
            weekly = weeklySets(read.muscles, today),
            today = today
        )
    }
}
