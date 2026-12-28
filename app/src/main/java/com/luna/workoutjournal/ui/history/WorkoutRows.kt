package com.luna.workoutjournal.ui.history

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.luna.workoutjournal.R
import com.luna.workoutjournal.domain.DayWorkout
import com.luna.workoutjournal.domain.HeatLevel
import com.luna.workoutjournal.domain.ResultLine
import com.luna.workoutjournal.domain.comparison
import com.luna.workoutjournal.ui.components.usualText
import com.luna.workoutjournal.ui.components.volumeWithUnit
import com.luna.workoutjournal.ui.components.workoutDate
import com.luna.workoutjournal.ui.theme.Control
import com.luna.workoutjournal.ui.theme.heatColor
import java.time.LocalDate

/** The comparison under a workout's total, and as it is read out. */
private data class Compared(val shown: String, val spoken: String)

@Composable
private fun compared(workout: DayWorkout): Compared? {
    // A new best always has a usual, so it needs no check for one.
    if (workout.level == HeatLevel.NEW_BEST) {
        val newBest = stringResource(R.string.history_new_best)
        return Compared(newBest, newBest)
    }
    val comparison = workout.comparison
    val spoken = usualText(comparison) ?: return null
    val shown = when (comparison) {
        is ResultLine.AboveUsual -> stringResource(R.string.history_above, comparison.percent)
        is ResultLine.BelowUsual -> stringResource(R.string.history_below, comparison.percent)
        else -> stringResource(R.string.history_usual)
    }
    return Compared(shown, spoken)
}

/**
 * One finished workout, a button read out as one sentence. [today] decides
 * whether the year shows.
 */
@Composable
internal fun WorkoutRow(
    workout: DayWorkout,
    today: LocalDate,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val date = workoutDate(workout.date, today)
    val volume = volumeWithUnit(workout.volumeGrams)
    val compared = compared(workout)
    val hasNote = stringResource(R.string.has_note).takeIf { workout.hasNote }
    val spoken =
        listOfNotNull(workout.playlistName, date, volume, compared?.spoken, hasNote)
            .joinToString(", ")

    // The click is set outside, so the one sentence below doesn't swallow it.
    Column(
        modifier
            .clickable(role = Role.Button, onClick = onClick)
            .clearAndSetSemantics { contentDescription = spoken }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 66.dp)
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(40.dp)
                    .background(heatColor(workout.level), RoundedCornerShape(10.dp))
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(text = workout.playlistName, style = MaterialTheme.typography.titleMedium)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = date,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (workout.hasNote) {
                        // Said in the row's sentence.
                        Icon(
                            painter = painterResource(R.drawable.ic_note),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                Text(text = volume, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                compared?.let {
                    Text(
                        text = it.shown,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        HorizontalDivider(color = Control)
    }
}
