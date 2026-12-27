package com.luna.workoutjournal.ui.workout

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.luna.workoutjournal.R
import com.luna.workoutjournal.domain.PreFill
import com.luna.workoutjournal.domain.formatWeight
import com.luna.workoutjournal.ui.components.AppSheet
import com.luna.workoutjournal.ui.components.LocalWeightUnit
import com.luna.workoutjournal.ui.components.NumberRow
import com.luna.workoutjournal.ui.components.SaveFailed
import com.luna.workoutjournal.ui.components.addedWeightLabel
import com.luna.workoutjournal.ui.components.tap
import com.luna.workoutjournal.ui.components.weightLabel
import com.luna.workoutjournal.ui.playlists.PlanField

/** A logged set's weight and reps, saved by the button. */
@Composable
fun SetPanel(correction: Correction, viewModel: WorkoutViewModel) {
    val weight = correction.weightGrams
    val reps = correction.reps
    val numbers = PreFill(weight, reps)
    val unit = LocalWeightUnit.current
    AppSheet(
        title = stringResource(R.string.set_number, correction.setNumber),
        onDismiss = viewModel::closeCorrection
    ) {
        // The sheet is its own window, so it has its own focus.
        val focus = LocalFocusManager.current

        // A new box for another unit, so text typed in one is never read in the other.
        key(unit) {
            NumberRow(
                label = stringResource(
                    if (correction.sharePercent > 0) {
                        addedWeightLabel(unit)
                    } else {
                        weightLabel(unit)
                    }
                ),
                value = weight?.let { formatWeight(it, unit) }.orEmpty(),
                keyboard = KeyboardType.Decimal,
                fewerLabel = stringResource(R.string.less_weight),
                moreLabel = stringResource(R.string.more_weight),
                canLower = numbers.lighter(unit) != numbers,
                canRaise = numbers.heavier(unit) != numbers,
                onFewer = focus.tap { viewModel.correctionLighter(unit) },
                onMore = focus.tap { viewModel.correctionHeavier(unit) },
                onStart = {},
                onType = { viewModel.correctionTyped(PlanField.Weight, it, unit) },
                onCommit = {}
            )
        }
        NumberRow(
            label = stringResource(R.string.reps),
            value = reps?.toString().orEmpty(),
            keyboard = KeyboardType.Number,
            fewerLabel = stringResource(R.string.fewer_reps),
            moreLabel = stringResource(R.string.more_reps),
            canLower = reps == null || numbers.withReps(reps - 1) != numbers,
            canRaise = reps == null || numbers.withReps(reps + 1) != numbers,
            onFewer = focus.tap(viewModel::correctionFewerReps),
            onMore = focus.tap(viewModel::correctionMoreReps),
            onStart = {},
            onType = { viewModel.correctionTyped(PlanField.Reps, it, unit) },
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
