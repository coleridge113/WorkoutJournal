package com.luna.workoutjournal.ui.components

import androidx.annotation.StringRes
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.luna.workoutjournal.R
import com.luna.workoutjournal.domain.NameCheck

@Composable
fun SaveFailed(modifier: Modifier = Modifier) {
    Text(
        text = stringResource(R.string.save_failed),
        style = MaterialTheme.typography.bodyLarge,
        modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite }
    )
}

/** A chip that is filled while selected. */
@Composable
internal fun chipColors() = FilterChipDefaults.filterChipColors(
    selectedContainerColor = MaterialTheme.colorScheme.primary,
    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
    selectedTrailingIconColor = MaterialTheme.colorScheme.onPrimary
)

/** Why a name wasn't saved, or null. [taken] is the message for a name already in use. */
@Composable
internal fun nameError(problem: NameCheck?, failed: Boolean, @StringRes taken: Int): String? =
    when {
        failed -> stringResource(R.string.save_failed)

        else -> when (problem) {
            NameCheck.Blank -> stringResource(R.string.name_blank)
            NameCheck.TooLong -> stringResource(R.string.name_too_long)
            is NameCheck.Taken -> stringResource(taken, problem.existing)
            is NameCheck.Ok, null -> null
        }
    }
