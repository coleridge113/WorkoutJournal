package com.luna.workoutjournal.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor

private const val MOST_POINTS = 60
private const val MOST_WEEKS = 60
private const val MOST_GUIDES = 3
private const val MOST_MONTH_LABELS = 4
private val guideSteps = listOf(1, 2, 5, 10, 20, 50, 100, 200, 500)

/** More than saving in whole grams can move a shown value. */
private const val SAVED_ERROR = 0.01

/** What one point of the chart stands for. */
enum class Grouping {
    EACH,
    WEEK,
    MONTH
}

data class PlottedPoint(val session: LiftSession, val value: Long)

data class Plotted(val points: List<PlottedPoint>, val grouping: Grouping)

/**
 * Every session, or with more than 60 the best of each week, or of each month if
 * the first to the latest touches more than 60 weeks.
 */
fun plotted(history: LiftHistory): Plotted {
    val sessions = history.sessions
    val weeks = ChronoUnit.WEEKS.between(week(sessions.first()), week(sessions.last())) + 1
    val grouping =
        when {
            sessions.size <= MOST_POINTS -> Grouping.EACH
            weeks <= MOST_WEEKS -> Grouping.WEEK
            else -> Grouping.MONTH
        }
    val shown =
        when (grouping) {
            Grouping.EACH -> sessions

            Grouping.WEEK -> sessions.groupBy(::week).values.map(history::bestOf)

            Grouping.MONTH ->
                sessions.groupBy { YearMonth.from(it.date) }.values.map(history::bestOf)
        }
    return Plotted(shown.map { PlottedPoint(it, history.value(it)) }, grouping)
}

/** The Sunday its week starts on, as on Home. */
private fun week(session: LiftSession): LocalDate =
    session.date.with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY))

/**
 * Where each date sits from left, 0, to right, 1, by the days between. All on one
 * day they are spread evenly, and a lone one is on the right.
 */
fun places(dates: List<LocalDate>): List<Float> {
    if (dates.size < 2) return dates.map { 1f }
    val first = dates.first()
    return if (first == dates.last()) {
        dates.indices.map { it.toFloat() / dates.lastIndex }
    } else {
        dates.map { place(it, first, dates.last()) }
    }
}

private fun place(date: LocalDate, first: LocalDate, last: LocalDate): Float =
    ChronoUnit.DAYS.between(first, date).toFloat() / ChronoUnit.DAYS.between(first, last)

/** The values at the foot and the top of the plot, and those with a guide line. */
data class ChartScale(val bottom: Double, val top: Double, val guides: List<Double>) {
    /** From 0 at the bottom to 1 at the top; with all values equal, on the top. */
    fun place(value: Double): Float =
        if (top == bottom) 1f else ((value - bottom) / (top - bottom)).toFloat()
}

/**
 * The best on top and the lowest at the bottom, with up to three round guides at
 * least [clear] of the [plotHeight] under the top. The values are as shown, not
 * grams, and not empty.
 */
fun chartScale(values: List<Double>, plotHeight: Float, clear: Float): ChartScale {
    val lowest = values.min()
    val top = values.max()
    if (lowest == top) return ChartScale(lowest, top, emptyList())
    val highest = top - (top - lowest) * clear / plotHeight
    var guides = emptyList<Double>()
    for (step in guideSteps) {
        val first = ceil((lowest - SAVED_ERROR) / step).toLong()
        val last = floor(highest / step).toLong()
        guides = (first..last).map { it.toDouble() * step }
        if (guides.size <= MOST_GUIDES) break
    }
    if (guides.isEmpty()) {
        val under = floor(lowest)
        return ChartScale(under, top, listOf(under))
    }
    return ChartScale(lowest, top, guides.take(MOST_GUIDES))
}

data class AxisLabel(val text: String, val place: Float)

/** The months to label, and the first and last dates for when those don't do. */
data class AxisLabels(val months: List<AxisLabel>, val dates: List<AxisLabel>)

private val month = DateTimeFormatter.ofPattern("MMM", Locale.ENGLISH)
private val monthAndYear = DateTimeFormatter.ofPattern("MMM yy", Locale.ENGLISH)
private val day = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
private val dayAndYear = DateTimeFormatter.ofPattern("d MMM yy", Locale.ENGLISH)

/**
 * The first month, then every 1, 2, 3, 4, 6, 12, 24… months, the smallest that
 * gives at most four. Years are added once there are two.
 */
fun monthLabels(first: LocalDate, last: LocalDate): AxisLabels {
    val start = YearMonth.from(first)
    val span = ChronoUnit.MONTHS.between(start, YearMonth.from(last))
    val step =
        (sequenceOf(1L, 2L, 3L, 4L) + generateSequence(6L) { it * 2 })
            .first { span / it < MOST_MONTH_LABELS }
    val oneYear = first.year == last.year
    val months =
        (0..span step step).map { after ->
            val shown = start.plusMonths(after)
            AxisLabel(
                (if (oneYear) month else monthAndYear).format(shown),
                if (after == 0L) 0f else place(shown.atDay(1), first, last)
            )
        }
    val format = if (oneYear) day else dayAndYear
    val dates =
        if (first == last) {
            listOf(AxisLabel(format.format(first), 0f))
        } else {
            listOf(AxisLabel(format.format(first), 0f), AxisLabel(format.format(last), 1f))
        }
    return AxisLabels(months, dates)
}

data class PlacedLabel(val text: String, val left: Float)

/**
 * The months, each centred on its place and kept inside the plot, leaving out any
 * closer than [gap] to the one before. With fewer than two left, the dates.
 */
fun fitLabels(
    labels: AxisLabels,
    width: (String) -> Float,
    gap: Float,
    plotWidth: Float
): List<PlacedLabel> {
    fun placed(label: AxisLabel): PlacedLabel {
        val wide = width(label.text)
        val left = label.place * plotWidth - wide / 2
        return PlacedLabel(label.text, left.coerceIn(0f, (plotWidth - wide).coerceAtLeast(0f)))
    }
    val months = mutableListOf<PlacedLabel>()
    labels.months.forEach {
        val next = placed(it)
        val before = months.lastOrNull()
        if (before == null || next.left >= before.left + width(before.text) + gap) months += next
    }
    return if (months.size < 2) labels.dates.map(::placed) else months
}

/** The index of the place nearest [x], the later on a tie. */
fun nearest(places: List<Float>, x: Float): Int {
    var best = 0
    places.forEachIndexed { index, place ->
        if (abs(place - x) <= abs(places[best] - x)) best = index
    }
    return best
}
