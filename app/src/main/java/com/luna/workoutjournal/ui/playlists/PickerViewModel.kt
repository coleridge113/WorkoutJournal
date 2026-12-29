package com.luna.workoutjournal.ui.playlists

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.luna.workoutjournal.data.CreateResult
import com.luna.workoutjournal.data.ExerciseRepository
import com.luna.workoutjournal.data.PlaylistRepository
import com.luna.workoutjournal.data.ResultRepository
import com.luna.workoutjournal.data.WorkoutRepository
import com.luna.workoutjournal.domain.Exercise
import com.luna.workoutjournal.domain.Movement
import com.luna.workoutjournal.domain.NameCheck
import com.luna.workoutjournal.domain.StarterPlaylists
import com.luna.workoutjournal.domain.movementOf
import com.luna.workoutjournal.domain.swapList
import com.luna.workoutjournal.ui.attempt
import com.luna.workoutjournal.ui.navigation.PickerTarget
import com.luna.workoutjournal.ui.past.PickedExercises
import com.luna.workoutjournal.ui.past.Picks
import com.luna.workoutjournal.ui.save
import com.luna.workoutjournal.ui.workout.WorkoutQueue
import java.time.LocalDate
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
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
    val failed: Boolean = false,
    /** The id of the exercise being edited; null creates one. */
    val editing: String? = null,
    /** An edit's body weight answer from before its share question. */
    val before: Pair<Boolean?, Int?>? = null
) {
    /** Body weight is used, but not yet how much of it. */
    val askingShare: Boolean get() = usesBodyWeight == true && sharePercent == null
}

/** Asked before your own exercise is deleted; [playlists] hold it. */
data class DeleteQuestion(val id: String, val name: String, val playlists: List<String>)

data class PickerUiState(
    val loading: Boolean = true,
    val results: List<Exercise> = emptyList(),
    /** The muscles filtered on; empty shows every muscle. */
    val muscles: Set<String> = emptySet(),
    /** By the id of the row each one goes above. */
    val headings: Map<String, PickerHeading> = emptyMap(),
    val listEmpty: Boolean = false,
    val loadFailed: Boolean = false,
    val added: Set<String> = emptySet(),
    val ticked: List<String> = emptyList(),
    val askingShareFor: String? = null,
    val own: OwnForm? = null,
    /** Whether your own exercises can be edited and deleted here. */
    val canChangeOwn: Boolean = false,
    val deleting: DeleteQuestion? = null,
    /** A delete is being saved. */
    val removing: Boolean = false,
    /** The playlists couldn't be read, so nothing was asked. */
    val askFailed: Boolean = false,
    val saving: Boolean = false,
    val saveFailed: Boolean = false,
    val goBack: Boolean = false,
    /** What [results] were searched for, which can be behind what is typed. */
    val searched: Search = Search()
) {
    /** With no list, a built-in exercise's name would look free. */
    val canCreate: Boolean get() = !loading && !listEmpty

    val askingOwnShare: Boolean get() = own?.askingShare == true
}

/** [muscles] is null until one is tapped, which leaves the picker's own choice. */
data class Search(val query: String = "", val muscles: Set<String>? = null)

/** What a swap's list is divided by. */
sealed interface PickerHeading {
    /** The movement's exercises from the other muscles of a chosen one's group. */
    data class Others(val movement: Movement) : PickerHeading

    /** The rest; [muscle] is the one chosen, or null with none or several. */
    data class Rest(val muscle: String?) : PickerHeading
}

/** One search's answer, with the whole list it came from. */
private data class Found(
    val all: List<Exercise>,
    val results: List<Exercise>,
    val muscles: Set<String>,
    val headings: Map<String, PickerHeading>,
    val search: Search,
    /** The swapped exercise's, if it has one. */
    val movement: Movement?
)

