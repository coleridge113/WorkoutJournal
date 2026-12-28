package com.luna.workoutjournal.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.luna.workoutjournal.data.PlaylistRepository
import com.luna.workoutjournal.data.ResultRepository
import com.luna.workoutjournal.data.WorkoutRepository
import com.luna.workoutjournal.domain.Today
import com.luna.workoutjournal.ui.playlists.NewPlaylist
import com.luna.workoutjournal.ui.playlists.NewPlaylistState
import com.luna.workoutjournal.ui.workout.RestTimer
import com.luna.workoutjournal.ui.workout.StartState
import com.luna.workoutjournal.ui.workout.StartWorkout
import com.luna.workoutjournal.ui.workout.WorkoutQueue
import java.time.LocalDate
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** What is under the month. */
sealed interface BottomSection {
    /** There are no playlists: the two ways to begin. */
    data object Offer : BottomSection

    data class Card(val content: HomeCardContent) : BottomSection

    data object Failed : BottomSection
}

data class HomeUiState(
    /** Null while nothing has loaded, and for someone who has never trained or made a playlist. */
    val month: MonthSection? = null,
    /** Null while loading, and when the month's failure already says it all. */
    val bottom: BottomSection? = null,
    val creation: NewPlaylistState = NewPlaylistState(),
    val start: StartState = StartState()
)

class HomeViewModel(
    private val source: HomeSource,
    playlists: PlaylistRepository,
    workouts: WorkoutRepository,
    results: ResultRepository,
    today: Today,
    queue: WorkoutQueue,
    rest: RestTimer
) : ViewModel() {
    val starter = StartWorkout(workouts, queue, rest, viewModelScope)
    val newPlaylist = NewPlaylist(playlists, viewModelScope)

    private val months = MonthBrowser(source, results, today)

    // Filled from the start when the splash has already read the data.
    val uiState: StateFlow<HomeUiState> =
        combine(source.data, months.viewing, newPlaylist.state, starter.state, ::page)
            .stateIn(
                viewModelScope,
                SharingStarted.Lazily,
                page(source.data.value, months.start, newPlaylist.state.value, starter.state.value)
            )

    fun retry() {
        source.retry()
        months.retry()
    }

    fun earlierMonth() = months.earlierMonth()

    fun laterMonth() = months.laterMonth()

    fun selectDay(date: LocalDate) = months.selectDay(date)

    fun openingWorkout() =
        months.openingWorkout((uiState.value.month as? MonthSection.Shown)?.month)

    fun onTop() = months.onTop()

    fun left() = months.left()

    private fun page(
        data: HomeData,
        viewing: Viewing,
        creation: NewPlaylistState,
        start: StartState
    ): HomeUiState {
        val state = HomeUiState(creation = creation, start = start)
        return when (val card = data.card) {
            // Nothing before this, so a new user never sees a month of nothing.
            HomePart.Loading -> state

            HomePart.Failed -> {
                val month =
                    monthSection(data.month, viewing, firstDate = null, openOn = null)
                        .withTodayUnknown()
                state.copy(
                    month = month,
                    bottom = BottomSection.Failed.takeIf { month !is MonthSection.Failed }
                )
            }

            is HomePart.Loaded -> {
                val loaded = card.value
                val none = loaded.playlists.isEmpty()
                state.copy(
                    month =
                        if (none && loaded.firstDate == null) {
                            null
                        } else {
                            monthSection(data.month, viewing, loaded.firstDate, loaded.open?.date)
                        },
                    bottom =
                        if (none) BottomSection.Offer else BottomSection.Card(cardFor(loaded))
                )
            }
        }
    }
}
