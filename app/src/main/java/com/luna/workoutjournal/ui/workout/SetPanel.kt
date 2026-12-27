package com.luna.workoutjournal.ui.workout

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.luna.workoutjournal.R
import com.luna.workoutjournal.domain.Plan
import com.luna.workoutjournal.domain.formatKg
import com.luna.workoutjournal.ui.components.AppSheet
import com.luna.workoutjournal.ui.components.NumberRow
import com.luna.workoutjournal.ui.components.SaveFailed
import com.luna.workoutjournal.ui.components.tap

/** A logged set's weight and reps, saved by the button. */
@Composable
fun SetPanel(correction: Correction, viewModel: WorkoutViewModel) {
    val weight = correction.weightGrams
    val reps = correction.reps
    val asPlan = Plan(reps = reps, weightGrams = weight)
    AppSheet(
        title = stringResource(R.string.set_number, correction.setNumber),
        onDismiss = viewModel::closeCorrection
    ) {
        // The sheet is its own window, so it has its own focus.
        val focus = LocalFocusManager.current

        NumberRow(
            label = stringResource(
                if (correction.sharePercent > 0) R.string.added_kg else R.string.weight_kg
            ),
            value = weight?.let(::formatKg).orEmpty(),
            keyboard = KeyboardType.Decimal,
            fewerLabel = stringResource(R.string.less_weight),
            moreLabel = stringResource(R.string.more_weight),
            canLower = asPlan.lighter() != asPlan,
            canRaise = asPlan.heavier() != asPlan,
            onFewer = focus.tap(viewModel::correctionLighter),
            onMore = focus.tap(viewModel::correctionHeavier),
            onStart = {},
            onType = { viewModel.correctionTyped(SetField.Weight, it) },
            onCommit = {}
        )
        NumberRow(
            label = stringResource(R.string.reps),
            value = reps?.toString().orEmpty(),
            keyboard = KeyboardType.Number,
            fewerLabel = stringResource(R.string.fewer_reps),
            moreLabel = stringResource(R.string.more_reps),
            canLower = reps == null || asPlan.withReps(reps - 1) != asPlan,
            canRaise = reps == null || asPlan.withReps(reps + 1) != asPlan,
            onFewer = focus.tap(viewModel::correctionFewerReps),
            onMore = focus.tap(viewModel::correctionMoreReps),
            onStart = {},
            onType = { viewModel.correctionTyped(SetField.Reps, it) },
            onCommit = {}
        )
        if (correction.failed) SaveFailed()
        Button(
            onClick = focus.tap(viewModel::saveCorrection),
            enabled = correction.canSave,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
        ) {
            Text(stringResource(R.string.save))
        }
    }
}
