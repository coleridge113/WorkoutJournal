package com.luna.workoutjournal.ui.past

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.luna.workoutjournal.data.PlaylistRepository
import com.luna.workoutjournal.data.ResultRepository
import com.luna.workoutjournal.domain.Today
import com.luna.workoutjournal.domain.lastDoneBefore
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

/** A playlist that can be added; [lastDone] is before the day, or null. */
data class ChoosePlaylist(val id: String, val name: String, val lastDone: LocalDate?)

sealed interface ChooseContent {
    data object Loading : ChooseContent

    data object Failed : ChooseContent

    /** No playlist has exercises. */
    data object None : ChooseContent

    data class Playlists(val rows: List<ChoosePlaylist>) : ChooseContent
}

data class ChoosePlaylistUiState(
    val date: LocalDate,
    val today: LocalDate,
    val content: ChooseContent = ChooseContent.Loading
)

/** Which playlist a workout added to a past day was. */
@OptIn(ExperimentalCoroutinesApi::class)
class ChoosePlaylistViewModel(
    epochDay: Long,
    private val playlists: PlaylistRepository,
    private val results: ResultRepository,
    today: Today
) : ViewModel() {
    private val date = LocalDate.ofEpochDay(epochDay)
    private val attempt = MutableStateFlow(0)

    private val content = attempt.flatMapLatest {
        combine(playlists.playlists, results.history) { all, history ->
            val last = lastDoneBefore(history, date)
            val rows =
                all.filter { it.exerciseCount > 0 }
                    .map { ChoosePlaylist(it.id, it.name, last[it.id]) }
            if (rows.isEmpty()) ChooseContent.None else ChooseContent.Playlists(rows)
        }.catch { emit(ChooseContent.Failed) }
    }

    val uiState: StateFlow<ChoosePlaylistUiState> =
        combine(content, today.date) { content, today ->
            ChoosePlaylistUiState(date, today, content)
        }.stateIn(
            viewModelScope,
            SharingStarted.Lazily,
            ChoosePlaylistUiState(date, today.date.value)
        )

    fun retry() = attempt.update { it + 1 }
}
