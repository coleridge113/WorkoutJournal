package com.luna.workoutjournal.ui.history

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.luna.workoutjournal.R
import com.luna.workoutjournal.domain.MuscleWeeks
import com.luna.workoutjournal.domain.WEEKS_SHOWN
import com.luna.workoutjournal.domain.barHeights
import com.luna.workoutjournal.ui.components.DrawnRow
import com.luna.workoutjournal.ui.components.muscleLabel
import com.luna.workoutjournal.ui.theme.Control
import com.luna.workoutjournal.ui.theme.FieldOutline
import com.luna.workoutjournal.ui.theme.TextSecondary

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

    DrawnRow(
        title = name,
        subtitle = lastWeek,
        value = thisWeek,
        modifier = modifier.clearAndSetSemantics { contentDescription = spoken }
    ) {
        Bars(weeks.sets, most)
    }
}

/** A bar a week, the oldest on the left; a week without sets is a thin line. */
@Composable
private fun Bars(sets: List<Int>, most: Int) {
    // A 320 dp screen needs the room for "Quadriceps" and "Hamstrings".
    val screen = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() }
    Canvas(Modifier.size(width = if (screen < 360.dp) 72.dp else 110.dp, height = 44.dp)) {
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
