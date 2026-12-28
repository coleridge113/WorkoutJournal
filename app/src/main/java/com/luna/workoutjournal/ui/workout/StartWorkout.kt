package com.luna.workoutjournal.ui.workout

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.res.stringResource
import com.luna.workoutjournal.R
import com.luna.workoutjournal.data.WorkoutRepository
import com.luna.workoutjournal.domain.StartResult
import com.luna.workoutjournal.ui.components.MainChoice
import com.luna.workoutjournal.ui.components.OtherChoice
import com.luna.workoutjournal.ui.components.PlainChoice
import com.luna.workoutjournal.ui.components.Question
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Another playlist's workout is unfinished, and [playlistName] was asked for. */
data class OtherWorkout(
    val workoutId: String,
    val workoutName: String,
    val playlistId: String,
    val playlistName: String,
    /** Not with only warm-ups logged: it can then only be discarded. */
    val canFinish: Boolean = true
)

data class StartState(
    val starting: Boolean = false,
    /** Set while asking what to do about another unfinished workout. */
    val question: OtherWorkout? = null,
    /** A workout the screen should open, then call [StartWorkout.opened]. */
    val openWorkout: String? = null,
    val failed: Boolean = false
)

/**
 * Starting a playlist, for every screen that can. A ViewModel holds one, with its
 * own scope, and puts [state] in what it shows.
 */
class StartWorkout(
    private val workouts: WorkoutRepository,
    private val queue: WorkoutQueue,
    private val rest: RestTimer,
    private val scope: CoroutineScope
) {
    private val current = MutableStateFlow(StartState())
    val state: StateFlow<StartState> = current

    /** Ignored while a start is on its way, so two taps start once. */
    fun start(playlistId: String, playlistName: String) {
        if (current.value.openWorkout != null) return
        ask(playlistId, playlistName) { workouts.start(playlistId) }
    }

    /** Leaves the unfinished workout as it is and opens it. */
    fun resume() {
        val question = current.value.question ?: return
        current.value = StartState(openWorkout = question.workoutId)
    }

    fun finishAndStart() = endAndStart(workouts::finishAndStart)

    fun discardAndStart() = endAndStart(workouts::discardAndStart)

    private fun endAndStart(write: suspend (String, String) -> StartResult) {
        val question = current.value.question ?: return
        ask(question.playlistId, question.playlistName) {
            write(question.workoutId, question.playlistId)
                // Anything but a start leaves the old workout, and its rest, as it was.
                .also { if (it is StartResult.Started) rest.stop() }
        }
    }

    fun cancel() {
        current.update { it.copy(question = null) }
    }

    fun opened() {
        current.update { it.copy(openWorkout = null) }
    }

    private fun ask(playlistId: String, playlistName: String, write: suspend () -> StartResult) {
        if (current.value.starting) return
        current.value = StartState(starting = true)
        val result = queue.submit(write)
        scope.launch {
            current.value = result.await().fold(
                onSuccess = { answer(it, playlistId, playlistName) },
                onFailure = { StartState(failed = true) }
            )
        }
    }

    private fun answer(result: StartResult, playlistId: String, playlistName: String) =
        when (result) {
            is StartResult.Started -> StartState(openWorkout = result.workoutId)

            is StartResult.OtherOpen -> StartState(
                question = OtherWorkout(
                    result.workoutId,
                    result.playlistName,
                    playlistId,
                    playlistName,
                    result.canFinish
                )
            )

            // Only if it was emptied or deleted since the button was shown.
            StartResult.CannotStart -> StartState()
        }
}

/** Opens what was started, and asks about an unfinished workout. */
@Composable
fun StartWorkoutHost(state: StartState, starter: StartWorkout, onOpenWorkout: (String) -> Unit) {
    LaunchedEffect(state.openWorkout) {
        state.openWorkout?.let {
            starter.opened()
            onOpenWorkout(it)
        }
    }
    state.question?.let {
        OtherWorkoutQuestion(
            it,
            onResume = starter::resume,
            onFinishAndStart = starter::finishAndStart,
            onDiscardAndStart = starter::discardAndStart,
            onCancel = starter::cancel
        )
    }
}

@Composable
private fun OtherWorkoutQuestion(
    question: OtherWorkout,
    onResume: () -> Unit,
    onFinishAndStart: () -> Unit,
    onDiscardAndStart: () -> Unit,
    onCancel: () -> Unit
) {
    Question(
        title = stringResource(R.string.unfinished_title, question.workoutName),
        onDismiss = onCancel
    ) {
        MainChoice(stringResource(R.string.resume_named, question.workoutName), onResume)
        if (question.canFinish) {
            OtherChoice(
                stringResource(R.string.finish_and_start, question.playlistName),
                onFinishAndStart
            )
        } else {
            OtherChoice(
                stringResource(R.string.discard_and_start, question.playlistName),
                onDiscardAndStart
            )
        }
        PlainChoice(stringResource(R.string.cancel), onCancel)
    }
}
