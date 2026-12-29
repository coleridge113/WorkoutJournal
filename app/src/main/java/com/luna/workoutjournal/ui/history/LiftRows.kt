package com.luna.workoutjournal.ui.history

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import com.luna.workoutjournal.R
import com.luna.workoutjournal.domain.LiftTrend
import com.luna.workoutjournal.domain.WeightUnit
import com.luna.workoutjournal.domain.amountText
import com.luna.workoutjournal.domain.chartPoints
import com.luna.workoutjournal.ui.components.DrawnRow
import com.luna.workoutjournal.ui.components.LocalWeightUnit
import com.luna.workoutjournal.ui.components.orApp
import com.luna.workoutjournal.ui.components.withUnit
import kotlin.math.abs

/** The latest session's best set: its weight, or its reps with no weight anywhere. */
@Composable
private fun valueText(lift: LiftTrend): String {
    val latest = lift.values.last()
    if (lift.countsReps) {
        return pluralStringResource(R.plurals.lift_reps, latest.toInt(), latest.toInt())
    }
    val weight = withUnit(amountText(latest, lift.unit.orApp()), lift.unit)
    return if (lift.addedToBodyWeight) stringResource(R.string.lift_added, weight) else weight
}

/** The latest session against the oldest shown. */
@Composable
private fun changeText(lift: LiftTrend): String {
    // Weights that used body weight otherwise say nothing about each other.
    val change = lift.change
        ?: return if (lift.otherKindLeftOut) "" else stringResource(R.string.lift_first_session)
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
            withUnit(amountText(size, lift.unit.orApp()), lift.unit)
        )
    }
}

/** In the unit its row is written in. */
internal fun LiftTrend.asRow(appUnit: WeightUnit) = shownIn(unit.orApp(appUnit))

/** One exercise, read out as one sentence. */
@Composable
internal fun LiftRow(trend: LiftTrend, onClick: () -> Unit, modifier: Modifier = Modifier) {
    // As shown, so the value, the change and the line agree.
    val lift = trend.asRow(LocalWeightUnit.current)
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
    val spoken = listOf(lift.name, value, spokenChange)
        .filter { it.isNotEmpty() }
        .joinToString(", ")

    // The click is set outside, so the one sentence below doesn't swallow it.
    DrawnRow(
        title = lift.name,
        subtitle = change,
        value = value,
        modifier = modifier
            .clickable(role = Role.Button, onClick = onClick)
            .clearAndSetSemantics { contentDescription = spoken }
    ) {
        Line(lift.values)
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
