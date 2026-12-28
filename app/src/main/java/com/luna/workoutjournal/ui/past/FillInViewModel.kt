package com.luna.workoutjournal.ui.past

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.luna.workoutjournal.data.PastWorkoutRepository
import com.luna.workoutjournal.data.ResultRepository
import com.luna.workoutjournal.domain.BODY_WEIGHT_GRAMS
import com.luna.workoutjournal.domain.FillIn
import com.luna.workoutjournal.domain.HeatLevel
import com.luna.workoutjournal.domain.MissedExercise
import com.luna.workoutjournal.domain.MissedSet
import com.luna.workoutjournal.domain.MissedWorkout
import com.luna.workoutjournal.domain.PastDraft
import com.luna.workoutjournal.domain.SaveState
import com.luna.workoutjournal.domain.Today
import com.luna.workoutjournal.domain.WeightUnit
import com.luna.workoutjournal.domain.heavierBody
import com.luna.workoutjournal.domain.lighterBody
import com.luna.workoutjournal.domain.rateWorkout
import com.luna.workoutjournal.domain.readWeight
import com.luna.workoutjournal.ui.navigation.FillInKey
import com.luna.workoutjournal.ui.playlists.PlanField
import com.luna.workoutjournal.ui.workout.Correction
import com.luna.workoutjournal.ui.workout.WorkoutQueue
import java.time.LocalDate
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

private const val DRAFT = "draft"

data class FillInUiState(
    /** Null while loading. */
    val page: FillInPage? = null,
    /** It couldn't be read. */
    val failed: Boolean = false,
    /** Set while a set is being changed or added. */
    val panel: SetEdit? = null,
    val bodyWeightPanel: BodyWeightEdit? = null,
    /** The exercise whose share is being asked for. */
    val askingShareFor: String? = null,
    val askingLeave: Boolean = false,
    /** Saving or leaving: the page takes nothing more. */
    val saving: Boolean = false,
    val saveFailed: Boolean = false,
    /** Go to Home, then call [FillInViewModel.wentHome]. */
    val goHome: Boolean = false
)

data class FillInPage(
    val playlistName: String,
    val date: LocalDate,
    val today: LocalDate,
    /** The day the numbers are from; null if the playlist wasn't done before. */
    val lastDate: LocalDate?,
    val draft: PastDraft,
    /** What it would be rated; null with a total of 0. */
    val level: HeatLevel?
)

/** A copy of one set's numbers, which only Done puts in the draft. */
data class SetEdit(
    val exerciseId: String,
    val name: String,
    /** The set's place; null for one being added. */
    val index: Int?,
    val correction: Correction
) {
    /** A weight that was blank can stay so; one that wasn't can't be cleared. */
    val canDone: Boolean
        get() =
            correction.reps != null &&
                (correction.savedWeightGrams != null || correction.loggedWeightGrams == null)
}

data class BodyWeightEdit(
    val grams: Long?,
    /** What it was, which typing it back returns. */
    val startGrams: Long?
) {
    val canDone: Boolean get() = grams != null && grams in BODY_WEIGHT_GRAMS
}

private data class FillScreen(
    val filled: FillIn? = null,
    val draft: PastDraft? = null,
    val failed: Boolean = false,
    val panel: SetEdit? = null,
    val bodyWeightPanel: BodyWeightEdit? = null,
    val askingShareFor: String? = null,
    val askingLeave: Boolean = false,
    val saving: Boolean = false,
    val saveFailed: Boolean = false,
    val leaving: Boolean = false,
    val left: Boolean = false
) {
    /** Saving or on its way out, when nothing more is taken. */
    val closing: Boolean get() = saving || leaving
}

/**
 * The page that fills in a workout for a past day. Nothing is stored until
 * [save]; until then the draft is kept in [saved], which lasts when Android
 * closes the app in the background.
 */
