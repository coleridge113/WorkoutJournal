package com.luna.workoutjournal.ui.history

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.luna.workoutjournal.R
import com.luna.workoutjournal.domain.LiftHistory
import com.luna.workoutjournal.domain.Plotted
import com.luna.workoutjournal.domain.WeightUnit
import com.luna.workoutjournal.domain.amountText
import com.luna.workoutjournal.domain.chartScale
import com.luna.workoutjournal.domain.estimateAmount
import com.luna.workoutjournal.domain.fitLabels
import com.luna.workoutjournal.domain.monthLabels
import com.luna.workoutjournal.domain.nearest
import com.luna.workoutjournal.domain.places
import com.luna.workoutjournal.domain.unroundedWeight
import com.luna.workoutjournal.ui.theme.Control
import com.luna.workoutjournal.ui.theme.archivo
import kotlin.math.ceil
import kotlin.math.floor

/** Room for every string of a full chart, so a drag doesn't lay them out again. */
private const val TEXTS_CACHED = 16

/** More points than this and only the latest has a dot. */
private const val MOST_DOTS = 40

// Sizes from the handover and its mockup.
private val HEIGHT = 220.dp

/** Left of this are the numbers. */
private val PLOT_LEFT = 38.dp
private val PLOT_TOP = 22.dp
private val PLOT_BOTTOM = 188.dp

/** The first and last points sit this far inside the plot. */
private val FIRST_INSET = 6.dp
private val LAST_INSET = 7.dp

/** Guide lines stay this far under the Best line. */
private val CLEAR = 20.dp

private val BEST_BASELINE = 15.dp
private val MONTH_BASELINE = 216.dp
private val MONTH_GAP = 8.dp

/**
 * The line over every session, or the best of each week or month. A tap or a
 * sideways drag selects the nearest point by date; up and down is left to the
 * page. [selected] is an index of [plotted]'s points, or null.
 */
@Composable
internal fun LiftChart(
    history: LiftHistory,
    plotted: Plotted,
    unit: WeightUnit,
    selected: Int?,
    onSelect: (Int) -> Unit,
    label: String,
    stateText: String,
    modifier: Modifier = Modifier
) {
    val measurer = rememberTextMeasurer(cacheSize = TEXTS_CACHED)
    val best = stringResource(R.string.lift_chart_best)
    val grey = MaterialTheme.colorScheme.onSurfaceVariant
    val text = MaterialTheme.typography.labelSmall.copy(color = grey)
    val bold = text.copy(
        color = Color.White,
        fontFamily = archivo(700, 100f),
        fontWeight = FontWeight.Bold
    )

    val dates = plotted.points.map { it.session.date }
    val places = remember(plotted) { places(dates) }
    val values =
        remember(plotted, unit) {
            plotted.points.map { shownValue(history, it.value, unit) }
        }
    // Read through state, so the gestures aren't restarted by a new selection.
    val select by rememberUpdatedState(onSelect)
    val current = selected ?: plotted.points.lastIndex

    Canvas(
        modifier
            .fillMaxWidth()
            .height(HEIGHT)
            .pointerInput(places) {
                detectTapGestures(onTap = { select(pointAt(it.x, places)) })
            }
            .pointerInput(places) {
                detectHorizontalDragGestures(
                    onDragStart = { select(pointAt(it.x, places)) }
                ) { change, _ ->
                    change.consume()
                    select(pointAt(change.position.x, places))
                }
            }
            .clearAndSetSemantics {
                contentDescription = label
                stateDescription = stateText
                val last = plotted.points.lastIndex
                progressBarRangeInfo =
                    ProgressBarRangeInfo(
                        current.toFloat(),
                        0f..last.toFloat(),
                        (last - 1).coerceAtLeast(0)
                    )
                setProgress { target ->
                    // Whole points only, and always at least one in the direction asked.
                    val next = if (target > current) ceil(target) else floor(target)
                    select(next.toInt().coerceIn(0, last))
                    true
                }
            }
    ) {
        val scale =
            chartScale(
                values,
                (PLOT_BOTTOM - PLOT_TOP).toPx(),
                CLEAR.toPx()
            )
        val left = PLOT_LEFT.toPx()
        val first = (PLOT_LEFT + FIRST_INSET).toPx()
        val span = size.width - LAST_INSET.toPx() - first
        val top = PLOT_TOP.toPx()
        val bottom = PLOT_BOTTOM.toPx()
        fun y(value: Double) = bottom - scale.place(value) * (bottom - top)
        val points = places.mapIndexed { index, place ->
            Offset(first + place * span, y(values[index]))
        }

        scale.guides.forEach {
            val at = y(it)
            drawLine(Control, Offset(left, at), Offset(size.width, at), 1.dp.toPx())
            label(measurer, it.toLong().toString(), text, 0f, at + 4.5.dp.toPx())
        }
        drawLine(
            color = grey,
            start = Offset(left, top),
            end = Offset(size.width, top),
            strokeWidth = 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 4.dp.toPx()))
        )
        val highest = plotted.points.maxOf { it.value }
        label(measurer, topText(history, highest, unit), bold, 0f, top + 4.5.dp.toPx())
        label(measurer, best, text, left, BEST_BASELINE.toPx())
        fitLabels(
            monthLabels(dates.first(), dates.last()),
            { measurer.measure(it, text).size.width.toFloat() },
            MONTH_GAP.toPx(),
            span
        ).forEach { label(measurer, it.text, text, first + it.left, MONTH_BASELINE.toPx()) }

        val path = Path()
        points.forEachIndexed { index, point ->
            if (index == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
        }
        drawPath(
            path = path,
            color = Color.White,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        if (points.size <= MOST_DOTS) {
            points.forEach { drawCircle(Color.White, radius = 2.75.dp.toPx(), center = it) }
        }
        drawCircle(Color.White, radius = 5.dp.toPx(), center = points.last())

        selected?.let {
            val point = points[it]
            drawLine(
                grey,
                Offset(point.x, top),
                Offset(point.x, bottom + 6.dp.toPx()),
                1.dp.toPx()
            )
            drawCircle(Color.White, radius = 8.dp.toPx(), center = point)
            drawCircle(Color.Black, radius = 4.dp.toPx(), center = point)
        }
    }
}

/** The point nearest by date to [x], in pixels from the chart's left. */
private fun PointerInputScope.pointAt(x: Float, places: List<Float>): Int {
    val first = (PLOT_LEFT + FIRST_INSET).toPx()
    val span = size.width - LAST_INSET.toPx() - first
    return nearest(places, (x - first) / span)
}

/** A point's value in the unit shown, unrounded, or its reps. */
private fun shownValue(history: LiftHistory, value: Long, unit: WeightUnit): Double =
    if (history.countsReps) value.toDouble() else unroundedWeight(value, unit)

/** The number beside the Best line, rounded as estimates are. */
private fun topText(history: LiftHistory, value: Long, unit: WeightUnit): String =
    if (history.countsReps) value.toString() else amountText(estimateAmount(value, unit), unit)

/** Text with its baseline at [baseline]. */
private fun DrawScope.label(
    measurer: TextMeasurer,
    text: String,
    style: TextStyle,
    x: Float,
    baseline: Float
) {
    val layout = measurer.measure(text, style)
    drawText(layout, topLeft = Offset(x, baseline - layout.firstBaseline))
}
