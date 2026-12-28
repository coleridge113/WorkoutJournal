package com.luna.workoutjournal.ui.history

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luna.workoutjournal.R
import com.luna.workoutjournal.domain.LiftTrend
import com.luna.workoutjournal.domain.amountText
import com.luna.workoutjournal.domain.chartPoints
import com.luna.workoutjournal.ui.components.LocalWeightUnit
import com.luna.workoutjournal.ui.components.withUnit
import com.luna.workoutjournal.ui.theme.Control
import com.luna.workoutjournal.ui.theme.archivo
import kotlin.math.abs

/** The latest session's best set: its weight, or its reps with no weight anywhere. */
@Composable
private fun valueText(lift: LiftTrend): String {
    val latest = lift.values.last()
    if (lift.countsReps) {
        return pluralStringResource(R.plurals.lift_reps, latest.toInt(), latest.toInt())
    }
    val weight = withUnit(amountText(latest, LocalWeightUnit.current))
    return if (lift.addedToBodyWeight) stringResource(R.string.lift_added, weight) else weight
}

/** The latest session against the oldest shown. */
@Composable
private fun changeText(lift: LiftTrend): String {
    val change = lift.change ?: return stringResource(R.string.lift_first_session)
    val size = abs(change)
    return when {
        change == 0L -> stringResource(R.string.lift_no_change)

        lift.countsReps -> pluralStringResource(
            if (change > 0) R.plurals.lift_up_reps else R.plurals.lift_down_reps,
            size.toInt(),
            size.toInt()
        )

        else -> stringResource(
            if (change > 0) R.string.lift_up else R.string.lift_down,
            withUnit(amountText(size, LocalWeightUnit.current))
        )
    }
}

/** One exercise, read out as one sentence. */
@Composable
internal fun LiftRow(trend: LiftTrend, onClick: () -> Unit, modifier: Modifier = Modifier) {
    // As shown, so the value, the change and the line agree.
    val lift = trend.shownIn(LocalWeightUnit.current)
    val value = valueText(lift)
    val change = changeText(lift)
    val sessions = lift.values.size
    val spokenChange =
        if (lift.change == null) {
            change.lowercase()
        } else {
            pluralStringResource(
                R.plurals.lift_over_sessions,
                sessions,
                change.lowercase(),
                sessions
            )
        }
    val spoken = listOf(lift.name, value, spokenChange).joinToString(", ")

    // The click is set outside, so the one sentence below doesn't swallow it.
    Column(
        modifier
            .clickable(role = Role.Button, onClick = onClick)
            .clearAndSetSemantics { contentDescription = spoken }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 80.dp)
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(text = lift.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = change,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Line(lift.values)
            Text(
                text = value,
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

/** The sessions oldest to latest, with a dot on the latest. */
@Composable
private fun Line(values: List<Long>) {
    Canvas(Modifier.size(width = 110.dp, height = 44.dp)) {
        // Kept this far in, so neither the dot nor the line is cut off.
        val dot = 4.5.dp.toPx()
        val points = chartPoints(values).map {
            Offset(
                x = dot + it.x * (size.width - 2 * dot),
                y = size.height - dot - it.y * (size.height - 2 * dot)
            )
        }
        val path = Path()
        points.forEachIndexed { index, point ->
            if (index == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
        }
        drawPath(
            path = path,
            color = Color.White,
            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawCircle(Color.White, radius = dot, center = points.last())
    }
}
