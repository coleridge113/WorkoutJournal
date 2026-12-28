package com.luna.workoutjournal.ui.account

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.luna.workoutjournal.R
import org.koin.compose.viewmodel.koinViewModel

/** Asked over whatever is showing, for as long as an account waits for the answer. */
@Composable
fun SwitchQuestion(viewModel: SwitchQuestionViewModel = koinViewModel()) {
    val email by viewModel.uiState.collectAsStateWithLifecycle()
    email?.let {
        AlertDialog(
            // Back is Cancel; a stray tap beside it isn't an answer.
            onDismissRequest = { viewModel.answer(add = false) },
            properties = DialogProperties(dismissOnClickOutside = false),
            text = {
                Text(
                    text = stringResource(R.string.switch_question, it),
                    style = MaterialTheme.typography.bodyLarge
                )
            },
            confirmButton = {
                Button(onClick = { viewModel.answer(add = true) }) {
                    Text(stringResource(R.string.add))
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.answer(add = false) }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}
