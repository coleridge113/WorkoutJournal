package com.luna.workoutjournal.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.luna.workoutjournal.R
import com.luna.workoutjournal.domain.DayWorkout
import com.luna.workoutjournal.domain.PlaylistRecord
import com.luna.workoutjournal.domain.volumeKgText
import com.luna.workoutjournal.ui.theme.heatColor
import java.time.format.DateTimeFormatter
import java.util.Locale

/** How many workouts a playlist's page shows side by side. */
private const val ACROSS = 5

// The app's words are English, so its dates are too.
private val dayAndMonth = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)

/** A small square per workout, oldest first, read out as their totals. */
@Composable
fun HeatSquares(workouts: List<DayWorkout>, modifier: Modifier = Modifier) {
    val totals = workouts.joinToString("; ") { volumeKgText(it.volumeGrams) }
    val description = stringResource(R.string.recent_totals, totals)
    Row(
        modifier = modifier.clearAndSetSemantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        workouts.forEach {
            Box(
                Modifier
                    .size(22.dp)
                    .background(heatColor(it.level), RoundedCornerShape(6.dp))
            )
        }
    }
}

/** A playlist's usual and best, then its latest workouts with their totals and days. */
@Composable
fun RecentTotals(record: PlaylistRecord, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        val best = volumeKgText(record.bestGrams)
        Text(
            text = record.usualGrams
                ?.let { stringResource(R.string.usual_and_best, volumeKgText(it), best) }
                ?: stringResource(R.string.best_without_usual, best),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val shown = record.recent.takeLast(ACROSS)
            shown.forEach { Workout(it, Modifier.weight(1f)) }
            // Fewer than five keep the same width, from the left.
            repeat(ACROSS - shown.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun Workout(workout: DayWorkout, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(52.dp)
                .background(heatColor(workout.level), RoundedCornerShape(13.dp))
        )
        Text(
            text = volumeKgText(workout.volumeGrams),
            style = MaterialTheme.typography.labelLarge
        )
        Text(
            text = dayAndMonth.format(workout.date),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
