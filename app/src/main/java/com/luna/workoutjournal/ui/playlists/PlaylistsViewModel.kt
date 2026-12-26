package com.luna.workoutjournal.ui.playlists

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.luna.workoutjournal.data.CreateResult
import com.luna.workoutjournal.data.PlaylistRepository
import com.luna.workoutjournal.data.PlaylistSummary
import com.luna.workoutjournal.data.RotationEntry
import com.luna.workoutjournal.domain.NameCheck
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface PlaylistsContent {
    data object Loading : PlaylistsContent

    data object None : PlaylistsContent

    data class Playlists(val playlists: List<PlaylistSummary>, val rotation: List<RotationEntry>) :
        PlaylistsContent
}

data class NameForm(
    val name: String = "",
    val problem: NameCheck? = null,
    val failed: Boolean = false
)

data class PlaylistsUiState(
    val content: PlaylistsContent = PlaylistsContent.Loading,
    val nameForm: NameForm? = null,
    val askingAboutStarters: Boolean = false,
    val startersFailed: Boolean = false,
    val saving: Boolean = false,
    val openPlaylistId: String? = null,
    val showPlaylistsTab: Boolean = false
)

/** Both the Home and the Playlists tab use this, each with its own. */
class PlaylistsViewModel(private val repository: PlaylistRepository) : ViewModel() {
    /** What this screen is doing, beside what is saved. */
    private val screen = MutableStateFlow(PlaylistsUiState())

    private val content =
        combine(repository.playlists, repository.rotation) { playlists, rotation ->
            if (playlists.isEmpty()) {
                PlaylistsContent.None
            } else {
                PlaylistsContent.Playlists(playlists, rotation)
            }
        }

    // Kept running while off screen: an old "no playlists" must not show on the way back.
    val uiState: StateFlow<PlaylistsUiState> =
        combine(screen, content) { state, content -> state.copy(content = content) }
            .stateIn(viewModelScope, SharingStarted.Lazily, PlaylistsUiState())

    fun askName() {
        screen.update { if (it.saving) it else it.copy(nameForm = NameForm()) }
    }

    /** Typing again clears the message. */
    fun nameChanged(name: String) {
        screen.update {
            if (it.nameForm == null || it.nameForm.name == name) {
                it
            } else {
                it.copy(nameForm = NameForm(name))
            }
        }
    }

    fun closeName() {
        screen.update { if (it.saving) it else it.copy(nameForm = null) }
    }

    fun create(name: String) {
        if (screen.value.saving) return
        screen.update { it.copy(saving = true, nameForm = NameForm(name)) }
        viewModelScope.launch {
            try {
                when (val result = repository.create(name)) {
                    is CreateResult.Created ->
                        screen.update { it.copy(nameForm = null, openPlaylistId = result.id) }

                    is CreateResult.Refused ->
                        screen.update { it.copy(nameForm = NameForm(name, result.problem)) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                screen.update { it.copy(nameForm = NameForm(name, failed = true)) }
            } finally {
                screen.update { it.copy(saving = false) }
            }
        }
    }

    fun playlistOpened() {
        screen.update { it.copy(openPlaylistId = null) }
    }

    fun askAboutStarters() {
        screen.update {
            if (it.saving) it else it.copy(askingAboutStarters = true, startersFailed = false)
        }
    }

    fun dismissStarters() {
        screen.update { it.copy(askingAboutStarters = false) }
    }

    fun createStarters(filled: Boolean) {
        if (screen.value.saving) return
        screen.update { it.copy(saving = true, askingAboutStarters = false) }
        viewModelScope.launch {
            try {
                if (repository.createStarters(filled)) {
                    screen.update { it.copy(showPlaylistsTab = true) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                screen.update { it.copy(startersFailed = true) }
            } finally {
                screen.update { it.copy(saving = false) }
            }
        }
    }

    fun playlistsTabShown() {
        screen.update { it.copy(showPlaylistsTab = false) }
    }
}
