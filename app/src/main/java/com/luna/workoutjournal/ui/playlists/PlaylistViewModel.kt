package com.luna.workoutjournal.ui.playlists

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.luna.workoutjournal.data.ExerciseRepository
import com.luna.workoutjournal.data.PlaylistDetail
import com.luna.workoutjournal.data.PlaylistEntry
import com.luna.workoutjournal.data.PlaylistRepository
import com.luna.workoutjournal.data.ResultRepository
import com.luna.workoutjournal.data.SettingsRepository
import com.luna.workoutjournal.data.WorkoutRepository
import com.luna.workoutjournal.domain.DEFAULT_REST_SECONDS
import com.luna.workoutjournal.domain.EXERCISE_NOTE_LENGTH
import com.luna.workoutjournal.domain.NameCheck
import com.luna.workoutjournal.domain.Plan
import com.luna.workoutjournal.domain.PlaylistRecord
import com.luna.workoutjournal.domain.WeightUnit
import com.luna.workoutjournal.ui.DragOrder
import com.luna.workoutjournal.ui.NoteEditing
import com.luna.workoutjournal.ui.NoteForm
import com.luna.workoutjournal.ui.neighbour
import com.luna.workoutjournal.ui.save
import com.luna.workoutjournal.ui.workout.RestTimer
import com.luna.workoutjournal.ui.workout.StartState
import com.luna.workoutjournal.ui.workout.StartWorkout
import com.luna.workoutjournal.ui.workout.WorkoutQueue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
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
    /** Set while the panel's exercise has its note written. */
    val note: NoteForm? = null,
    val nameForm: NameForm? = null,
    val saving: Boolean = false,
    val askingToDelete: Boolean = false,
    /** The delete was refused for an unfinished workout. */
    val deleteRefused: Boolean = false,
    val saveFailed: Boolean = false,
    val start: StartState = StartState(),
    /** Null with no finished workout of this playlist. */
    val record: PlaylistRecord? = null,
    /** For an exercise that plans no rest of its own. */
    val defaultRestSeconds: Int = DEFAULT_REST_SECONDS
)

/** A number being typed. [text] is null until the field reports it. */
private data class Typing(val field: PlanField, val unit: WeightUnit, val text: String? = null)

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
    val deleteRefused: Boolean = false,
    val saveFailed: Boolean = false,
    /** The exercise ids as dragged here. */
    val drag: DragOrder = DragOrder(),
    val wentBack: Boolean = false
)

/**
 * One playlist's page. Saves run on [appScope], so leaving doesn't stop them.
 */
