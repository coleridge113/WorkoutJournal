package com.luna.workoutjournal.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.luna.workoutjournal.R
import com.luna.workoutjournal.domain.DayLine
import com.luna.workoutjournal.ui.components.usualText
import com.luna.workoutjournal.ui.components.volumeWithUnit
import com.luna.workoutjournal.ui.components.weekdayAndDate
import com.luna.workoutjournal.ui.components.withNewBest
import com.luna.workoutjournal.ui.theme.Control
import java.time.LocalDate

/** A day's line in words, as it is shown and as its square says it. */
internal data class DayWords(
    val title: String,
    val note: String,
    val volume: String?,
    /** Of a finished workout, which its line opens. */
    val workoutId: String? = null
) {
    val spoken: String
        get() = listOfNotNull(title, note, volume).joinToString(", ")
}

@Composable
internal fun words(line: DayLine, date: LocalDate): DayWords {
    val day = weekdayAndDate.format(date)
    return when (line) {
        is DayLine.Done -> DayWords(
            title = line.workout.playlistName,
            note = doneNote(day, line),
            volume = volumeWithUnit(line.workout.volumeGrams),
            workoutId = line.workout.id
        )

        DayLine.Rest -> DayWords(stringResource(R.string.day_rest), day, null)

        DayLine.TodayEmpty -> today(stringResource(R.string.day_nothing_logged, day))

        DayLine.TodayUnknown -> today(day)

        DayLine.TodayUnfinished -> today(stringResource(R.string.day_not_finished, day))

        DayLine.Ahead -> DayWords(day, stringResource(R.string.day_ahead), null)
    }
}

@Composable
private fun today(note: String) = DayWords(stringResource(R.string.day_today), note, null)

@Composable
private fun doneNote(day: String, line: DayLine.Done): String {
    // Without a usual there is only the date.
    val compared = usualText(line.comparison) ?: return day
    val note = stringResource(R.string.day_compared, day, compared)
    return withNewBest(note, line.newBest)
}

/** What happened on the tapped day. */
@Composable
fun DayDetails(
    lines: List<DayLine>,
    date: LocalDate,
    onOpenWorkout: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        HorizontalDivider(color = Control)
        Column(
            modifier = Modifier.heightIn(min = 44.dp),
            // Small, as each finished line is already a button of its own height.
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            lines.forEach { Line(words(it, date), onOpenWorkout) }
        }
    }
}

@Composable
private fun Line(words: DayWords, onOpenWorkout: (String) -> Unit) {
    val opens = words.workoutId?.let { id ->
        Modifier
            .clickable(role = Role.Button) { onOpenWorkout(id) }
            .heightIn(min = 44.dp)
    } ?: Modifier.semantics(mergeDescendants = true) {}
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(opens),
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(text = words.title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = words.note,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        words.volume?.let {
            Text(text = it, style = MaterialTheme.typography.titleMedium, maxLines = 1)
        }
    }
}
