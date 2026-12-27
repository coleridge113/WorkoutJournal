package com.luna.workoutjournal.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.luna.workoutjournal.data.PlaylistRepository
import com.luna.workoutjournal.data.ResultRepository
import com.luna.workoutjournal.data.WorkoutRepository
import com.luna.workoutjournal.domain.DayLine
import com.luna.workoutjournal.domain.DayWorkout
import com.luna.workoutjournal.domain.MonthGrid
import com.luna.workoutjournal.domain.Today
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
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

/** One month as Home draws it. */
data class MonthPage(
    val today: LocalDate,
    val month: YearMonth = YearMonth.from(today),
    val selected: LocalDate = today,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val grid: MonthGrid,
    val totalGrams: Long,
    /** What each day of the month says when tapped. */
    val lines: Map<LocalDate, List<DayLine>>
)

/** The total, heatmap and day line. */
sealed interface MonthSection {
    data object Loading : MonthSection

    /** The arrows stay, so another month can still be reached. */
    data class Failed(val canGoBack: Boolean = false, val canGoForward: Boolean = false) :
        MonthSection

    data class Shown(val month: MonthPage) : MonthSection
}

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

/**
 * The month and day asked for on the date [on]; on any other date they are
 * forgotten. A null month is this one, a null day is picked for the month shown.
 */
private data class Choice(
    val on: LocalDate,
    val month: YearMonth? = null,
    val day: LocalDate? = null
) {
    fun at(date: LocalDate) = if (on == date) this else Choice(date)
}

/** A month before this one, as read for this page. */
private sealed interface Earlier {
    val month: YearMonth

    data class Loaded(override val month: YearMonth, val workouts: List<DayWorkout>) : Earlier

    data class Failed(override val month: YearMonth) : Earlier
}

/** What is being looked at. [earlier] is the last answer, not always for the month asked for. */
private data class Viewing(val choice: Choice, val today: LocalDate, val earlier: Earlier?)

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(
    private val source: HomeSource,
    playlists: PlaylistRepository,
    workouts: WorkoutRepository,
    private val results: ResultRepository,
    private val today: Today,
    queue: WorkoutQueue,
    rest: RestTimer
) : ViewModel() {
    val starter = StartWorkout(workouts, queue, rest, viewModelScope)
    val newPlaylist = NewPlaylist(playlists, viewModelScope)

    private val choice = MutableStateFlow(Choice(today.date.value))
    private val attempt = MutableStateFlow(0)

    /** A workout was just opened from here, so leaving for it keeps the month. */
    private var openingOne = false

    // This month is the source's; another is read here.
    private val earlier: Flow<Earlier?> =
        combine(choice, today.date, attempt) { choice, date, attempt ->
            choice.at(date).month to attempt
        }.distinctUntilChanged().flatMapLatest { (month, _) ->
            if (month == null) {
                flowOf(null)
            } else {
                results.month(month)
                    .map<List<DayWorkout>, Earlier?> { Earlier.Loaded(month, it) }
                    .catch { emit(Earlier.Failed(month)) }
            }
        }

    private val viewing: Flow<Viewing> =
        combine(choice, today.date, earlier) { choice, date, earlier ->
            Viewing(choice.at(date), date, earlier)
        }

    // Filled from the start when the splash has already read the data.
    val uiState: StateFlow<HomeUiState> =
        combine(source.data, viewing, newPlaylist.state, starter.state, ::page)
            .stateIn(
                viewModelScope,
                SharingStarted.Lazily,
                page(
                    source.data.value,
                    Viewing(choice.value, today.date.value, null),
                    newPlaylist.state.value,
                    starter.state.value
                )
            )

    fun retry() {
        source.retry()
        attempt.update { it + 1 }
    }

    /** Steps from the month asked for, so two quick taps go two months. */
    fun earlierMonth() {
        val card = source.data.value.card as? HomePart.Loaded ?: return
        val first = card.value.firstDate ?: return
        val asked = askedMonth()
        if (asked > YearMonth.from(first)) show(asked.minusMonths(1))
    }

    fun laterMonth() {
        val asked = askedMonth()
        if (asked < YearMonth.from(today.date.value)) show(asked.plusMonths(1))
    }

    private fun askedMonth() =
        choice.value.at(today.date.value).month ?: YearMonth.from(today.date.value)

    private fun show(month: YearMonth) {
        val date = today.date.value
        choice.value = Choice(date, month.takeIf { it != YearMonth.from(date) })
    }

    fun selectDay(date: LocalDate) {
        choice.update { it.at(today.date.value).copy(day = date) }
    }

    /** Pins the month and day shown, so that a fix or delete there doesn't move them. */
    fun openingWorkout() {
        openingOne = true
        val shown = (uiState.value.month as? MonthSection.Shown)?.month ?: return
        val date = today.date.value
        choice.value =
            Choice(date, shown.month.takeIf { it != YearMonth.from(date) }, shown.selected)
    }

    /** A workout opened from here has been closed again, so the next leave is a real one. */
    fun onTop() {
        openingOne = false
    }

    /** Home is off screen: it opens on today again, unless a workout was opened from it. */
    fun left() {
        if (openingOne) {
            openingOne = false
        } else {
            choice.value = Choice(today.date.value)
        }
    }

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
                val month = section(data.month, viewing, firstDate = null, openOn = null)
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
                            section(data.month, viewing, loaded.firstDate, loaded.open?.date)
                        },
                    bottom =
                        if (none) BottomSection.Offer else BottomSection.Card(cardFor(loaded))
                )
            }
        }
    }

    /**
     * The month asked for. Until an earlier one is read, the last month read stays,
     * so that a total, its squares and their lines always belong together.
     */
    private fun section(
        current: HomePart<HomeMonth>,
        viewing: Viewing,
        firstDate: LocalDate?,
        openOn: LocalDate?
    ): MonthSection {
        val thisMonth = YearMonth.from(viewing.today)
        val asked = viewing.choice.month ?: thisMonth
        val canGoBack = firstDate != null && asked > YearMonth.from(firstDate)
        val canGoForward = asked < thisMonth
        val failed = MonthSection.Failed(canGoBack, canGoForward)
        fun shown(month: YearMonth, today: LocalDate, workouts: List<DayWorkout>): MonthSection {
            val grid = monthGrid(month, today, workouts)
            return MonthSection.Shown(
                MonthPage(
                    today = today,
                    month = month,
                    selected = viewing.choice.day?.takeIf { YearMonth.from(it) == month }
                        ?: openingDay(grid, today),
                    canGoBack = canGoBack,
                    canGoForward = canGoForward,
                    grid = grid,
                    totalGrams = grid.totalGrams,
                    lines = grid.days.associate { it.date to dayLines(it, openOn) }
                )
            )
        }

        val earlier = viewing.earlier.takeIf { asked != thisMonth }
        if (earlier is Earlier.Loaded) {
            return shown(earlier.month, viewing.today, earlier.workouts)
        }
        if (earlier is Earlier.Failed && earlier.month == asked) return failed
        return when (current) {
            HomePart.Loading -> MonthSection.Loading

            HomePart.Failed -> failed

            is HomePart.Loaded ->
                current.value.let { shown(YearMonth.from(it.today), it.today, it.workouts) }
        }
    }

    /** Today, or in an earlier month its last day with a workout, else its last day. */
    private fun openingDay(grid: MonthGrid, today: LocalDate): LocalDate =
        grid.days.firstOrNull { it.date == today }?.date
            ?: (grid.days.lastOrNull { it.workouts.isNotEmpty() } ?: grid.days.last()).date
}
