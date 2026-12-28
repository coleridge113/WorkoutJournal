package com.luna.workoutjournal.ui.rotation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.luna.workoutjournal.data.PlaylistRepository
import com.luna.workoutjournal.domain.PlaylistSummary
import com.luna.workoutjournal.domain.RotationEntry
import com.luna.workoutjournal.domain.comingUp
import com.luna.workoutjournal.ui.DragOrder
import com.luna.workoutjournal.ui.neighbour
import com.luna.workoutjournal.ui.save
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
    /** The place ids as dragged here. */
    val drag: DragOrder = DragOrder(),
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
        if (current.drag.caughtUp(rotation) { it.itemId }) {
            screen.update { it.copy(drag = it.drag.dropped()) }
        }
    }

    private fun toUiState(
        screen: Screen,
        rotation: List<RotationEntry>,
        playlists: List<PlaylistSummary>
    ): RotationUiState {
        val shown = screen.drag.arrange(rotation) { it.itemId }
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
    private fun shownIds() = screen.value.drag.arrange(saved) { it.itemId }.map { it.itemId }

    /** Moves [fromId] to where [toId] is, on the page only until [saveOrder]. */
    fun movePlace(fromId: String, toId: String) {
        val drag = screen.value.drag.move(shownIds(), fromId, toId) ?: return
        screen.update { it.copy(drag = drag, saveFailed = false) }
    }

    fun saveOrder() {
        val order = screen.value.drag.unsaved ?: return
        screen.update { it.copy(drag = it.drag.saveStarted()) }
        save(
            appScope,
            write = { repository.reorderRotation(order) },
            failed = {
                screen.update {
                    if (it.drag.hasNewer) {
                        it.copy(drag = it.drag.saveEnded())
                    } else {
                        it.copy(drag = it.drag.saveEnded().dropped(), saveFailed = true)
                    }
                }
            },
            done = { screen.update { it.copy(drag = it.drag.saveEnded()) } }
        )
    }

    /** One place up or down, saved at once. */
    fun move(itemId: String, up: Boolean) {
        val other = shownIds().neighbour(itemId, up) ?: return
        movePlace(itemId, other)
        saveOrder()
    }

    fun remove(itemId: String) = change { repository.removeFromRotation(itemId) }

    fun add(playlistId: String) = change { repository.addToRotation(playlistId) }

    // Saved even if it looks next already: what is saved may trail the last tap.
    fun makeNext(itemId: String) = change { repository.makeNext(itemId) }

    /** A change that shows once the database reports it. */
    private fun change(write: suspend () -> Unit) {
        screen.update { it.copy(saveFailed = false) }
        save(
            appScope,
            write = write,
            failed = { screen.update { it.copy(saveFailed = true) } },
            done = {}
        )
    }
}
