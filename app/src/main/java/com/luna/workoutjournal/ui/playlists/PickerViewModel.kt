package com.luna.workoutjournal.ui.playlists

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.luna.workoutjournal.data.CreateResult
import com.luna.workoutjournal.data.ExerciseRepository
import com.luna.workoutjournal.data.PlaylistRepository
import com.luna.workoutjournal.data.WorkoutRepository
import com.luna.workoutjournal.domain.Exercise
import com.luna.workoutjournal.domain.NameCheck
import com.luna.workoutjournal.domain.StarterPlaylists
import com.luna.workoutjournal.domain.searchExercises
import com.luna.workoutjournal.ui.navigation.PickerTarget
import com.luna.workoutjournal.ui.workout.WorkoutQueue
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class OwnForm(
    val name: String = "",
    val muscle: String? = null,
    val usesBodyWeight: Boolean? = null,
    val sharePercent: Int? = null,
    val problem: NameCheck? = null,
    val failed: Boolean = false
)

data class PickerUiState(
    val loading: Boolean = true,
    val results: List<Exercise> = emptyList(),
    val muscles: List<String> = emptyList(),
    val muscle: String? = null,
    val listEmpty: Boolean = false,
    val canCreate: Boolean = false,
    val loadFailed: Boolean = false,
    val added: Set<String> = emptySet(),
    val ticked: List<String> = emptyList(),
    val askingShareFor: String? = null,
    val own: OwnForm? = null,
    val askingOwnShare: Boolean = false,
    val saving: Boolean = false,
    val saveFailed: Boolean = false,
    val goBack: Boolean = false,
    /** What [results] were searched for, which can be behind what is typed. */
    val searched: Search = Search()
)

data class Search(val query: String = "", val muscle: String? = null)

/** One search's answer, with the whole list it came from. */
private data class Found(
    val all: List<Exercise>,
    val results: List<Exercise>,
    val muscles: List<String>,
    val search: Search
)

private data class Picking(
    val search: Search = Search(),
    /** In the order ticked. */
    val ticked: List<String> = emptyList(),
    /** Answers to the share question, for ticked exercises only. */
    val shares: Map<String, Int> = emptyMap(),
    val askingShareFor: String? = null,
    val own: OwnForm? = null,
    val askingOwnShare: Boolean = false,
    val saving: Boolean = false,
    val saveFailed: Boolean = false,
    val loadingList: Boolean = false,
    val loadFailed: Boolean = false,
    val added: Boolean = false,
    val wentBack: Boolean = false
)

/**
 * Ticks exercises for [target]. Saves run on [appScope], so leaving
 * doesn't stop them.
 */
