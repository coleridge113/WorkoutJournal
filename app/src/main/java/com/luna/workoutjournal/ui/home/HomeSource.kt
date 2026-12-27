package com.luna.workoutjournal.ui.home

import com.luna.workoutjournal.data.PlaylistRepository
import com.luna.workoutjournal.data.ResultRepository
import com.luna.workoutjournal.data.WorkoutRepository
import com.luna.workoutjournal.domain.DayWorkout
import com.luna.workoutjournal.domain.OpenWorkout
import com.luna.workoutjournal.domain.PlaylistSummary
import com.luna.workoutjournal.domain.RotationEntry
import com.luna.workoutjournal.domain.Today
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

sealed interface HomePart<out T> {
    data object Loading : HomePart<Nothing>

    data object Failed : HomePart<Nothing>

    data class Loaded<T>(val value: T) : HomePart<T>
}

/** [workouts] are those of [today]'s month. */
data class HomeMonth(val today: LocalDate, val workouts: List<DayWorkout>)

/** What the card, or the offer of a first playlist, is picked from. */
data class HomeCardData(
    val playlists: List<PlaylistSummary>,
    val rotation: List<RotationEntry>,
    val open: OpenWorkout?,
    /** Of the first finished workout; null with none. */
    val firstDate: LocalDate?
)

/** The two parts load and fail apart. */
data class HomeData(
    val month: HomePart<HomeMonth> = HomePart.Loading,
    val card: HomePart<HomeCardData> = HomePart.Loading
) {
    val settled: Boolean
        get() = month != HomePart.Loading && card != HomePart.Loading
}

/**
 * What Home shows. It lives as long as the app, so the splash can wait for it
 * before Home is built.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class HomeSource(
    private val playlists: PlaylistRepository,
    private val workouts: WorkoutRepository,
    private val results: ResultRepository,
    today: Today,
    scope: CoroutineScope
) {
    private val attempt = MutableStateFlow(0)

    private val month: Flow<HomePart<HomeMonth>> =
        combine(attempt, today.date) { _, date -> date }.flatMapLatest { date ->
            results.month(YearMonth.from(date))
                .map<List<DayWorkout>, HomePart<HomeMonth>> {
                    HomePart.Loaded(HomeMonth(date, it))
                }
                .catch { emit(HomePart.Failed) }
        }

    private val card: Flow<HomePart<HomeCardData>> = attempt.flatMapLatest { readCard() }

    /** Read from the first time it is collected, and kept current from then on. */
    val data: StateFlow<HomeData> =
        combine(
            // Only at the very start, so a retry keeps the old answer on screen.
            month.onStart { emit(HomePart.Loading) },
            card.onStart { emit(HomePart.Loading) },
            ::HomeData
        )
            .stateIn(scope, SharingStarted.Lazily, HomeData())

    /** Reads both parts again. The old answer stays until the new one arrives. */
    fun retry() {
        attempt.update { it + 1 }
    }

    private fun readCard(): Flow<HomePart<HomeCardData>> = combine(
        playlists.playlists,
        playlists.rotation,
        workouts.openWorkout,
        results.firstDate
    ) { all, rotation, open, firstDate ->
        val loaded: HomePart<HomeCardData> =
            HomePart.Loaded(HomeCardData(all, rotation, open, firstDate))
        loaded
    }.catch { emit(HomePart.Failed) }
}
