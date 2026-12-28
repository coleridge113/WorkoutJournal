package com.luna.workoutjournal.ui.playlists

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.luna.workoutjournal.R
import com.luna.workoutjournal.data.PlaylistEntry
import com.luna.workoutjournal.domain.Plan
import com.luna.workoutjournal.domain.WeightUnit
import com.luna.workoutjournal.domain.formatWeight
import com.luna.workoutjournal.domain.restLength
import com.luna.workoutjournal.ui.components.AppSheet
import com.luna.workoutjournal.ui.components.Caption
import com.luna.workoutjournal.ui.components.LocalWeightUnit
import com.luna.workoutjournal.ui.components.NoteSection
import com.luna.workoutjournal.ui.components.NumberRow
import com.luna.workoutjournal.ui.components.PerUnit
import com.luna.workoutjournal.ui.components.PillSwitch
import com.luna.workoutjournal.ui.components.SaveFailed
import com.luna.workoutjournal.ui.components.StepRow
import com.luna.workoutjournal.ui.components.tap
import com.luna.workoutjournal.ui.components.unitChoice
import com.luna.workoutjournal.ui.components.weightLabel
import com.luna.workoutjournal.ui.theme.Destructive
import com.luna.workoutjournal.ui.workout.formatRest

/** An exercise's plan and share, edited in place: every change saves. */
@Composable
fun ExercisePanel(
    exercise: PlaylistEntry,
    defaultRest: Int,
    saveFailed: Boolean,
    viewModel: PlaylistViewModel
) {
    val plan = exercise.plan
    val unit = exercise.unit ?: LocalWeightUnit.current
    AppSheet(title = exercise.name, onDismiss = viewModel::closePanel) {
        // The sheet is its own window, so it has its own focus.
        val focus = LocalFocusManager.current

        if (saveFailed) SaveFailed()
        PlanRow(
            label = stringResource(R.string.sets),
            value = plan.sets.toString(),
            field = PlanField.Sets,
            fewerLabel = stringResource(R.string.fewer_sets),
            moreLabel = stringResource(R.string.more_sets),
            canLower = plan.withSets(plan.sets - 1) != plan,
            canRaise = plan.withSets(plan.sets + 1) != plan,
            onFewer = focus.tap(viewModel::fewerSets),
            onMore = focus.tap(viewModel::moreSets),
            viewModel = viewModel
        )
        PlanRow(
            label = stringResource(R.string.reps),
            value = plan.reps?.toString().orEmpty(),
            field = PlanField.Reps,
            fewerLabel = stringResource(R.string.fewer_reps),
            moreLabel = stringResource(R.string.more_reps),
            canLower = plan.reps?.let { plan.withReps(it - 1) != plan } ?: false,
            canRaise = plan.withReps((plan.reps ?: 0) + 1) != plan,
            onFewer = focus.tap(viewModel::fewerReps),
            onMore = focus.tap(viewModel::moreReps),
            viewModel = viewModel
        )
        PerUnit(unit) {
            PlanRow(
                label = stringResource(weightLabel(unit)),
                value = plan.weightGrams?.let { formatWeight(it, unit) }.orEmpty(),
                field = PlanField.Weight,
                fewerLabel = stringResource(R.string.less_weight),
                moreLabel = stringResource(R.string.more_weight),
                canLower = plan.lighter(unit) != plan,
                canRaise = plan.heavier(unit) != plan,
                onFewer = focus.tap { viewModel.lighter(unit) },
                onMore = focus.tap { viewModel.heavier(unit) },
                unit = unit,
                viewModel = viewModel
            )
        }
        Caption(stringResource(R.string.plan_note))
        RestRow(
            plan = plan,
            defaultRest = defaultRest,
            onFewer = focus.tap(viewModel::shorterRest),
            onMore = focus.tap(viewModel::longerRest)
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        NoteSection(exercise.note, focus.tap(viewModel::editNote))
        Caption(stringResource(R.string.exercise_note_caption))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        UnitChoice(exercise.unit) { chosen -> focus.tap { viewModel.setUnit(chosen) }() }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = exercise.sharePercent
                    ?.let { stringResource(R.string.share_value, it) }
                    ?: stringResource(R.string.share_unknown),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f)
            )
            val change = stringResource(R.string.change_share)
            TextButton(
                onClick = focus.tap(viewModel::askShare),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = change }
            ) {
                Text(stringResource(R.string.change))
            }
        }
        Caption(stringResource(R.string.share_note))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        TextButton(
            onClick = focus.tap(viewModel::askRemove),
            colors = ButtonDefaults.textButtonColors(contentColor = Destructive),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
        ) {
            Text(stringResource(R.string.remove_from_playlist), textAlign = TextAlign.Center)
        }
    }
}

/** The unit the exercise's weights are shown and typed in; null is the app's. */
@Composable
private fun UnitChoice(unit: WeightUnit?, onChoose: (WeightUnit?) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.exercise_unit),
            style = MaterialTheme.typography.bodyLarge
        )
        PillSwitch(
            choices = listOf(null) + WeightUnit.entries,
            chosen = unit,
            label = { stringResource(it?.let(::unitChoice) ?: R.string.same_as_app) },
            role = Role.RadioButton,
            onChoose = onChoose
        )
        Caption(stringResource(R.string.exercise_unit_caption))
    }
}

/** The rest after a set, stepped rather than typed. */
@Composable
private fun RestRow(plan: Plan, defaultRest: Int, onFewer: () -> Unit, onMore: () -> Unit) {
    val seconds = restLength(plan.restSeconds, defaultRest)
    StepRow(
        label = stringResource(R.string.rest),
        fewerLabel = stringResource(R.string.shorter_rest),
        moreLabel = stringResource(R.string.longer_rest),
        canLower = plan.shorterRest(defaultRest) != plan,
        canRaise = plan.longerRest(defaultRest) != plan,
        onFewer = onFewer,
        onMore = onMore
    ) { modifier ->
        Text(
            text = if (seconds == 0) stringResource(R.string.rest_off) else formatRest(seconds),
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
            modifier = modifier
        )
    }
}

/** One number of the plan, saved as it is changed. */
@Composable
private fun PlanRow(
    label: String,
    value: String,
    field: PlanField,
    fewerLabel: String,
    moreLabel: String,
    canLower: Boolean,
    canRaise: Boolean,
    onFewer: () -> Unit,
    onMore: () -> Unit,
    viewModel: PlaylistViewModel,
    unit: WeightUnit? = null
) {
    NumberRow(
        label = label,
        value = value,
        keyboard = if (field == PlanField.Weight) KeyboardType.Decimal else KeyboardType.Number,
        fewerLabel = fewerLabel,
        moreLabel = moreLabel,
        canLower = canLower,
        canRaise = canRaise,
        onFewer = onFewer,
        onMore = onMore,
        onStart = { viewModel.startTyping(field, unit) },
        onType = viewModel::typed,
        onCommit = viewModel::commitTyped
    )
}
