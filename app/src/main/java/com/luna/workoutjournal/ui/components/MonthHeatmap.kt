package com.luna.workoutjournal.ui.components

import android.animation.ValueAnimator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.luna.workoutjournal.R
import com.luna.workoutjournal.domain.DaySquare
import com.luna.workoutjournal.domain.DayTime
import com.luna.workoutjournal.domain.HeatLevel
import com.luna.workoutjournal.domain.MonthGrid
import com.luna.workoutjournal.domain.volumeKgText
import com.luna.workoutjournal.ui.theme.Background
import com.luna.workoutjournal.ui.theme.Outline
import com.luna.workoutjournal.ui.theme.TextPrimary
import com.luna.workoutjournal.ui.theme.heatColor
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.sin

/** The outlined day warms up from [from], null being an empty square, to its own level. */
data class WarmUp(val from: HeatLevel?)

private const val WARM_UP_MILLIS = 1_400
private const val WARM_UP_DELAY_MILLIS = 300
private const val GROWTH = 0.18f

// CSS ease-out.
private val EaseOut = CubicBezierEasing(0f, 0f, 0.58f, 1f)

// The app's words are English, so its dates are too.
private val dayDate = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)

/** A month of squares in weeks, with [outlined] ringed in white. */
@Composable
fun MonthHeatmap(
    grid: MonthGrid,
    outlined: LocalDate,
    modifier: Modifier = Modifier,
    warmUp: WarmUp? = null
) {
    val cells: List<DaySquare?> = List(grid.blanks) { null } + grid.days
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        cells.chunked(7).forEach { week ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(7) { place ->
                    val day = week.getOrNull(place)
                    val cell = Modifier
                        .weight(1f)
                        .height(40.dp)
                    if (day == null) {
                        Spacer(cell)
                    } else {
                        val ringed = day.date == outlined
                        Square(day, ringed, warmUp.takeIf { ringed }, cell)
                    }
                }
            }
        }
    }
}

@Composable
private fun Square(day: DaySquare, outlined: Boolean, warmUp: WarmUp?, modifier: Modifier) {
    // Saved, so it plays once: not again after a rotation or coming back.
    var played by rememberSaveable { mutableStateOf(false) }
    val progress = remember {
        val animate = warmUp != null && !played && ValueAnimator.areAnimatorsEnabled()
        Animatable(if (animate) 0f else 1f)
    }
    LaunchedEffect(Unit) {
        if (warmUp != null) played = true
        if (progress.value < 1f) {
            progress.animateTo(1f, tween(WARM_UP_MILLIS, WARM_UP_DELAY_MILLIS, EaseOut))
        }
    }
    val description = day.description()
    Spacer(
        modifier
            .then(
                if (description == null) {
                    Modifier
                } else {
                    Modifier.semantics {
                        role = Role.Image
                        contentDescription = description
                    }
                }
            )
            .drawBehind { drawDay(day, outlined, warmUp, progress.value) }
    )
}

private fun DrawScope.drawDay(day: DaySquare, outlined: Boolean, warmUp: WarmUp?, progress: Float) {
    val level = day.level
    // Grows to its largest halfway through.
    val growth = if (progress < 1f) 1f + GROWTH * sin(progress * PI).toFloat() else 1f
    scale(growth) {
        val corner = CornerRadius(10.dp.toPx())
        if (level != null) {
            // Each level from where it starts up to its own, evenly spread.
            val colors =
                if (warmUp == null) {
                    listOf(heatColor(level))
                } else {
                    listOf(warmUp.from?.let(::heatColor) ?: Background) +
                        HeatLevel.entries
                            .filter { it <= level && (warmUp.from == null || it > warmUp.from) }
                            .map(::heatColor)
                }
            val at = progress * (colors.size - 1)
            val index = at.toInt().coerceIn(0, colors.lastIndex)
            val next = (index + 1).coerceAtMost(colors.lastIndex)
            drawRoundRect(lerp(colors[index], colors[next], at - index), cornerRadius = corner)
        }
        when {
            outlined -> outline(TextPrimary, 2.5.dp, corner)

            level == null -> outline(
                Outline,
                1.5.dp,
                corner,
                if (day.time == DayTime.FUTURE) {
                    PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))
                } else {
                    null
                }
            )
        }
    }
}

/** A line drawn just inside the square's edge. */
private fun DrawScope.outline(
    color: Color,
    width: Dp,
    corner: CornerRadius,
    dashes: PathEffect? = null
) {
    val line = width.toPx()
    drawRoundRect(
        color = color,
        topLeft = Offset(line / 2, line / 2),
        size = Size(size.width - line, size.height - line),
        cornerRadius = CornerRadius(corner.x - line / 2),
        style = Stroke(line, pathEffect = dashes)
    )
}

/** Null for a day without workouts, which says nothing. */
@Composable
private fun DaySquare.description(): String? {
    if (workouts.isEmpty()) return null
    val spoken = workouts.map {
        stringResource(R.string.day_workout, it.playlistName, volumeKgText(it.volumeGrams))
    }
    return (listOf(dayDate.format(date)) + spoken).joinToString(". ")
}
