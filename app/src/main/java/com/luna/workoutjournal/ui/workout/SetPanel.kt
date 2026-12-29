package com.luna.workoutjournal.ui.workout

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.luna.workoutjournal.R
import com.luna.workoutjournal.domain.PreFill
import com.luna.workoutjournal.domain.WeightBox
import com.luna.workoutjournal.domain.formatWeight
import com.luna.workoutjournal.domain.inBox
import com.luna.workoutjournal.domain.isMixed
import com.luna.workoutjournal.domain.other
import com.luna.workoutjournal.ui.components.AppSheet
import com.luna.workoutjournal.ui.components.BarChoices
import com.luna.workoutjournal.ui.components.Caption
import com.luna.workoutjournal.ui.components.LoadLine
import com.luna.workoutjournal.ui.components.LocalWeightUnit
import com.luna.workoutjournal.ui.components.NumberRow
import com.luna.workoutjournal.ui.components.PerSideRow
import com.luna.workoutjournal.ui.components.PerUnit
import com.luna.workoutjournal.ui.components.SaveFailed
import com.luna.workoutjournal.ui.components.SwitchRow
import com.luna.workoutjournal.ui.components.addUnitLabel
import com.luna.workoutjournal.ui.components.addedWeightLabel
import com.luna.workoutjournal.ui.components.lessUnitLabel
import com.luna.workoutjournal.ui.components.moreUnitLabel
import com.luna.workoutjournal.ui.components.perSideLabel
import com.luna.workoutjournal.ui.components.tap
import com.luna.workoutjournal.ui.components.weightLabel
import com.luna.workoutjournal.ui.components.withUnit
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
    onChange: (SetChange) -> Unit,
    onSave: () -> Unit,
    onRemove: (() -> Unit)? = null,
    onWarmUp: ((Boolean) -> Unit)? = null,
    onlyWorkingSet: Boolean = false,
    exerciseName: String? = null,
    @StringRes saveLabel: Int = R.string.save,
    canSave: Boolean = correction.canSave
) {
    val weight = correction.weight
    val reps = correction.reps
    val numbers = PreFill(weight, reps)
    val unit = correction.unit ?: LocalWeightUnit.current
    val bar = correction.barFor(unit)
    val box = WeightBox(unit, unit, bar)
    var picking by remember(correction.setId, correction.setNumber) { mutableStateOf(false) }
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

        WeightRow(correction, numbers, box, focus, onChange)
        val other = WeightBox(unit.other, unit, bar)
        val showsOther = correction.showsOther(unit)
        if (showsOther) WeightRow(correction, numbers, other, focus, onChange)
        PerSideRow(
            barGrams = bar,
            offered = correction.sharePercent <= 0,
            unit = unit,
            onToggle = { on -> focus.tap { onChange(SetChange.PerSide(on, unit)) }() },
            onBar = focus.tap { picking = !picking }
        ) {
            if (!showsOther) {
                TextButton(
                    onClick = focus.tap { onChange(SetChange.Mix) },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(addUnitLabel(other.unit)))
                }
            }
        }
        if (bar != null) {
            // In place: a sheet on a sheet would be one too many.
            if (picking) {
                BarChoices(bar, unit) { onChange(SetChange.Bar(it, unit)) }
                Caption(stringResource(R.string.bar_this_set))
            }
            weight?.let { LoadLine(it, bar, unit) }
        } else if (showsOther && weight?.isMixed(unit) == true) {
            Caption(
                stringResource(
                    R.string.weight_total,
                    withUnit(formatWeight(weight.grams, unit), unit)
                )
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
            onFewer = focus.tap { onChange(SetChange.FewerReps) },
            onMore = focus.tap { onChange(SetChange.MoreReps) },
            onStart = {},
            onType = { onChange(SetChange.TypedReps(it)) },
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

/** The box of one unit, with its own steps. */
@Composable
private fun WeightRow(
    correction: Correction,
    numbers: PreFill,
    box: WeightBox,
    focus: FocusManager,
    onChange: (SetChange) -> Unit
) {
    val unit = box.unit
    PerUnit(unit) {
        NumberRow(
            label = stringResource(
                when {
                    box.barGrams != null -> perSideLabel(unit)
                    correction.sharePercent > 0 -> addedWeightLabel(unit)
                    else -> weightLabel(unit)
                }
            ),
            value = correction.weight?.let { formatWeight(it.inBox(box), unit) }.orEmpty(),
            keyboard = KeyboardType.Decimal,
            fewerLabel = stringResource(
                if (box.isMain) R.string.less_weight else lessUnitLabel(unit)
            ),
            moreLabel = stringResource(
                if (box.isMain) R.string.more_weight else moreUnitLabel(unit)
            ),
            canLower = numbers.lighter(box) != numbers,
            canRaise = numbers.heavier(box) != numbers,
            onFewer = focus.tap { onChange(SetChange.Lighter(box)) },
            onMore = focus.tap { onChange(SetChange.Heavier(box)) },
            onStart = {},
            onType = { onChange(SetChange.TypedWeight(it, box)) },
            onCommit = {}
        )
    }
}
