package com.luna.workoutjournal.ui.history

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luna.workoutjournal.R
import com.luna.workoutjournal.domain.MuscleWeeks
import com.luna.workoutjournal.domain.WEEKS_SHOWN
import com.luna.workoutjournal.domain.barHeights
import com.luna.workoutjournal.ui.playlists.muscleLabel
import com.luna.workoutjournal.ui.theme.Control
import com.luna.workoutjournal.ui.theme.FieldOutline
import com.luna.workoutjournal.ui.theme.TextSecondary
import com.luna.workoutjournal.ui.theme.archivo

/**
 * One muscle's eight weeks, read out as one sentence. [most] is the count that
 * fills the height, the same for every row.
 */
@Composable
internal fun MuscleRow(weeks: MuscleWeeks, most: Int, modifier: Modifier = Modifier) {
    val name = muscleLabel(weeks.muscle)
    val lastWeek = stringResource(R.string.muscle_last_week, weeks.lastWeek)
    val thisWeek = pluralStringResource(R.plurals.plan_sets, weeks.thisWeek, weeks.thisWeek)
    val spoken =
        stringResource(
            R.string.muscle_spoken,
            name,
            pluralStringResource(R.plurals.muscle_this_week, weeks.thisWeek, weeks.thisWeek),
            lastWeek,
            weeks.sets.dropLast(2).asReversed().joinToString(", ")
        )

    Column(modifier.clearAndSetSemantics { contentDescription = spoken }) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 80.dp)
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(text = name, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = lastWeek,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Bars(weeks.sets, most)
            Text(
                text = thisWeek,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = archivo(800, 100f),
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 19.sp
                ),
                textAlign = TextAlign.End,
                maxLines = 1,
                modifier = Modifier.widthIn(min = 74.dp)
            )
        }
        HorizontalDivider(color = Control)
    }
}

/** A bar a week, the oldest on the left; a week without sets is a thin line. */
@Composable
private fun Bars(sets: List<Int>, most: Int) {
    Canvas(Modifier.size(width = 110.dp, height = 44.dp)) {
        val gap = 4.dp.toPx()
        val width = (size.width - gap * (WEEKS_SHOWN - 1)) / WEEKS_SHOWN
        barHeights(sets, most).forEachIndexed { week, share ->
            val none = sets[week] == 0
            val height =
                if (none) 2.dp.toPx() else (share * size.height).coerceAtLeast(4.dp.toPx())
            val color =
                when {
                    none -> Control
                    week == sets.lastIndex -> TextSecondary
                    else -> FieldOutline
                }
            drawRect(
                color = color,
                topLeft = Offset(week * (width + gap), size.height - height),
                size = Size(width, height)
            )
        }
    }
}
