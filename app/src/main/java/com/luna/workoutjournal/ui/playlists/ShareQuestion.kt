package com.luna.workoutjournal.ui.playlists

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.luna.workoutjournal.R

private val choices = listOf(
    R.string.share_all to 100,
    R.string.share_most to 65,
    R.string.share_half to 50,
    R.string.share_none to 0
)

/** How much of the body an exercise lifts: a choice, or a typed 0 to 100. */
@Composable
fun ShareQuestion(onAnswer: (percent: Int) -> Unit, onCancel: () -> Unit) {
    val own = rememberTextFieldState()
    val typed = parseShare(own.text.toString())
    val wrong = own.text.isNotEmpty() && typed == null

    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(R.string.share_question)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                choices.forEach { (label, percent) ->
                    Button(
                        onClick = { onAnswer(percent) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                        // The dialog is the usual control grey, so these are a step lighter.
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.outline,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        )
                    ) {
                        Text(stringResource(label), textAlign = TextAlign.Center)
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        state = own,
                        modifier = Modifier.weight(1f),
                        label = { Text(stringResource(R.string.share_own)) },
                        isError = wrong,
                        supportingText = { Text(stringResource(R.string.share_range)) },
                        lineLimits = TextFieldLineLimits.SingleLine,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Done
                        ),
                        onKeyboardAction = { typed?.let(onAnswer) }
                    )
                    TextButton(
                        onClick = { typed?.let(onAnswer) },
                        enabled = typed != null,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(stringResource(R.string.share_use))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) }
        }
    )
}
