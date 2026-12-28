package com.luna.workoutjournal.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.luna.workoutjournal.R
import com.luna.workoutjournal.domain.DayLine
import com.luna.workoutjournal.ui.components.usualText
import com.luna.workoutjournal.ui.components.volumeWithUnit
import com.luna.workoutjournal.ui.components.weekdayAndDate
import com.luna.workoutjournal.ui.components.withNewBest
import com.luna.workoutjournal.ui.theme.Control
import java.time.LocalDate

private val QuietPlus = Color(0xFF8F8F8F)
private val PlusSize = 48.dp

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

/**
 * What happened on the tapped day. A day before [today] also offers [onAdd], to
 * add a workout that wasn't logged.
 */
@Composable
fun DayDetails(
    lines: List<DayLine>,
    date: LocalDate,
    today: LocalDate,
    onOpenWorkout: (String) -> Unit,
    onAdd: (LocalDate) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        HorizontalDivider(color = Control)
        Column(
            modifier = Modifier.heightIn(min = 44.dp),
            // Small, as each finished line is already a button of its own height.
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            val past = date < today
            lines.forEachIndexed { place, line ->
                val words = words(line, date)
                val add: (@Composable () -> Unit)? =
                    when {
                        !past -> null

                        line == DayLine.Rest -> {
                            { AddFirst { onAdd(date) } }
                        }

                        // One for the day, beside its first workout.
                        line is DayLine.Done && place == 0 -> {
                            { AddAnother(date) { onAdd(date) } }
                        }

                        // The plus's room, so the volumes line up.
                        line is DayLine.Done -> {
                            { Spacer(Modifier.width(PlusSize)) }
                        }

                        else -> null
                    }
                Line(words, onOpenWorkout, add)
            }
        }
    }
}

/** A day's title and note, opening its workout if it has one, then what [add] offers. */
@Composable
private fun Line(words: DayWords, onOpenWorkout: (String) -> Unit, add: (@Composable () -> Unit)?) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        val opens = words.workoutId?.let { id ->
            Modifier
                .clickable(role = Role.Button) { onOpenWorkout(id) }
                .heightIn(min = 44.dp)
        } ?: Modifier.semantics(mergeDescendants = true) {}
        Column(
            modifier = Modifier
                .weight(1f)
                .then(opens),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(
                    text = words.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                words.volume?.let {
                    Text(text = it, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                }
            }
            Text(
                text = words.note,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        add?.invoke()
    }
}

/** A tap area 48 high that takes only the line's 44, reaching over it and under. */
private fun Modifier.overLine() = layout { measurable, constraints ->
    val over = 2.dp.roundToPx()
    val placeable = measurable.measure(constraints)
    layout(placeable.width, placeable.height - over * 2) { placeable.place(0, -over) }
}

/** On a day with nothing. */
@Composable
private fun AddFirst(onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .overLine()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(start = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_add),
            contentDescription = null,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = stringResource(R.string.past_add_title),
            style = MaterialTheme.typography.labelLarge
        )
    }
}

/** Quieter, on a day that has a workout already. */
@Composable
private fun AddAnother(date: LocalDate, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        // The plus lines up with the edge of the page's content.
        modifier = Modifier
            .offset(x = 12.dp)
            .overLine()
            .size(PlusSize)
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_add_thin),
            contentDescription =
                stringResource(R.string.past_add_another, weekdayAndDate.format(date)),
            tint = QuietPlus
        )
    }
}
