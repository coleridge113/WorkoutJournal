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
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.luna.workoutjournal.R
import com.luna.workoutjournal.ui.playlists.SaveFailed
import java.time.format.DateTimeFormatter
import java.util.Locale

// The app's words are English, so its dates are too.
private val questionDate = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)

/** The questions about finishing, discarding and a workout left for hours. */
@Composable
fun WorkoutDialog(question: WorkoutQuestion, viewModel: WorkoutViewModel) {
    when (question) {
        is WorkoutQuestion.SetsLeft -> Question(
            title = pluralStringResource(
                R.plurals.finish_with_sets_left,
                question.count,
                question.count
            ),
            onDismiss = viewModel::closeQuestion
        ) {
            MainChoice(R.string.finish, viewModel::finish)
            OtherChoice(R.string.keep_going, viewModel::closeQuestion)
            PlainChoice(R.string.discard_workout, viewModel::askDiscard)
        }

        is WorkoutQuestion.Discard -> Question(
            title = stringResource(R.string.discard_question),
            message = if (question.setCount == 0) {
                stringResource(R.string.nothing_logged)
            } else {
                pluralStringResource(
                    R.plurals.discard_sets,
                    question.setCount,
                    question.setCount
                )
            },
            onDismiss = viewModel::closeQuestion
        ) {
            MainChoice(R.string.discard, viewModel::discard)
            OtherChoice(R.string.keep_going, viewModel::closeQuestion)
        }

        is WorkoutQuestion.Stale -> Question(
            title = stringResource(
                R.string.stale_title,
                question.playlistName,
                questionDate.format(question.date)
            ),
            failed = question.failed,
            // Back leaves the workout open, as it does on the screen.
            onDismiss = viewModel::leave,
            dismissOnOutsideTap = false
        ) {
            MainChoice(R.string.finish_it, viewModel::finish)
            OtherChoice(R.string.keep_going, viewModel::keepGoing)
            PlainChoice(R.string.discard, viewModel::askDiscard)
        }
    }
}

/** Choices stacked, as their words are too long to sit side by side. */
@Composable
private fun Question(
    title: String,
    onDismiss: () -> Unit,
    message: String? = null,
    failed: Boolean = false,
    dismissOnOutsideTap: Boolean = true,
    choices: @Composable () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnClickOutside = dismissOnOutsideTap),
        title = { Text(text = title, style = MaterialTheme.typography.headlineSmall) },
        text = when {
            message != null -> {
                { Text(message) }
            }

            failed -> {
                { SaveFailed() }
            }

            else -> null
        },
        confirmButton = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) { choices() }
        }
    )
}

private val wide = Modifier
    .fillMaxWidth()
    .heightIn(min = 48.dp)

@Composable
private fun MainChoice(label: Int, onClick: () -> Unit) {
    Button(onClick = onClick, modifier = wide) {
        Text(stringResource(label), textAlign = TextAlign.Center)
    }
}

@Composable
private fun OtherChoice(label: Int, onClick: () -> Unit) {
    // The default outline and text disappear into the dialog's grey.
    val colors = MaterialTheme.colorScheme
    OutlinedButton(
        onClick = onClick,
        modifier = wide,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.onSurface),
        border = BorderStroke(1.dp, colors.onSurfaceVariant)
    ) {
        Text(stringResource(label), textAlign = TextAlign.Center)
    }
}

@Composable
private fun PlainChoice(label: Int, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = wide) {
        Text(stringResource(label), textAlign = TextAlign.Center)
    }
}
