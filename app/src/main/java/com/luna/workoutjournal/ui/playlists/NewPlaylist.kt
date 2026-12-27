package com.luna.workoutjournal.ui.playlists

import com.luna.workoutjournal.data.CreateResult
import com.luna.workoutjournal.data.PlaylistRepository
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class NewPlaylistState(
    val nameForm: NameForm? = null,
    val askingAboutStarters: Boolean = false,
    val startersFailed: Boolean = false,
    val saving: Boolean = false,
    /** A new playlist the screen should open, then call [NewPlaylist.playlistOpened]. */
    val openPlaylistId: String? = null,
    /** Set once the starters are made; then [NewPlaylist.playlistsTabShown]. */
    val showPlaylistsTab: Boolean = false
)

/**
 * Making playlists, for every screen that can. A ViewModel holds one, with its
 * own scope, and puts [state] in what it shows.
 */
class NewPlaylist(private val repository: PlaylistRepository, private val scope: CoroutineScope) {
    private val current = MutableStateFlow(NewPlaylistState())
    val state: StateFlow<NewPlaylistState> = current

    fun askName() {
        current.update { if (it.saving) it else it.copy(nameForm = NameForm()) }
    }

    fun nameChanged(name: String) {
        current.update { it.copy(nameForm = it.nameForm.typed(name)) }
    }

    fun closeName() {
        current.update { if (it.saving) it else it.copy(nameForm = null) }
    }

    fun create(name: String) {
        if (current.value.saving) return
        current.update { it.copy(saving = true, nameForm = NameForm(name)) }
        scope.launch {
            try {
                when (val result = repository.create(name)) {
                    is CreateResult.Created ->
                        current.update { it.copy(nameForm = null, openPlaylistId = result.id) }

                    is CreateResult.Refused ->
                        current.update { it.copy(nameForm = NameForm(name, result.problem)) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                current.update { it.copy(nameForm = NameForm(name, failed = true)) }
            } finally {
                current.update { it.copy(saving = false) }
            }
        }
    }

    fun playlistOpened() {
        current.update { it.copy(openPlaylistId = null) }
    }

    fun askAboutStarters() {
        current.update {
            if (it.saving) it else it.copy(askingAboutStarters = true, startersFailed = false)
        }
    }

    fun dismissStarters() {
        current.update { it.copy(askingAboutStarters = false) }
    }

    fun createStarters(filled: Boolean) {
        if (current.value.saving) return
        current.update { it.copy(saving = true, askingAboutStarters = false) }
        scope.launch {
            try {
                if (repository.createStarters(filled)) {
                    current.update { it.copy(showPlaylistsTab = true) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                current.update { it.copy(startersFailed = true) }
            } finally {
                current.update { it.copy(saving = false) }
            }
        }
    }

    fun playlistsTabShown() {
        current.update { it.copy(showPlaylistsTab = false) }
    }
}