private data class Picking(
    val search: Search = Search(),
    /** In the order ticked. */
    val ticked: List<String> = emptyList(),
    /** Answers to the share question, for ticked exercises only. */
    val shares: Map<String, Int> = emptyMap(),
    val askingShareFor: String? = null,
    val own: OwnForm? = null,
    val deleting: DeleteQuestion? = null,
    val removing: Boolean = false,
    val askFailed: Boolean = false,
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
    private val results: ResultRepository,
    private val picked: PickedExercises,
    private val searchDispatcher: CoroutineDispatcher = Dispatchers.Default
) : ViewModel() {
    private val picking = MutableStateFlow(Picking())

    /** The last answer shown. */
    private var found: Found? = null

    /** The exercise being swapped out, which the list starts from. */
    private val swapped: Flow<Exercise?> = flow {
        emit(
            (target as? PickerTarget.Swap)?.let { swap ->
                // It may have been deleted and still be in today's list.
                exercises.exercise(swap.exerciseId)
            }
        )
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val searches = combine(
        exercises.exercises,
        // Read once, so rows don't move while the picker is open.
        flow { emit(exercises.usedIds.first()) },
        picking.map { it.search }.distinctUntilChanged(),
        swapped
    ) { all, yours, search, swapped -> { found(all, yours, search, swapped) } }
        .mapLatest { find -> withContext(searchDispatcher) { find() } }
        .onEach { new ->
            val before = found?.all.orEmpty().map { it.id }.toSet()
            val gone = before - new.all.map { it.id }.toSet()
            found = new
            if (gone.isNotEmpty()) picking.update { it.without(gone) }
        }

    private fun found(
        all: List<Exercise>,
        yours: Set<String>,
        search: Search,
        swapped: Exercise?
    ): Found {
        val muscles = search.muscles ?: setOfNotNull(swapped?.muscle)
        val movement = swapped?.let { movementOf(it.name) }
        val list =
            swapList(all, search.query, muscles, yours, StarterPlaylists.common, movement)
        val headings = buildMap {
            val others = list.others.firstOrNull()
            others?.let { put(it.id, PickerHeading.Others(checkNotNull(movement))) }
            // The rest is set apart from the others, or from a chosen muscle's movement.
            if (others != null || (muscles.isNotEmpty() && list.same.isNotEmpty())) {
                list.rest.firstOrNull()
                    ?.let { put(it.id, PickerHeading.Rest(muscles.singleOrNull())) }
            }
        }
        val results = list.same + list.others + list.rest
        return Found(all, results, muscles, headings, search, movement)
    }

    /** The exercises already in the list. */
    private val added: Flow<Set<String>> = when (target) {
        is PickerTarget.Playlist -> playlists.playlist(target.playlistId)
            .map { page -> page?.exercises.orEmpty().map { it.exerciseId }.toSet() }

        is PickerTarget.Today -> workouts.exerciseIds(target.workoutId)

        is PickerTarget.Swap -> workouts.exerciseIds(target.workoutId)

        is PickerTarget.Past -> flowOf(target.added)
    }

    val uiState: StateFlow<PickerUiState> =
        combine(picking, searches, added, ::toUiState)
            .stateIn(viewModelScope, SharingStarted.Lazily, PickerUiState())

    private fun toUiState(picking: Picking, found: Found, added: Set<String>) = PickerUiState(
        loading = false,
        results = found.results,
        muscles = picking.search.muscles ?: found.muscles,
        headings = found.headings,
        listEmpty = found.all.isEmpty(),
        loadFailed = picking.loadFailed,
        added = added,
        ticked = picking.ticked,
        askingShareFor = picking.askingShareFor,
        own = picking.own,
        // A past workout's draft holds its own copy of an exercise.
        canChangeOwn = target !is PickerTarget.Past,
        deleting = picking.deleting,
        removing = picking.removing,
        askFailed = picking.askFailed,
        saving = picking.saving,
        saveFailed = picking.saveFailed,
        goBack = picking.added && !picking.wentBack,
        searched = found.search
    )

    fun search(query: String) {
        picking.update { it.copy(search = it.search.copy(query = query)) }
    }

    fun toggleMuscle(muscle: String) {
        // Read here, not from [uiState], which may not have the last tap yet.
        picking.update {
            val now = shownMuscles(it)
            it.filtering(if (muscle in now) now - muscle else now + muscle)
        }
    }

    fun clearMuscles() {
        picking.update { it.filtering(emptySet()) }
    }

    /** The muscles tapped, or the picker's own choice before any was. */
    private fun shownMuscles(picking: Picking): Set<String> =
        picking.search.muscles ?: found?.muscles.orEmpty()

    private fun Picking.filtering(muscles: Set<String>) =
        copy(search = search.copy(muscles = muscles))

    /** Whether the list filtered on [muscles] has [exercise], a swap's others included. */
    private fun listed(exercise: Exercise, muscles: Set<String>): Boolean {
        val list = swapList(
            listOf(exercise),
            "",
            muscles,
            emptySet(),
            emptySet(),
            found?.movement
        )
        return (list.same + list.others + list.rest).isNotEmpty()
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
                state.own?.askingShare == true ->
                    state.copy(own = state.own.copy(sharePercent = percent))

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
            if (it.own?.askingShare == true) {
                val (uses, percent) = it.own.before ?: (null to null)
                it.copy(own = it.own.copy(usesBodyWeight = uses, sharePercent = percent))
            } else {
                it.copy(askingShareFor = null)
            }
        }
    }

    fun add() {
        val state = picking.value
        if (state.saving || state.removing || state.ticked.isEmpty()) return
        picking.update { it.copy(saving = true, saveFailed = false, askFailed = false) }
        save(
            appScope,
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
                playlists.addExercises(target.playlistId, ids, shares)

            is PickerTarget.Today -> queue.submit {
                workouts.addExercises(target.workoutId, ids, shares)
            }.await().getOrThrow()

            is PickerTarget.Swap -> queue.submit {
                workouts.swapExercise(target.workoutId, target.exerciseId, ids.single(), shares)
            }.await().getOrThrow()

            // Nothing is saved: the page that asked takes them and their shares.
            is PickerTarget.Past -> {
                val day = LocalDate.ofEpochDay(target.epochDay)
                picked.put(target.workoutId, Picks(results.lastSets(ids, day), shares))
                true
            }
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
        picking.update {
            val form = OwnForm(it.search.query.trim())
            it.copy(own = form, saveFailed = false, askFailed = false)
        }
    }

    /** Opens the form filled in with your own exercise. */
    fun editOwn(id: String) {
        if (!uiState.value.canChangeOwn || picking.value.saving) return
        val exercise = found?.all?.firstOrNull { it.id == id && it.isCustom } ?: return
        val share = exercise.sharePercent
        val form = OwnForm(
            name = exercise.name,
            muscle = exercise.muscle,
            usesBodyWeight = share?.let { it > 0 },
            sharePercent = share,
            editing = id
        )
        picking.update { it.copy(own = form, saveFailed = false, askFailed = false) }
    }

    /** Asks with the names of the playlists it would leave. */
    fun askDelete(id: String) {
        if (!uiState.value.canChangeOwn || picking.value.saving) return
        val exercise = found?.all?.firstOrNull { it.id == id && it.isCustom } ?: return
        picking.update { it.copy(askFailed = false, saveFailed = false) }
        viewModelScope.launch {
            attempt { exercises.playlistsWith(id) }.fold(
                onSuccess = { names ->
                    val question = DeleteQuestion(id, exercise.name, names)
                    picking.update { it.copy(deleting = question) }
                },
                onFailure = { picking.update { it.copy(askFailed = true) } }
            )
        }
    }

    fun cancelDelete() {
        picking.update { it.copy(deleting = null) }
    }

    fun delete() {
        val id = picking.value.deleting?.id ?: return
        picking.update { it.copy(deleting = null, removing = true) }
        save(
            appScope,
            write = { exercises.deleteOwn(id) },
            failed = { picking.update { it.copy(removing = false, saveFailed = true) } }
        ) {
            picking.update { it.without(setOf(id)).copy(removing = false) }
        }
    }

    /** With no trace of [ids], which are no longer in the list. */
    private fun Picking.without(ids: Set<String>) = copy(
        ticked = ticked - ids,
        shares = shares - ids,
        askingShareFor = askingShareFor?.takeIf { it !in ids },
        deleting = deleting?.takeIf { it.id !in ids }
    )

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
        changeOwn {
            it.copy(
                usesBodyWeight = uses,
                sharePercent = if (uses) null else 0,
                before = (it.usesBodyWeight to it.sharePercent).takeIf { _ -> it.editing != null }
            )
        }
    }

    private fun changeOwn(change: (OwnForm) -> OwnForm) {
        picking.update { it.copy(own = it.own?.let(change)) }
    }

    fun closeOwn() {
        picking.update { it.copy(own = null) }
    }

    fun saveOwn(name: String) {
        if (picking.value.saving) return
        ownName(name)
        val form = picking.value.own ?: return
        val muscle = form.muscle ?: return
        val share = form.sharePercent ?: return
        val editing = form.editing
        val before = found?.all?.firstOrNull { it.id == editing }
        picking.update { it.copy(saving = true) }
        save(
            appScope,
            write = {
                if (editing == null) {
                    exercises.createOwn(name, muscle, share)
                } else {
                    edit(editing, name, muscle, share)
                }
            },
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
            val shownMuscles = shownMuscles(picking.value)
            picking.update {
                when (result) {
                    // Deleted meanwhile, so there is nothing left to edit.
                    null -> it.copy(saving = false, own = null)

                    is CreateResult.Created -> {
                        val closed = it.copy(saving = false, own = null)
                        // A filter that would leave it out is cleared.
                        // A swap lists by the name's movement too.
                        val shown = if (muscle == before?.muscle && name == before.name) {
                            closed
                        } else {
                            val new = Exercise(result.id, name, muscle, share, isCustom = true)
                            val kept = shownMuscles.takeIf { listed(new, it) }.orEmpty()
                            closed.filtering(kept)
                        }
                        if (editing == null) shown.ticking(result.id) else shown
                    }

                    is CreateResult.Refused -> it.copy(
                        saving = false,
                        own = it.own?.copy(problem = result.problem)
                    )
                }
            }
        }
    }

    /** An edit answered as a creation is; null if the exercise is gone. */
    private suspend fun edit(id: String, name: String, muscle: String, share: Int): CreateResult? =
        when (val check = exercises.editOwn(id, name, muscle, share)) {
            null -> null
            is NameCheck.Ok -> CreateResult.Created(id)
            else -> CreateResult.Refused(check)
        }
}
