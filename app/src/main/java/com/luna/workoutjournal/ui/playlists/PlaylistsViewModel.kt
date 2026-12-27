package com.luna.workoutjournal.ui.playlists

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.luna.workoutjournal.data.PlaylistRepository
import com.luna.workoutjournal.data.ResultRepository
import com.luna.workoutjournal.data.WorkoutRepository
import com.luna.workoutjournal.domain.FinishedSummary
import com.luna.workoutjournal.domain.NameCheck
import com.luna.workoutjournal.domain.OpenWorkout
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
        /** Null with no unfinished workout and nothing next. */
        val card: HomeCardContent? = null,
        val lastFinished: FinishedSummary? = null,
        /** By playlist id; one never finished has none. */
        val records: Map<String, PlaylistRecord> = emptyMap(),
        /** What "last done" is counted from. */
        val today: LocalDate = LocalDate.MIN
    ) : PlaylistsContent
}

/** What Home's card offers. */
sealed interface HomeCardContent {
    data class Unfinished(val workoutId: String, val playlistName: String) : HomeCardContent

    /** With no exercises, the playlist can't be started yet. */
    data class Next(val playlistId: String, val playlistName: String, val exerciseCount: Int) :
        HomeCardContent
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

/** Both the Home and the Playlists tab use this, each with its own. */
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
        combine(
            repository.playlists,
            repository.rotation,
            workouts.openWorkout,
            workouts.lastFinished
        ) { playlists, rotation, open, lastFinished ->
            if (playlists.isEmpty()) {
                PlaylistsContent.None
            } else {
                PlaylistsContent.Playlists(playlists, rotation, card(open, rotation), lastFinished)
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

    private fun card(open: OpenWorkout?, rotation: List<RotationEntry>): HomeCardContent? {
        if (open != null) return HomeCardContent.Unfinished(open.id, open.playlistName)
        val next = rotation.firstOrNull { it.isNext } ?: return null
        return HomeCardContent.Next(next.playlistId, next.playlistName, next.exerciseCount)
    }
}
