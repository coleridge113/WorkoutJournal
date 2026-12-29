package com.luna.workoutjournal.ui.workout

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.luna.workoutjournal.R
import com.luna.workoutjournal.ui.components.AppSheet
import com.luna.workoutjournal.ui.components.BarChoices
import com.luna.workoutjournal.ui.components.Caption

/** Picks the bar under an exercise. Done, a swipe and Back all close and save. */
@Composable
internal fun BarSheet(state: BarSheetState, onPick: (Long) -> Unit, onDismiss: () -> Unit) {
    AppSheet(
        title = stringResource(R.string.bar_weight),
        onDismiss = onDismiss,
        overline = state.exerciseName
    ) {
        BarChoices(state.barGrams, state.unit, onPick)
        Caption(stringResource(R.string.bar_remembered))
        Button(
            onClick = onDismiss,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
        ) {
            Text(stringResource(R.string.done))
        }
    }
}
