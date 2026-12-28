package com.luna.workoutjournal.ui.playlists

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.luna.workoutjournal.R
import com.luna.workoutjournal.domain.MuscleGroup
import com.luna.workoutjournal.ui.components.AppSheet
import com.luna.workoutjournal.ui.components.Caption
import com.luna.workoutjournal.ui.components.chipColors
import com.luna.workoutjournal.ui.components.muscleLabel

/** Opens the muscle filter; lit while one is on. */
@Composable
internal fun FilterButton(chosen: Int, onClick: () -> Unit) {
    val description = if (chosen == 0) {
        stringResource(R.string.filter_by_muscle)
    } else {
        pluralStringResource(R.plurals.filter_by_muscle_chosen, chosen, chosen)
    }
    Surface(
        onClick = onClick,
        modifier = Modifier
            .size(56.dp)
            .semantics { contentDescription = description },
        shape = RoundedCornerShape(16.dp),
        color = if (chosen == 0) {
            MaterialTheme.colorScheme.surfaceContainerHigh
        } else {
            MaterialTheme.colorScheme.primary
        }
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_filter),
            contentDescription = null,
            modifier = Modifier.padding(16.dp)
        )
    }
}

/** The muscles filtered on, in the sheet's order; tapping one takes it off. */
@Composable
internal fun ChosenMuscles(chosen: Set<String>, onRemove: (String) -> Unit) {
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 20.dp)
    ) {
        items(MuscleGroup.entries.flatMap { it.muscles }.filter { it in chosen }, { it }) {
            val description = stringResource(R.string.remove_muscle, muscleLabel(it))
            FilterChip(
                selected = true,
                onClick = { onRemove(it) },
                label = { Text(muscleLabel(it)) },
                trailingIcon = {
                    Icon(
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                },
                modifier = Modifier
                    .heightIn(min = 40.dp)
                    .semantics { contentDescription = description },
                colors = chipColors()
            )
        }
    }
}

/**
 * Chooses any number of muscles. The list follows each tap, so closing it any
 * way keeps the choice. [shown] is how many exercises are listed.
 */
@Composable
internal fun MuscleFilterSheet(
    chosen: Set<String>,
    shown: Int,
    onToggle: (String) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    AppSheet(
        title = stringResource(R.string.filter_by_muscle),
        onDismiss = onDismiss,
        action = {
            // As tall without the button, so the sheet doesn't jump when it appears.
            Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
                if (chosen.isNotEmpty()) {
                    TextButton(onClick = onClear) { Text(stringResource(R.string.clear_filter)) }
                }
            }
        }
    ) {
        MuscleGroups(selected = { it in chosen }, onTap = onToggle)
        Button(
            onClick = onDismiss,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
        ) {
            Text(
                when {
                    chosen.isEmpty() -> stringResource(R.string.show_all_exercises)
                    shown == 0 -> stringResource(R.string.no_match)
                    else -> pluralStringResource(R.plurals.show_exercises, shown, shown)
                }
            )
        }
    }
}

/** Every muscle as a chip, under its group's name. */
@Composable
internal fun MuscleGroups(selected: (String) -> Boolean, onTap: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        MuscleGroup.entries.forEach { group ->
            Column(horizontalAlignment = Alignment.Start) {
                Caption(stringResource(group.label))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    group.muscles.forEach { muscle ->
                        FilterChip(
                            selected = selected(muscle),
                            onClick = { onTap(muscle) },
                            label = { Text(muscleLabel(muscle)) },
                            modifier = Modifier.heightIn(min = 40.dp),
                            colors = chipColors()
                        )
                    }
                }
            }
        }
    }
}

private val MuscleGroup.label: Int
    get() = when (this) {
        MuscleGroup.Arms -> R.string.muscle_group_arms
        MuscleGroup.ChestShoulders -> R.string.muscle_group_chest_shoulders
        MuscleGroup.BackNeck -> R.string.muscle_group_back_neck
        MuscleGroup.Core -> R.string.muscle_group_core
        MuscleGroup.Legs -> R.string.muscle_group_legs
    }
