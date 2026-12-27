package com.luna.workoutjournal.ui.playlists

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.luna.workoutjournal.data.PlaylistRepository
import com.luna.workoutjournal.data.ResultRepository
import com.luna.workoutjournal.data.WorkoutRepository
import com.luna.workoutjournal.domain.NameCheck
import com.luna.workoutjournal.domain.PlaylistRecord
import com.luna.workoutjournal.domain.PlaylistSummary
import com.luna.workoutjournal.domain.RotationEntry
import com.luna.workoutjournal.domain.Today
import com.luna.workoutjournal.ui.workout.RestTimer
import com.luna.workoutjournal.ui.workout.StartState
import com.luna.workoutjournal.ui.workout.StartWorkout
import com.luna.workoutjournal.ui.workout.WorkoutQueue
import java.time.LocalDate
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn

sealed interface PlaylistsContent {
    data object Loading : PlaylistsContent

    data object None : PlaylistsContent

    data class Playlists(
        val playlists: List<PlaylistSummary>,
        val rotation: List<RotationEntry>,
        /** By playlist id; one never finished has none. */
        val records: Map<String, PlaylistRecord> = emptyMap(),
        /** What "last done" is counted from. */
        val today: LocalDate = LocalDate.MIN
    ) : PlaylistsContent
}

data class NameForm(
    val name: String = "",
    val problem: NameCheck? = null,
    val failed: Boolean = false
)

/** The form once [name] is in its field. Typing again clears the message. */
internal fun NameForm?.typed(name: String): NameForm? =
    if (this == null || this.name == name) this else NameForm(name)

data class PlaylistsUiState(
    val content: PlaylistsContent = PlaylistsContent.Loading,
    val creation: NewPlaylistState = NewPlaylistState(),
    val start: StartState = StartState()
)

/** The Playlists tab. */
class PlaylistsViewModel(
    repository: PlaylistRepository,
    workouts: WorkoutRepository,
    queue: WorkoutQueue,
    rest: RestTimer,
    results: ResultRepository,
    today: Today
) : ViewModel() {
    val starter = StartWorkout(workouts, queue, rest, viewModelScope)
    val newPlaylist = NewPlaylist(repository, viewModelScope)

    private val content =
        combine(repository.playlists, repository.rotation) { playlists, rotation ->
            if (playlists.isEmpty()) {
                PlaylistsContent.None
            } else {
                PlaylistsContent.Playlists(playlists, rotation)
            }
        }

    /** The playlists never wait for their results, or fail with them. */
    private val records =
        results.records.catch { emit(emptyMap()) }.onStart { emit(emptyMap()) }

    // Kept running while off screen: an old "no playlists" must not show on the way back.
    val uiState: StateFlow<PlaylistsUiState> =
        combine(newPlaylist.state, content, starter.state, records, today.date) {
                creation,
                content,
                start,
                records,
                date
            ->
            val shown =
                if (content is PlaylistsContent.Playlists) {
                    content.copy(records = records, today = date)
                } else {
                    content
                }
            PlaylistsUiState(shown, creation, start)
        }.stateIn(viewModelScope, SharingStarted.Lazily, PlaylistsUiState())
}
