package com.luna.workoutjournal.ui.playlists

import com.luna.workoutjournal.data.CreateResult
import com.luna.workoutjournal.data.PlaylistRepository
import com.luna.workoutjournal.ui.attempt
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

    fun create(name: String) = write(
        starting = { it.copy(nameForm = NameForm(name)) },
        failed = { it.copy(nameForm = NameForm(name, failed = true)) }
    ) {
        when (val result = repository.create(name)) {
            is CreateResult.Created ->
                current.update { it.copy(nameForm = null, openPlaylistId = result.id) }

            is CreateResult.Refused ->
                current.update { it.copy(nameForm = NameForm(name, result.problem)) }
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

    fun createStarters(filled: Boolean) = write(
        starting = { it.copy(askingAboutStarters = false) },
        failed = { it.copy(startersFailed = true) }
    ) {
        if (repository.createStarters(filled)) {
            current.update { it.copy(showPlaylistsTab = true) }
        }
    }

    fun playlistsTabShown() {
        current.update { it.copy(showPlaylistsTab = false) }
    }

    /** One save at a time; [NewPlaylistState.saving] is set until it ends. */
    private fun write(
        starting: (NewPlaylistState) -> NewPlaylistState,
        failed: (NewPlaylistState) -> NewPlaylistState,
        save: suspend () -> Unit
    ) {
        if (current.value.saving) return
        current.update { starting(it).copy(saving = true) }
        scope.launch {
            try {
                attempt(save).onFailure { current.update(failed) }
            } finally {
                current.update { it.copy(saving = false) }
            }
        }
    }
}
