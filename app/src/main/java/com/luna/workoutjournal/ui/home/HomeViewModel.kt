package com.luna.workoutjournal.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.luna.workoutjournal.data.PlaylistRepository
import com.luna.workoutjournal.data.WorkoutRepository
import com.luna.workoutjournal.domain.DayLine
import com.luna.workoutjournal.domain.MonthGrid
import com.luna.workoutjournal.domain.dayLines
import com.luna.workoutjournal.domain.monthGrid
import com.luna.workoutjournal.ui.playlists.NewPlaylist
import com.luna.workoutjournal.ui.playlists.NewPlaylistState
import com.luna.workoutjournal.ui.workout.RestTimer
import com.luna.workoutjournal.ui.workout.StartState
import com.luna.workoutjournal.ui.workout.StartWorkout
import com.luna.workoutjournal.ui.workout.WorkoutQueue
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** This month as Home draws it. */
data class MonthPage(
    val today: LocalDate,
    val grid: MonthGrid,
    val totalGrams: Long,
    /** What each day of the month says when tapped. */
    val lines: Map<LocalDate, List<DayLine>>
)

/** The total, heatmap and day line. */
sealed interface MonthSection {
    data object Loading : MonthSection

    data object Failed : MonthSection

    data class Shown(val month: MonthPage) : MonthSection
}

/** What is under the month. */
sealed interface BottomSection {
    /** There are no playlists: the two ways to begin. */
    data object Offer : BottomSection

    /** Null with no unfinished workout and nothing next. */
    data class Card(val content: HomeCardContent?) : BottomSection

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
    queue: WorkoutQueue,
    rest: RestTimer
) : ViewModel() {
    val starter = StartWorkout(workouts, queue, rest, viewModelScope)
    val newPlaylist = NewPlaylist(playlists, viewModelScope)

    // Filled from the start when the splash has already read the data.
    val uiState: StateFlow<HomeUiState> =
        combine(source.data, newPlaylist.state, starter.state, ::page)
            .stateIn(
                viewModelScope,
                SharingStarted.Lazily,
                page(source.data.value, newPlaylist.state.value, starter.state.value)
            )

    fun retry() = source.retry()

    private fun page(data: HomeData, creation: NewPlaylistState, start: StartState): HomeUiState {
        val state = HomeUiState(creation = creation, start = start)
        return when (val card = data.card) {
            // Nothing before this, so a new user never sees a month of nothing.
            HomePart.Loading -> state

            HomePart.Failed -> {
                val month = section(data.month, openOn = null)
                state.copy(
                    month = month,
                    bottom = BottomSection.Failed.takeIf { month != MonthSection.Failed }
                )
            }

            is HomePart.Loaded -> {
                val loaded = card.value
                val none = loaded.playlists.isEmpty()
                state.copy(
                    month =
                        if (none && !loaded.everFinished) {
                            null
                        } else {
                            section(data.month, loaded.open?.date)
                        },
                    bottom =
                        if (none) BottomSection.Offer else BottomSection.Card(cardFor(loaded))
                )
            }
        }
    }

    private fun section(month: HomePart<HomeMonth>, openOn: LocalDate?): MonthSection =
        when (month) {
            HomePart.Loading -> MonthSection.Loading

            HomePart.Failed -> MonthSection.Failed

            is HomePart.Loaded -> {
                val (today, workouts) = month.value
                val grid = monthGrid(YearMonth.from(today), today, workouts)
                MonthSection.Shown(
                    MonthPage(
                        today = today,
                        grid = grid,
                        totalGrams = grid.totalGrams,
                        lines = grid.days.associate { it.date to dayLines(it, openOn) }
                    )
                )
            }
        }
}
