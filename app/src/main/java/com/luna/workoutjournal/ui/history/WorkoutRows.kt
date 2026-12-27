package com.luna.workoutjournal.ui.history

import androidx.compose.foundation.background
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.luna.workoutjournal.R
import com.luna.workoutjournal.domain.DayWorkout
import com.luna.workoutjournal.domain.HeatLevel
import com.luna.workoutjournal.domain.ResultLine
import com.luna.workoutjournal.domain.comparison
import com.luna.workoutjournal.domain.volumeKgText
import com.luna.workoutjournal.ui.components.weekdayAndDate
import com.luna.workoutjournal.ui.components.weekdayDateAndYear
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
    return when (val line = workout.comparison) {
        is ResultLine.AboveUsual -> Compared(
            stringResource(R.string.history_above, line.percent),
            stringResource(R.string.line_above_usual, line.percent)
        )

        is ResultLine.BelowUsual -> Compared(
            stringResource(R.string.history_below, line.percent),
            stringResource(R.string.line_below_usual, line.percent)
        )

        ResultLine.SameAsUsual -> Compared(
            stringResource(R.string.history_usual),
            stringResource(R.string.line_same_as_usual)
        )

        else -> null
    }
}

/** One finished workout, read out as one sentence. [today] decides whether the year shows. */
@Composable
internal fun WorkoutRow(workout: DayWorkout, today: LocalDate, modifier: Modifier = Modifier) {
    val date =
        (if (workout.date.year == today.year) weekdayAndDate else weekdayDateAndYear)
            .format(workout.date)
    val volume = stringResource(R.string.volume_kg, volumeKgText(workout.volumeGrams))
    val compared = compared(workout)
    val spoken =
        listOfNotNull(workout.playlistName, date, volume, compared?.spoken).joinToString(", ")

    Column(modifier.clearAndSetSemantics { contentDescription = spoken }) {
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
                Text(
                    text = date,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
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