class PickerViewModel(
    private val target: PickerTarget,
    private val playlists: PlaylistRepository,
    private val exercises: ExerciseRepository,
    private val workouts: WorkoutRepository,
    private val queue: WorkoutQueue,
    private val appScope: CoroutineScope,
    private val searchDispatcher: CoroutineDispatcher = Dispatchers.Default
) : ViewModel() {
    private val picking = MutableStateFlow(Picking())

    /** The last answer shown. */
    private var found: Found? = null

    @OptIn(ExperimentalCoroutinesApi::class)
    private val searches = combine(
        exercises.exercises,
        // Read once, so rows don't move while the picker is open.
        flow { emit(exercises.usedIds.first()) },
        picking.map { it.search }.distinctUntilChanged()
    ) { all, yours, search -> Triple(all, yours, search) }
        .mapLatest { (all, yours, search) ->
            withContext(searchDispatcher) {
                Found(
                    all = all,
                    results = searchExercises(
                        all,
                        search.query,
                        search.muscle,
                        yours,
                        StarterPlaylists.common
                    ),
                    muscles = all.map { it.muscle }.distinct().sorted(),
                    search = search
                )
            }
        }
        .onEach { found = it }

    /** The exercises already in the list. */
    private val added: Flow<Set<String>> = when (target) {
        is PickerTarget.Playlist -> playlists.playlist(target.playlistId)
            .map { page -> page?.exercises.orEmpty().map { it.exerciseId }.toSet() }

        is PickerTarget.Today -> inWorkout(target.workoutId)

        is PickerTarget.Swap -> inWorkout(target.workoutId)
    }

    private fun inWorkout(workoutId: String) = workouts.workout(workoutId)
        .map { workout -> workout?.exercises.orEmpty().map { it.exerciseId }.toSet() }

    val uiState: StateFlow<PickerUiState> =
        combine(picking, searches, added, ::toUiState)
            .stateIn(viewModelScope, SharingStarted.Lazily, PickerUiState())

    private fun toUiState(picking: Picking, found: Found, added: Set<String>) = PickerUiState(
        loading = false,
        results = found.results,
        muscles = found.muscles,
        muscle = picking.search.muscle,
        listEmpty = found.all.isEmpty(),
        // With no list, a built-in exercise's name would look free.
        canCreate = found.all.isNotEmpty(),
        loadFailed = picking.loadFailed,
        added = added,
        ticked = picking.ticked,
        askingShareFor = picking.askingShareFor,
        own = picking.own,
        askingOwnShare = picking.askingOwnShare,
        saving = picking.saving,
        saveFailed = picking.saveFailed,
        goBack = picking.added && !picking.wentBack,
        searched = found.search
    )

    fun search(query: String) {
        picking.update { it.copy(search = it.search.copy(query = query)) }
    }

    fun filter(muscle: String?) {
        picking.update { it.copy(search = it.search.copy(muscle = muscle)) }
    }

    fun toggle(id: String) {
        if (picking.value.saving || id in uiState.value.added) return
        if (id in picking.value.ticked) {
            picking.update { it.copy(ticked = it.ticked - id, shares = it.shares - id) }
            return
        }
        val exercise = found?.all?.firstOrNull { it.id == id } ?: return
        picking.update {
            if (exercise.sharePercent == null) {
                it.copy(askingShareFor = id)
            } else {
                it.ticking(id)
            }
        }
    }

    /** A swap takes one exercise, so another tick replaces it. */
    private fun Picking.ticking(id: String): Picking = if (target is PickerTarget.Swap) {
        copy(ticked = listOf(id), shares = shares.filterKeys { it == id })
    } else {
        copy(ticked = ticked + id)
    }

    /** The share question's answer, for your own exercise or the one just tapped. */
    fun answerShare(percent: Int) {
        picking.update { state ->
            val id = state.askingShareFor
            when {
                state.askingOwnShare -> state.copy(
                    own = state.own?.copy(sharePercent = percent),
                    askingOwnShare = false
                )

                id != null -> state.copy(
                    shares = state.shares + (id to percent),
                    askingShareFor = null
                ).ticking(id)

                else -> state
            }
        }
    }

    fun cancelShare() {
        picking.update {
            if (it.askingOwnShare) {
                it.copy(own = it.own?.copy(usesBodyWeight = null), askingOwnShare = false)
            } else {
                it.copy(askingShareFor = null)
            }
        }
    }

    fun add() {
        val state = picking.value
        if (state.saving || state.ticked.isEmpty()) return
        picking.update { it.copy(saving = true, saveFailed = false) }
        save(
            write = { write(state.ticked, state.shares) },
            failed = { picking.update { it.copy(saving = false, saveFailed = true) } }
        ) { saved ->
            // Stays saving once saved, so a late tap can't add again.
            picking.update {
                if (saved) it.copy(added = true) else it.copy(saving = false, saveFailed = true)
            }
        }
    }

    /** False if the list refused. A workout's writes wait their turn behind its sets. */
    private suspend fun write(ids: List<String>, shares: Map<String, Int>): Boolean =
        when (target) {
            is PickerTarget.Playlist ->
                exercises.addToPlaylist(target.playlistId, ids, shares)

            is PickerTarget.Today -> queue.submit {
                workouts.addExercises(target.workoutId, ids, shares)
            }.await().getOrThrow()

            is PickerTarget.Swap -> queue.submit {
                workouts.swapExercise(target.workoutId, target.exerciseId, ids.single(), shares)
            }.await().getOrThrow()
        }

    fun wentBack() {
        picking.update { it.copy(wentBack = true) }
    }

    fun loadList() {
        if (picking.value.loadingList) return
        picking.update { it.copy(loadingList = true, loadFailed = false) }
        viewModelScope.launch {
            try {
                exercises.loadBuiltIn()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                picking.update { it.copy(loadFailed = true) }
            } finally {
                picking.update { it.copy(loadingList = false) }
            }
        }
    }

    /** Opens the form for your own exercise, named after the search. */
    fun newExercise() {
        if (!uiState.value.canCreate) return
        picking.update { it.copy(own = OwnForm(it.search.query.trim()), saveFailed = false) }
    }

    /** Typing again clears the message. */
    fun ownName(name: String) {
        changeOwn {
            if (it.name == name) it else it.copy(name = name, problem = null, failed = false)
        }
    }

    fun ownMuscle(muscle: String) {
        changeOwn { it.copy(muscle = muscle) }
    }

    fun ownUsesBodyWeight(uses: Boolean) {
        changeOwn { it.copy(usesBodyWeight = uses, sharePercent = if (uses) null else 0) }
        picking.update { it.copy(askingOwnShare = uses && it.own != null) }
    }

    private fun changeOwn(change: (OwnForm) -> OwnForm) {
        picking.update { it.copy(own = it.own?.let(change)) }
    }

    fun closeOwn() {
        picking.update { it.copy(own = null, askingOwnShare = false) }
    }

    fun saveOwn(name: String) {
        if (picking.value.saving) return
        ownName(name)
        val form = picking.value.own ?: return
        val muscle = form.muscle ?: return
        val share = form.sharePercent ?: return
        picking.update { it.copy(saving = true) }
        save(
            write = { exercises.createOwn(name, muscle, share) },
            failed = {
                // With the form closed meanwhile, the picker says it.
                picking.update {
                    it.copy(
                        saving = false,
                        own = it.own?.copy(failed = true),
                        saveFailed = it.own == null
                    )
                }
            }
        ) { result ->
            picking.update {
                when (result) {
                    is CreateResult.Created -> it.copy(
                        saving = false,
                        own = null,
                        // A filter for another muscle would hide the new one.
                        search = it.search.copy(
                            muscle = it.search.muscle?.takeIf { shown -> shown == muscle }
                        )
                    ).ticking(result.id)

                    is CreateResult.Refused -> it.copy(
                        saving = false,
                        own = it.own?.copy(problem = result.problem)
                    )
                }
            }
        }
    }

    /** Runs [write] to its end even if the picker is left, then reports here. */
    private fun <T> save(write: suspend () -> T, failed: () -> Unit, done: (T) -> Unit) {
        val result = appScope.async {
            try {
                Result.success(write())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
        viewModelScope.launch {
            result.await().fold(onSuccess = done, onFailure = { failed() })
        }
    }
}
