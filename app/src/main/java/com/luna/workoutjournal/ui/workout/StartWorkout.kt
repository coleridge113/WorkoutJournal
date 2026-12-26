package com.luna.workoutjournal.ui.workout

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.luna.workoutjournal.R
import com.luna.workoutjournal.data.WorkoutRepository
import com.luna.workoutjournal.domain.StartResult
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
    val playlistName: String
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

    fun finishAndStart() {
        val question = current.value.question ?: return
        ask(question.playlistId, question.playlistName) {
            workouts.finishAndStart(question.workoutId, question.playlistId)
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
                    playlistName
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
        OtherWorkoutQuestion(it, starter::resume, starter::finishAndStart, starter::cancel)
    }
}

@Composable
private fun OtherWorkoutQuestion(
    question: OtherWorkout,
    onResume: () -> Unit,
    onFinishAndStart: () -> Unit,
    onCancel: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = {
            Text(
                text = stringResource(R.string.unfinished_title, question.workoutName),
                style = MaterialTheme.typography.headlineSmall
            )
        },
        // Stacked: the names make these too long to sit side by side.
        confirmButton = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val wide = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                Button(onClick = onResume, modifier = wide) {
                    Text(
                        stringResource(R.string.resume_named, question.workoutName),
                        textAlign = TextAlign.Center
                    )
                }
                // The default outline and text disappear into the dialog's grey.
                val colors = MaterialTheme.colorScheme
                OutlinedButton(
                    onClick = onFinishAndStart,
                    modifier = wide,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.onSurface),
                    border = BorderStroke(1.dp, colors.onSurfaceVariant)
                ) {
                    Text(
                        stringResource(
                            R.string.finish_and_start,
                            question.playlistName
                        ),
                        textAlign = TextAlign.Center
                    )
                }
                TextButton(onClick = onCancel, modifier = wide) {
                    Text(stringResource(R.string.cancel))
                }
            }
        }
    )
}
