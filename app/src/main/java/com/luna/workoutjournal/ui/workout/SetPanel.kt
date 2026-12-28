package com.luna.workoutjournal.ui.workout

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.luna.workoutjournal.R
import com.luna.workoutjournal.domain.PreFill
import com.luna.workoutjournal.domain.WeightUnit
import com.luna.workoutjournal.domain.formatWeight
import com.luna.workoutjournal.ui.components.AppSheet
import com.luna.workoutjournal.ui.components.LocalWeightUnit
import com.luna.workoutjournal.ui.components.NumberRow
import com.luna.workoutjournal.ui.components.PerUnit
import com.luna.workoutjournal.ui.components.SaveFailed
import com.luna.workoutjournal.ui.components.SwitchRow
import com.luna.workoutjournal.ui.components.addedWeightLabel
import com.luna.workoutjournal.ui.components.tap
import com.luna.workoutjournal.ui.components.weightLabel
import com.luna.workoutjournal.ui.playlists.PlanField
import com.luna.workoutjournal.ui.theme.Destructive

/**
 * A set's weight and reps, saved by the button. With [onRemove] there is also
 * a way to remove the set, and with [onWarmUp] a warm-up switch. The set that is
 * the [onlyWorkingSet] can't be switched on.
 */
@Composable
fun SetPanel(
    correction: Correction,
    onDismiss: () -> Unit,
    onLighter: (WeightUnit) -> Unit,
    onHeavier: (WeightUnit) -> Unit,
    onFewerReps: () -> Unit,
    onMoreReps: () -> Unit,
    onType: (PlanField, String, WeightUnit) -> Unit,
    onSave: () -> Unit,
    onRemove: (() -> Unit)? = null,
    onWarmUp: ((Boolean) -> Unit)? = null,
    onlyWorkingSet: Boolean = false,
    exerciseName: String? = null,
    @StringRes saveLabel: Int = R.string.save,
    canSave: Boolean = correction.canSave
) {
    val weight = correction.weightGrams
    val reps = correction.reps
    val numbers = PreFill(weight, reps)
    val unit = LocalWeightUnit.current
    AppSheet(
        title = stringResource(
            if (correction.savedAsWarmUp) R.string.warm_up_number else R.string.set_number,
            correction.setNumber
        ),
        onDismiss = onDismiss,
        overline = exerciseName
    ) {
        // The sheet is its own window, so it has its own focus.
        val focus = LocalFocusManager.current

        PerUnit(unit) {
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
                onFewer = focus.tap { onLighter(unit) },
                onMore = focus.tap { onHeavier(unit) },
                onStart = {},
                onType = { onType(PlanField.Weight, it, unit) },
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
            onFewer = focus.tap(onFewerReps),
            onMore = focus.tap(onMoreReps),
            onStart = {},
            onType = { onType(PlanField.Reps, it, unit) },
            onCommit = {}
        )
        if (onWarmUp != null) {
            SwitchRow(
                label = stringResource(R.string.warm_up),
                on = correction.warmUp,
                onChange = { on -> focus.tap { onWarmUp(on) }() },
                // On already, as when it became the only one, it can still go off.
                enabled = !onlyWorkingSet || correction.warmUp,
                caption = if (onlyWorkingSet) {
                    stringResource(R.string.only_working_set)
                } else {
                    null
                }
            )
        }
        if (correction.failed) SaveFailed()
        Button(
            onClick = focus.tap(onSave),
            enabled = canSave,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
        ) {
            Text(stringResource(saveLabel))
        }
        if (onRemove != null) {
            TextButton(
                onClick = focus.tap(onRemove),
                colors = ButtonDefaults.textButtonColors(contentColor = Destructive),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
            ) {
                Text(stringResource(R.string.remove_set))
            }
        }
    }
}
