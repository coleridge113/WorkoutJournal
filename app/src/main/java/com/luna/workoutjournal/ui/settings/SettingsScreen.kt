package com.luna.workoutjournal.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.luna.workoutjournal.R
import com.luna.workoutjournal.domain.WeightUnit
import com.luna.workoutjournal.domain.formatWeight
import com.luna.workoutjournal.domain.longerRest
import com.luna.workoutjournal.domain.shorterRest
import com.luna.workoutjournal.ui.components.Caption
import com.luna.workoutjournal.ui.components.LoadFailed
import com.luna.workoutjournal.ui.components.PillSwitch
import com.luna.workoutjournal.ui.components.SaveFailed
import com.luna.workoutjournal.ui.components.StepRow
import com.luna.workoutjournal.ui.components.amountString
import com.luna.workoutjournal.ui.components.unitChoice
import com.luna.workoutjournal.ui.workout.BodyWeightDialog
import com.luna.workoutjournal.ui.workout.formatRest
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onSignIn: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = koinViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Column(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, top = 10.dp, end = 20.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        Header(onBack)
        when (val shown = state) {
            SettingsUiState.Loading -> Unit

            SettingsUiState.Failed -> {
                LoadFailed(viewModel::retry, message = R.string.settings_load_failed)
                PrivacyPolicyLink()
            }

            is SettingsUiState.Page -> {
                Rows(shown, viewModel)
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                AccountRows(shown, viewModel, onSignIn)
                PrivacyPolicyLink()
            }
        }
    }
}

@Composable
private fun Header(onBack: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        // The arrow lines up with the edge of the text below.
        IconButton(
            onClick = onBack,
            modifier = Modifier
                .offset(x = (-12).dp)
                .size(48.dp)
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_back),
                contentDescription = stringResource(R.string.back)
            )
        }
        Text(
            text = stringResource(R.string.settings),
            style = MaterialTheme.typography.displaySmall,
            modifier = Modifier.semantics { heading() }
        )
    }
}

@Composable
private fun Rows(page: SettingsUiState.Page, viewModel: SettingsViewModel) {
    if (page.saveFailed) SaveFailed()
    UnitRow(page.unit, viewModel::setUnit)
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    BodyWeightRow(page, viewModel::askBodyWeight)
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    RestRow(page.restSeconds, viewModel::shorterRest, viewModel::longerRest)
    page.bodyWeight?.let {
        BodyWeightDialog(it, page.unit, viewModel::saveBodyWeight, viewModel::cancelBodyWeight)
    }
}

@Composable
private fun UnitRow(unit: WeightUnit, onChoose: (WeightUnit) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.weight_unit),
            style = MaterialTheme.typography.titleMedium
        )
        PillSwitch(
            choices = WeightUnit.entries,
            chosen = unit,
            label = { stringResource(unitChoice(it)) },
            role = Role.RadioButton,
            onChoose = onChoose
        )
    }
}

@Composable
private fun BodyWeightRow(page: SettingsUiState.Page, onChange: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(
                Modifier
                    .weight(1f)
                    .semantics(mergeDescendants = true) {}
            ) {
                Text(
                    text = stringResource(R.string.body_weight),
                    style = MaterialTheme.typography.titleMedium
                )
                // In the page's unit, which the app's root follows a moment later.
                Text(
                    text = page.bodyWeightGrams
                        ?.let {
                            stringResource(amountString(page.unit), formatWeight(it, page.unit))
                        }
                        ?: stringResource(R.string.not_set),
                    style = MaterialTheme.typography.headlineSmall
                )
            }
            val change = stringResource(R.string.change_body_weight)
            TextButton(
                onClick = onChange,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = change }
            ) {
                Text(stringResource(R.string.change))
            }
        }
        Caption(stringResource(R.string.body_weight_note))
    }
}

@Composable
private fun RestRow(seconds: Int, onFewer: () -> Unit, onMore: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        StepRow(
            label = stringResource(R.string.default_rest),
            fewerLabel = stringResource(R.string.shorter_rest),
            moreLabel = stringResource(R.string.longer_rest),
            canLower = shorterRest(seconds) != seconds,
            canRaise = longerRest(seconds) != seconds,
            onFewer = onFewer,
            onMore = onMore
        ) { modifier ->
            Text(
                text = if (seconds == 0) {
                    stringResource(R.string.rest_off)
                } else {
                    formatRest(seconds)
                },
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
                modifier = modifier
            )
        }
        Caption(stringResource(R.string.default_rest_note))
    }
}
