package com.luna.workoutjournal.ui.workout

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.luna.workoutjournal.R
import com.luna.workoutjournal.domain.Plan
import com.luna.workoutjournal.ui.components.NumberRow
import com.luna.workoutjournal.ui.playlists.SaveFailed
import com.luna.workoutjournal.ui.playlists.formatKg

/** A logged set's weight and reps, saved by the button. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SetPanel(correction: Correction, viewModel: WorkoutViewModel) {
    val weight = correction.weightGrams
    val reps = correction.reps
    val asPlan = Plan(reps = reps, weightGrams = weight)
    ModalBottomSheet(
        onDismissRequest = viewModel::closeCorrection,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainer
    ) {
        // The sheet is its own window, so it has its own focus.
        val focus = LocalFocusManager.current

        /** Applies anything being typed before the button does its own change. */
        fun tap(action: () -> Unit): () -> Unit = {
            focus.clearFocus()
            action()
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.set_number, correction.setNumber),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() }
            )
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
                onFewer = tap(viewModel::correctionLighter),
                onMore = tap(viewModel::correctionHeavier),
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
                onFewer = tap(viewModel::correctionFewerReps),
                onMore = tap(viewModel::correctionMoreReps),
                onStart = {},
                onType = { viewModel.correctionTyped(SetField.Reps, it) },
                onCommit = {}
            )
            if (correction.failed) SaveFailed()
            Button(
                onClick = tap(viewModel::saveCorrection),
                enabled = correction.canSave,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
            ) {
                Text(stringResource(R.string.save))
            }
        }
    }
}