class FillInViewModel(
    private val key: FillInKey,
    private val results: ResultRepository,
    private val past: PastWorkoutRepository,
    private val queue: WorkoutQueue,
    today: Today,
    private val picked: PickedExercises,
    private val saved: SavedStateHandle
) : ViewModel() {
    private val date = LocalDate.ofEpochDay(key.epochDay)

    // There from the start, so back knows of entries while the page is still loading.
    private val screen = MutableStateFlow(FillScreen(draft = savedDraft()))
    private var loading = false

    val uiState: StateFlow<FillInUiState> =
        combine(screen, today.date, ::state)
            .stateIn(viewModelScope, SharingStarted.Lazily, FillInUiState())

    init {
        load()
        viewModelScope.launch {
            // Only once there is a draft to add them to.
            combine(picked.waiting, screen) { waiting, screen ->
                key.workoutId in waiting && screen.draft != null
            }.collect { ready -> if (ready) takePicks() }
        }
    }

    private fun savedDraft(): PastDraft? =
        saved.get<String>(DRAFT)?.let { Json.decodeFromString(PastDraft.serializer(), it) }

    private fun load() {
        if (loading) return
        loading = true
        screen.update { it.copy(failed = false) }
        viewModelScope.launch {
            try {
                // Saved already, as when the app was closed right after Save.
                if (past.workout(key.workoutId).first() != null) {
                    screen.update { it.copy(leaving = true, askingLeave = false) }
                    return@launch
                }
                val filled =
                    checkNotNull(results.fillIn(key.playlistId, date, key.workoutId)) {
                        "No playlist"
                    }
                val draft =
                    savedDraft() ?: PastDraft(filled.exercises, filled.bodyWeightGrams)
                screen.update { it.copy(filled = filled, draft = draft) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                screen.update { it.copy(failed = true) }
            } finally {
                loading = false
            }
        }
    }

    fun retry() = load()

    private fun state(screen: FillScreen, today: LocalDate): FillInUiState {
        val filled = screen.filled
        val draft = screen.draft
        val page =
            if (filled == null || draft == null) {
                null
            } else {
                FillInPage(
                    playlistName = filled.playlistName,
                    date = date,
                    today = today,
                    lastDate = filled.lastDate,
                    draft = draft,
                    level =
                        draft.volumeGrams.takeIf { it > 0 }
                            ?.let { rateWorkout(it, filled.earlierVolumes).level }
                )
            }
        return FillInUiState(
            page = page,
            failed = screen.failed,
            panel = screen.panel,
            bodyWeightPanel = screen.bodyWeightPanel,
            askingShareFor = screen.askingShareFor,
            askingLeave = screen.askingLeave,
            saving = screen.closing,
            saveFailed = screen.saveFailed,
            goHome = screen.leaving && !screen.left
        )
    }

    /** The draft, unless there is none or the page is closing, when nothing changes it. */
    private val editable: PastDraft? get() = screen.value.takeUnless { it.closing }?.draft

    private fun edit(change: (PastDraft) -> PastDraft) {
        val draft = editable ?: return
        val changed = change(draft)
        if (changed == draft) return
        saved[DRAFT] = Json.encodeToString(PastDraft.serializer(), changed)
        screen.update { it.copy(draft = changed, saveFailed = false) }
    }

    private fun takePicks() {
        if (editable == null) return
        val picks = picked.take(key.workoutId) ?: return
        edit { draft ->
            picks.shares.entries.fold(draft.append(picks.exercises)) { added, (id, percent) ->
                added.answerShare(id, percent)
            }
        }
    }

    private fun exercise(id: String) = editable?.exercises?.firstOrNull { it.exerciseId == id }

    /** Ticks or unticks, or asks for what keeps it from being ticked. */
    fun tick(exerciseId: String) {
        val exercise = exercise(exerciseId) ?: return
        val draft = editable ?: return
        val blank = draft.firstBlank(exerciseId)
        when {
            exercise.ticked -> edit { it.tick(exerciseId) }

            exercise.sharePercent == null ->
                screen.update { it.copy(askingShareFor = exerciseId) }

            blank != null -> openSet(exerciseId, blank)

            exercise.countsBodyWeight && draft.bodyWeightGrams == null -> openBodyWeight()

            else -> edit { it.tick(exerciseId) }
        }
    }

    fun removeExercise(exerciseId: String) = edit { it.removeExercise(exerciseId) }

    fun openSet(exerciseId: String, index: Int) {
        val exercise = exercise(exerciseId) ?: return
        val set = exercise.sets.getOrNull(index) ?: return
        open(exercise.exerciseId, exercise.name, index, set.weightGrams, set.reps)
    }

    /** The new set starts with the numbers of the last one. */
    fun addSet(exerciseId: String) {
        val exercise = exercise(exerciseId) ?: return
        val last = exercise.sets.last()
        open(exercise.exerciseId, exercise.name, null, last.weightGrams, last.reps)
    }

    private fun open(exerciseId: String, name: String, index: Int?, weight: Long?, reps: Int) {
        val exercise = exercise(exerciseId) ?: return
        val correction =
            Correction(
                setId = null,
                setNumber = (index ?: exercise.sets.size) + 1,
                sharePercent = exercise.sharePercent ?: 0,
                weightGrams = weight,
                reps = reps,
                loggedWeightGrams = weight
            )
        screen.update { it.copy(panel = SetEdit(exerciseId, name, index, correction)) }
    }

    fun closePanel() {
        screen.update { it.copy(panel = null) }
    }

    private fun change(change: (Correction) -> Correction) {
        screen.update { state ->
            state.copy(panel = state.panel?.let { it.copy(correction = change(it.correction)) })
        }
    }

    fun lighter(unit: WeightUnit) = change { it.lighter(unit) }

    fun heavier(unit: WeightUnit) = change { it.heavier(unit) }

    fun fewerReps() = change { it.fewerReps() }

    fun moreReps() = change { it.moreReps() }

    fun typed(field: PlanField, text: String, unit: WeightUnit) =
        change { it.typed(field, text, unit) }

    fun done() {
        val panel = screen.value.panel?.takeIf { it.canDone } ?: return
        val weight = panel.correction.savedWeightGrams
        val reps = checkNotNull(panel.correction.reps)
        edit {
            if (panel.index == null) {
                it.addSet(panel.exerciseId, weight, reps)
            } else {
                it.changeSet(panel.exerciseId, panel.index, weight, reps)
            }
        }
        closePanel()
    }

    fun removeSet() {
        val panel = screen.value.panel ?: return
        val index = panel.index ?: return
        edit { it.removeSet(panel.exerciseId, index) }
        closePanel()
    }

    fun openBodyWeight() {
        val draft = editable ?: return
        val grams = draft.bodyWeightGrams
        screen.update { it.copy(bodyWeightPanel = BodyWeightEdit(grams, grams)) }
    }

    fun closeBodyWeight() {
        screen.update { it.copy(bodyWeightPanel = null) }
    }

    private fun changeBodyWeight(change: (BodyWeightEdit) -> Long?) {
        screen.update { state ->
            state.copy(
                bodyWeightPanel = state.bodyWeightPanel?.let { it.copy(grams = change(it)) }
            )
        }
    }

    fun lighterBodyWeight(unit: WeightUnit) = changeBodyWeight { lighterBody(it.grams, unit) }

    fun heavierBodyWeight(unit: WeightUnit) = changeBodyWeight { heavierBody(it.grams, unit) }

    fun typedBodyWeight(text: String, unit: WeightUnit) = changeBodyWeight {
        if (text.isBlank()) null else readWeight(text, unit, it.startGrams, it.grams) ?: it.grams
    }

    fun doneBodyWeight() {
        val panel = screen.value.bodyWeightPanel?.takeIf { it.canDone } ?: return
        edit { it.setBodyWeight(checkNotNull(panel.grams)) }
        closeBodyWeight()
    }

    fun answerShare(percent: Int) {
        val id = screen.value.askingShareFor ?: return
        edit { it.answerShare(id, percent) }
        cancelShare()
    }

    fun cancelShare() {
        screen.update { it.copy(askingShareFor = null) }
    }

    /**
     * False if the page can simply close. True if it stays: after a change it asks
     * first, and while saving or leaving back does nothing.
     */
    fun back(): Boolean {
        val now = screen.value
        if (now.closing) return true
        if (now.draft?.changed != true) return false
        screen.update { it.copy(askingLeave = true) }
        return true
    }

    fun keepEditing() {
        screen.update { it.copy(askingLeave = false) }
    }

    fun leave() {
        screen.update { if (it.saving) it else it.copy(askingLeave = false, leaving = true) }
    }

    fun wentHome() {
        screen.update { it.copy(left = true) }
    }

    fun save() {
        val draft = editable?.takeIf { it.left == SaveState.Ready } ?: return
        val workout = missed(draft)
        screen.update { it.copy(saving = true, saveFailed = false) }
        val written = queue.submit { past.add(workout) }
        viewModelScope.launch {
            val failed = written.await().isFailure
            // Stays saving once saved, so a late tap can't change or add anything.
            screen.update {
                if (failed) {
                    it.copy(saving = false, saveFailed = true)
                } else {
                    it.copy(leaving = true)
                }
            }
        }
    }

    private fun missed(draft: PastDraft) = MissedWorkout(
        id = key.workoutId,
        playlistId = key.playlistId,
        date = date,
        bodyWeightGrams = draft.bodyWeightGrams,
        exercises =
            draft.exercises.map { exercise ->
                MissedExercise(
                    exercise.exerciseId,
                    exercise.plan,
                    exercise.sets.map { MissedSet(checkNotNull(it.weightGrams), it.reps) }
                )
            },
        shares =
            draft.exercises.filter { it.shareAnswered }
                .associate { it.exerciseId to checkNotNull(it.sharePercent) }
    )
}
