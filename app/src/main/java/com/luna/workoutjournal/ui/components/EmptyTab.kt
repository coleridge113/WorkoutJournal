package com.luna.workoutjournal.ui.components

import androidx.annotation.StringRes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.luna.workoutjournal.R
import com.luna.workoutjournal.ui.theme.WorkoutJournalTheme

@Composable
fun EmptyTab(@StringRes title: Int, @StringRes message: Int, modifier: Modifier = Modifier) {
    ScreenColumn(modifier) {
        ScreenTitle(stringResource(title))
        Text(
            text = stringResource(message),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Preview(widthDp = 390, heightDp = 300)
@Composable
private fun EmptyTabPreview() {
    WorkoutJournalTheme {
        Surface {
            EmptyTab(title = R.string.tab_history, message = R.string.history_empty)
        }
    }
}
