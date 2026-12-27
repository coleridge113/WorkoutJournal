package com.luna.workoutjournal.ui.rotation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.luna.workoutjournal.data.PlaylistRepository
import com.luna.workoutjournal.data.inOrder
import com.luna.workoutjournal.domain.PlaylistSummary
import com.luna.workoutjournal.domain.RotationEntry
import com.luna.workoutjournal.domain.comingUp
import com.luna.workoutjournal.ui.playlists.save
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

data class PlaylistToAdd(val id: String, val name: String)

data class RotationUiState(
    /** Null while loading. */
    val rotation: List<RotationEntry>? = null,
    /** A to Z, so the buttons stay put as the rotation changes. */
    val playlists: List<PlaylistToAdd> = emptyList(),
    val comingUp: List<String> = emptyList(),
    val saveFailed: Boolean = false
)

private data class Screen(
    /** The places as dragged here, which are ahead of the saved ones. */
    val order: List<String>? = null,
    /** [order] has changed since it was last saved. */
    val moved: Boolean = false,
    val savingOrders: Int = 0,
    val saveFailed: Boolean = false
)

/** The rotation's page. Saves run on [appScope], so leaving doesn't stop them. */
class RotationViewModel(
    private val repository: PlaylistRepository,
    private val appScope: CoroutineScope
) : ViewModel() {
    private val screen = MutableStateFlow(Screen())

    /** What is saved, as of the last read. */
    private var saved: List<RotationEntry> = emptyList()

    /** Until these finish, what is saved may not say which place will be next. */
    private var markingNext = 0

    val uiState: StateFlow<RotationUiState> =
        combine(
            screen,
            repository.rotation.onEach { saved = it },
            repository.playlists,
            ::Triple
        )
            .onEach { (screen, rotation) -> dropSavedOrder(screen, rotation) }
            .combine(screen) { (_, rotation, playlists), screen ->
                toUiState(screen, rotation, playlists)
            }
            .stateIn(viewModelScope, SharingStarted.Lazily, RotationUiState())

    /** Once the saved places match, later changes to them show again. */
    private fun dropSavedOrder(current: Screen, rotation: List<RotationEntry>) {
        val order = current.order ?: return
        if (current.moved || current.savingOrders > 0) return
        if (rotation.arranged(order) == rotation) screen.update { it.copy(order = null) }
    }

    private fun List<RotationEntry>.arranged(order: List<String>?) =
        if (order == null) this else inOrder(order) { it.itemId }

    private fun toUiState(
        screen: Screen,
        rotation: List<RotationEntry>,
        playlists: List<PlaylistSummary>
    ): RotationUiState {
        val shown = rotation.arranged(screen.order)
        return RotationUiState(
            rotation = shown,
            playlists = playlists
                .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
                .map { PlaylistToAdd(it.id, it.name) },
            comingUp = comingUp(shown),
            saveFailed = screen.saveFailed
        )
    }

    /** The place ids in the order the page shows them. */
    private fun shownIds() = saved.arranged(screen.value.order).map { it.itemId }

    /** Moves [fromId] to where [toId] is, on the page only until [saveOrder]. */
    fun movePlace(fromId: String, toId: String) {
        val ids = shownIds().toMutableList()
        val from = ids.indexOf(fromId)
        val to = ids.indexOf(toId)
        if (from < 0 || to < 0 || from == to) return
        ids.add(to, ids.removeAt(from))
        screen.update { it.copy(order = ids, moved = true, saveFailed = false) }
    }

    fun saveOrder() {
        val order = screen.value.order
        if (order == null || !screen.value.moved) return
        screen.update { it.copy(moved = false, savingOrders = it.savingOrders + 1) }
        save(
            appScope,
            write = { repository.reorderRotation(order) },
            failed = {
                screen.update {
                    val left = it.savingOrders - 1
                    // A newer order still being saved, or dragged, will put it right.
                    if (left > 0 || it.moved) {
                        it.copy(savingOrders = left)
                    } else {
                        it.copy(savingOrders = left, order = null, saveFailed = true)
                    }
                }
            },
            done = { screen.update { it.copy(savingOrders = it.savingOrders - 1) } }
        )
    }

    /** One place up or down, saved at once. */
    fun move(itemId: String, up: Boolean) {
        val ids = shownIds()
        val from = ids.indexOf(itemId)
        if (from < 0) return
        val other = ids.getOrNull(if (up) from - 1 else from + 1) ?: return
        movePlace(itemId, other)
        saveOrder()
    }

    fun remove(itemId: String) = change { repository.removeFromRotation(itemId) }

    fun add(playlistId: String) = change { repository.addToRotation(playlistId) }

    fun makeNext(itemId: String) {
        if (markingNext == 0 && saved.any { it.itemId == itemId && it.isNext }) return
        markingNext++
        change(finished = { markingNext-- }) { repository.makeNext(itemId) }
    }

    /** A change that shows once the database reports it. */
    private fun change(finished: () -> Unit = {}, write: suspend () -> Unit) {
        screen.update { it.copy(saveFailed = false) }
        save(
            appScope,
            write = write,
            failed = {
                finished()
                screen.update { it.copy(saveFailed = true) }
            },
            done = { finished() }
        )
    }
}
