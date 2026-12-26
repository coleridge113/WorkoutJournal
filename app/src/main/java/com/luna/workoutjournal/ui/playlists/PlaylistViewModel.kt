package com.luna.workoutjournal.ui.playlists

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.luna.workoutjournal.data.ExerciseRepository
import com.luna.workoutjournal.data.PlaylistDetail
import com.luna.workoutjournal.data.PlaylistEntry
import com.luna.workoutjournal.data.PlaylistRepository
import com.luna.workoutjournal.domain.NameCheck
import com.luna.workoutjournal.domain.Plan
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PlaylistUiState(
    /** Null while loading, and once it is deleted. */
    val playlist: PlaylistDetail? = null,
    val goBack: Boolean = false,
    /** The exercise whose panel is open, with the plan as it is being edited. */
    val panel: PlaylistEntry? = null,
    val askingToRemove: Boolean = false,
    val askingShare: Boolean = false,
    val nameForm: NameForm? = null,
    val saving: Boolean = false,
    val askingToDelete: Boolean = false,
    val saveFailed: Boolean = false
)

/** A number being typed. [text] is null until the field reports it. */
private data class Typing(val field: PlanField, val text: String? = null)

private data class Screen(
    val openId: String? = null,
    /** Plans edited here, which are ahead of the saved ones while saving. */
    val drafts: Map<String, Plan> = emptyMap(),
    val typing: Typing? = null,
    val askingToRemove: Boolean = false,
    val askingShare: Boolean = false,
    val nameForm: NameForm? = null,
    val saving: Boolean = false,
    val askingToDelete: Boolean = false,
    val saveFailed: Boolean = false,
    val wentBack: Boolean = false
)

/**
 * One playlist's page. Saves run on [appScope], so leaving doesn't stop them.
 */
class PlaylistViewModel(
    private val playlistId: String,
    private val playlists: PlaylistRepository,
    private val exercises: ExerciseRepository,
    private val planSaver: PlanSaver,
    private val appScope: CoroutineScope
) : ViewModel() {
    private val screen = MutableStateFlow(Screen())

    /** What is saved, as of the last read. */
    private var saved: PlaylistDetail? = null

    val uiState: StateFlow<PlaylistUiState> =
        combine(screen, playlists.playlist(playlistId).onEach { saved = it }, ::toUiState)
            .stateIn(viewModelScope, SharingStarted.Lazily, PlaylistUiState())

    private fun toUiState(screen: Screen, playlist: PlaylistDetail?) = PlaylistUiState(
        playlist = playlist,
        // This only runs once the playlist has been read, so null means deleted.
        goBack = playlist == null && !screen.wentBack,
        panel = playlist?.exercises?.firstOrNull { it.exerciseId == screen.openId }
            ?.let { it.copy(plan = screen.drafts[it.exerciseId] ?: it.plan) },
        askingToRemove = screen.askingToRemove,
        askingShare = screen.askingShare,
        nameForm = screen.nameForm,
        saving = screen.saving,
        askingToDelete = screen.askingToDelete,
        saveFailed = screen.saveFailed
    )

    fun wentBack() {
        screen.update { it.copy(wentBack = true) }
    }

    fun openPanel(exerciseId: String) {
        screen.update { it.copy(openId = exerciseId, typing = null, saveFailed = false) }
    }

    fun closePanel() {
        commitTyped()
        screen.update { it.copy(openId = null, askingToRemove = false, askingShare = false) }
    }

    fun fewerSets() = step { it.withSets(it.sets - 1) }

    fun moreSets() = step { it.withSets(it.sets + 1) }

    fun fewerReps() = step { plan -> plan.reps?.let { plan.withReps(it - 1) } ?: plan }

    fun moreReps() = step { it.withReps((it.reps ?: 0) + 1) }

    fun lighter() = step(Plan::lighter)

    fun heavier() = step(Plan::heavier)

    fun startTyping(field: PlanField) {
        screen.update { it.copy(typing = Typing(field)) }
    }

    fun typed(text: String) {
        screen.update { state -> state.copy(typing = state.typing?.copy(text = text)) }
    }

    fun commitTyped() {
        val typing = screen.value.typing ?: return
        screen.update { it.copy(typing = null) }
        val text = typing.text ?: return
        change { typedPlan(it, typing.field, text) }
    }

    /** A button's tap, after whatever was being typed. */
    private fun step(edit: (Plan) -> Plan) {
        commitTyped()
        change(edit)
    }

    private fun change(edit: (Plan) -> Plan) {
        val id = screen.value.openId ?: return
        val entry = saved?.exercises?.firstOrNull { it.exerciseId == id } ?: return
        val old = screen.value.drafts[id] ?: entry.plan
        val new = edit(old)
        if (new == old) return

        screen.update { it.copy(drafts = it.drafts + (id to new), saveFailed = false) }
        val done = planSaver.save(playlistId, id, new)
        viewModelScope.launch {
            if (!done.await()) {
                screen.update { it.copy(drafts = it.drafts - id, saveFailed = true) }
            }
        }
    }

    fun move(exerciseId: String, up: Boolean) {
        screen.update { it.copy(saveFailed = false) }
        save({ playlists.move(playlistId, exerciseId, up) })
    }

    fun askRemove() {
        screen.update { it.copy(askingToRemove = true) }
    }

    fun cancelRemove() {
        screen.update { it.copy(askingToRemove = false) }
    }

    fun remove() {
        val id = screen.value.openId ?: return
        screen.update { it.copy(askingToRemove = false, saveFailed = false) }
        save({ playlists.removeExercise(playlistId, id) }) {
            screen.update { it.copy(openId = null, typing = null, drafts = it.drafts - id) }
        }
    }

    fun askShare() {
        commitTyped()
        screen.update { it.copy(askingShare = true) }
    }

    fun cancelShare() {
        screen.update { it.copy(askingShare = false) }
    }

    fun setShare(percent: Int) {
        val id = screen.value.openId ?: return
        screen.update { it.copy(askingShare = false, saveFailed = false) }
        save({ exercises.setShare(id, percent) })
    }

    fun askRename() {
        val name = saved?.name ?: return
        screen.update { it.copy(nameForm = NameForm(name), saveFailed = false) }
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

    fun rename(name: String) {
        if (screen.value.saving) return
        screen.update { it.copy(saving = true, nameForm = NameForm(name)) }
        save(
            write = { playlists.rename(playlistId, name) },
            failed = {
                screen.update { it.copy(saving = false, nameForm = NameForm(name, failed = true)) }
            }
        ) { check ->
            val form = if (check is NameCheck.Ok) null else NameForm(name, check)
            screen.update { it.copy(saving = false, nameForm = form) }
        }
    }

    fun askDelete() {
        screen.update { it.copy(askingToDelete = true, saveFailed = false) }
    }

    fun cancelDelete() {
        screen.update { it.copy(askingToDelete = false) }
    }

    fun delete() {
        screen.update { it.copy(askingToDelete = false) }
        save({ playlists.delete(playlistId) })
    }

    /** Runs [write] to its end even if the page is left, then reports here. */
    private fun <T> save(
        write: suspend () -> T,
        failed: () -> Unit = { screen.update { it.copy(saveFailed = true) } },
        done: (T) -> Unit = {}
    ) {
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