class PlaylistViewModel(
    private val playlistId: String,
    private val playlists: PlaylistRepository,
    settings: SettingsRepository,
    private val exercises: ExerciseRepository,
    private val planSaver: PlanSaver,
    private val appScope: CoroutineScope,
    workouts: WorkoutRepository,
    queue: WorkoutQueue,
    rest: RestTimer,
    results: ResultRepository
) : ViewModel() {
    val starter = StartWorkout(workouts, queue, rest, viewModelScope)

    private val screen = MutableStateFlow(Screen())
    private val notes = NoteEditing(viewModelScope, queue, exercises::setNote)

    /** What is saved, as of the last read. */
    private var saved: PlaylistDetail? = null
    private var defaultRest = DEFAULT_REST_SECONDS

    /** The page never waits for its results, or fails with them. */
    private val record =
        results.record(playlistId)
            .catch { emit(null) }
            .onStart { emit(null) }

    val uiState: StateFlow<PlaylistUiState> =
        combine(
            screen,
            playlists.playlist(playlistId).onEach { saved = it },
            starter.state,
            record,
            settings.settings.map { it.defaultRestSeconds }.onEach { defaultRest = it }
        ) { screen, playlist, start, record, rest ->
            dropSavedOrder(screen, playlist)
            toUiState(screen, playlist)
                .copy(start = start, record = record, defaultRestSeconds = rest)
        }
            .combine(notes.state) { state, note -> state.copy(note = note) }
            .stateIn(viewModelScope, SharingStarted.Lazily, PlaylistUiState())

    /** Once the saved exercises match, later changes to them show again. */
    private fun dropSavedOrder(current: Screen, playlist: PlaylistDetail?) {
        val exercises = playlist?.exercises ?: return
        if (current.drag.caughtUp(exercises) { it.exerciseId }) {
            screen.update { it.copy(drag = it.drag.dropped()) }
        }
    }

    private fun PlaylistDetail.arranged(drag: DragOrder) =
        copy(exercises = drag.arrange(exercises) { it.exerciseId })

    private fun toUiState(screen: Screen, playlist: PlaylistDetail?) = PlaylistUiState(
        playlist = playlist?.arranged(screen.drag),
        // This only runs once the playlist has been read, so null means deleted.
        goBack = playlist == null && !screen.wentBack,
        panel = playlist?.exercises?.firstOrNull { it.exerciseId == screen.openId }
            ?.let { it.copy(plan = screen.drafts[it.exerciseId] ?: it.plan) },
        askingToRemove = screen.askingToRemove,
        askingShare = screen.askingShare,
        nameForm = screen.nameForm,
        saving = screen.saving,
        askingToDelete = screen.askingToDelete,
        deleteRefused = screen.deleteRefused,
        saveFailed = screen.saveFailed
    )

    fun start() {
        val name = saved?.name ?: return
        screen.update { it.copy(saveFailed = false) }
        starter.start(playlistId, name)
    }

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

    fun lighter(unit: WeightUnit) = step { it.lighter(unit) }

    fun heavier(unit: WeightUnit) = step { it.heavier(unit) }

    fun shorterRest() = step { it.shorterRest(defaultRest) }

    fun longerRest() = step { it.longerRest(defaultRest) }

    /** [unit] is the one the box shows, so what is typed in it is read in it. */
    fun startTyping(field: PlanField, unit: WeightUnit) {
        screen.update { it.copy(typing = Typing(field, unit)) }
    }

    fun typed(text: String) {
        screen.update { state -> state.copy(typing = state.typing?.copy(text = text)) }
    }

    fun commitTyped() {
        val typing = screen.value.typing ?: return
        screen.update { it.copy(typing = null) }
        val text = typing.text ?: return
        change { typedPlan(it, typing.field, text, typing.unit) }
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

    /** The ids in the order the page shows them. */
    private fun shownIds(): List<String> =
        saved?.arranged(screen.value.drag)?.exercises?.map { it.exerciseId }.orEmpty()

    /** Moves [fromId] to where [toId] is, on the page only until [saveOrder]. */
    fun moveExercise(fromId: String, toId: String) {
        val drag = screen.value.drag.move(shownIds(), fromId, toId) ?: return
        screen.update { it.copy(drag = drag, saveFailed = false) }
    }

    fun saveOrder() {
        val order = screen.value.drag.unsaved ?: return
        screen.update { it.copy(drag = it.drag.saveStarted()) }
        save(
            write = { playlists.reorder(playlistId, order) },
            failed = {
                screen.update {
                    if (it.drag.hasNewer) {
                        it.copy(drag = it.drag.saveEnded())
                    } else {
                        it.copy(drag = it.drag.saveEnded().dropped(), saveFailed = true)
                    }
                }
            }
        ) {
            screen.update { it.copy(drag = it.drag.saveEnded()) }
        }
    }

    /** One place up or down, saved at once. */
    fun move(exerciseId: String, up: Boolean) {
        val other = shownIds().neighbour(exerciseId, up) ?: return
        moveExercise(exerciseId, other)
        saveOrder()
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

    fun editNote() {
        commitTyped()
        val id = screen.value.openId ?: return
        val entry = saved?.exercises?.firstOrNull { it.exerciseId == id } ?: return
        notes.open(id, entry.name, EXERCISE_NOTE_LENGTH, entry.note)
    }

    fun typedNote(text: String) = notes.typed(text)

    fun closeNote() = notes.close()

    fun saveNote() = notes.save()

    fun askRename() {
        val name = saved?.name ?: return
        screen.update { it.copy(nameForm = NameForm(name), saveFailed = false) }
    }

    fun nameChanged(name: String) {
        screen.update { it.copy(nameForm = it.nameForm.typed(name)) }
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
        save({ playlists.delete(playlistId) }) { deleted ->
            if (!deleted) screen.update { it.copy(deleteRefused = true) }
        }
    }

    fun closeDeleteRefused() {
        screen.update { it.copy(deleteRefused = false) }
    }

    /** A save that outlives the page; by default a failure is shown on it. */
    private fun <T> save(
        write: suspend () -> T,
        failed: () -> Unit = { screen.update { it.copy(saveFailed = true) } },
        done: (T) -> Unit = {}
    ) = save(appScope, write, failed, done)
}
