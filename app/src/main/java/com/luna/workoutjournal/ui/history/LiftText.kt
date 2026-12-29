package com.luna.workoutjournal.ui.history

import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalResources
import com.luna.workoutjournal.R
import com.luna.workoutjournal.domain.BestReps
import com.luna.workoutjournal.domain.Grouping
import com.luna.workoutjournal.domain.LiftHistory
import com.luna.workoutjournal.domain.LiftHistorySet
import com.luna.workoutjournal.domain.LiftSession
import com.luna.workoutjournal.domain.Weight
import com.luna.workoutjournal.domain.WeightBox
import com.luna.workoutjournal.domain.WeightUnit
import com.luna.workoutjournal.domain.amountText
import com.luna.workoutjournal.domain.estimateAmount
import com.luna.workoutjournal.domain.formatWeight
import com.luna.workoutjournal.domain.isMixed
import com.luna.workoutjournal.domain.other
import com.luna.workoutjournal.domain.part
import com.luna.workoutjournal.ui.components.dayAndMonth
import com.luna.workoutjournal.ui.components.markedWeight
import com.luna.workoutjournal.ui.components.monthAndYear
import com.luna.workoutjournal.ui.components.monthCaption
import com.luna.workoutjournal.ui.components.workoutDate
import com.luna.workoutjournal.ui.workout.ResourceSetWords
import com.luna.workoutjournal.ui.workout.SetWords
import com.luna.workoutjournal.ui.workout.setText
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

/** The words the lift page is written with, so tests can write it without Android. */
interface LiftWords : SetWords {
    /** A weight on top of the body's, as "+10 kg". */
    fun added(weight: String): String

    fun bodyWeight(): String

    fun reps(count: Int): String

    /** The two parts of a mixed weight, as "55 kg + 45 lb". */
    fun bothParts(first: String, second: String): String

    /** A marked total with its parts, as "75.41* = 55 kg + 45 lb". */
    fun totalParts(total: String, parts: String): String

    fun oneSession(date: String): String

    fun sessionsSince(count: Int, month: String): String

    fun up(amount: String): String

    fun down(amount: String): String

    fun noChange(): String

    fun inThreeMonths(): String

    fun since(date: String): String

    fun period(change: String, period: String): String

    fun point(date: String, figures: String): String

    fun withEstimate(set: String, estimate: String): String

    fun estimateSubject(): String

    fun repsSubject(): String

    fun sessions(count: Int): String

    fun chartLabel(subject: String, sessions: String, change: String, best: String): String
}

private val dayMonthAndYear = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

/** "28 sessions since March 2026", or one session's day. */
fun sessionCountText(history: LiftHistory, today: LocalDate, words: LiftWords): String {
    val sessions = history.sessions
    val first = sessions.first().date
    return if (sessions.size == 1) {
        words.oneSession(workoutDate(first, today))
    } else {
        words.sessionsSince(sessions.size, monthAndYear.format(first))
    }
}

/** The set with the highest estimate, or the most reps. */
fun bestSetText(history: LiftHistory, unit: WeightUnit, words: LiftWords): String =
    figureText(history, history.best.set, unit, words)

/** A set as the page's figures write it: with its unit, or as reps where those count. */
private fun figureText(
    history: LiftHistory,
    set: LiftHistorySet,
    unit: WeightUnit,
    words: LiftWords
): String {
    val weight = words.withUnit(markedWeight(set.weight, unit), unit)
    return when {
        history.countsReps -> words.reps(set.reps)
        set.sharePercent == 0 -> words.weighted(weight, set.reps)
        set.weight.grams == 0L -> words.body(set.reps)
        else -> words.weighted(words.added(weight), set.reps)
    }
}

/** A mixed weight's parts, the one in [unit] first, leaving out a 0; null if not mixed. */
fun partsText(weight: Weight, unit: WeightUnit, words: LiftWords): String? {
    if (!weight.isMixed(unit)) return null
    return listOf(unit, unit.other)
        .map { it to weight.part(WeightBox(it, unit, null)) }
        .filter { (_, grams) -> grams > 0 }
        .map { (partUnit, grams) -> words.withUnit(formatWeight(grams, partUnit), partUnit) }
        .reduce(words::bothParts)
}

/** Whether any set the chart can stand on is mixed. */
fun hasMixed(history: LiftHistory, unit: WeightUnit): Boolean =
    history.compared.any { session -> session.sets.any { it.weight.isMixed(unit) } }

/** The parts of a tapped point's set. */
fun pointPartsText(
    history: LiftHistory,
    session: LiftSession,
    unit: WeightUnit,
    words: LiftWords
): String? = partsText(history.bestSet(session).weight, unit, words)

/** One line for each different mix a session was lifted with. */
fun sessionPartsTexts(session: LiftSession, unit: WeightUnit, words: LiftWords): List<String> =
    session.sets.mapNotNull { set ->
        partsText(set.weight, unit, words)?.let {
            words.totalParts(markedWeight(set.weight, unit), it)
        }
    }.distinct()

/** An estimate as shown, with a "+" when it is on top of body weight. */
fun estimateWeight(grams: Long, onBody: Boolean, unit: WeightUnit, words: LiftWords): String {
    val weight = words.withUnit(amountText(estimateAmount(grams, unit), unit), unit)
    return if (onBody) words.added(weight) else weight
}

/** The estimated one-rep max of the best set, or null for a lift that counts reps. */
fun estimateText(history: LiftHistory, unit: WeightUnit, words: LiftWords): String? {
    if (history.countsReps) return null
    val set = history.best.set
    return estimateWeight(set.estimateGrams, set.sharePercent > 0, unit, words)
}

/** "Up 6.5 kg in 3 months", or null with one session. */
fun changeText(
    history: LiftHistory,
    unit: WeightUnit,
    today: LocalDate,
    words: LiftWords
): String? {
    val change = history.change() ?: return null
    val size = abs(change.amount)
    val shown = if (history.countsReps) size else estimateAmount(size, unit)
    val direction =
        when {
            shown == 0L -> words.noChange()

            else -> {
                val amount =
                    if (history.countsReps) {
                        words.reps(shown.toInt())
                    } else {
                        words.withUnit(amountText(shown, unit), unit)
                    }
                if (change.amount > 0) words.up(amount) else words.down(amount)
            }
        }
    val since = change.since
    val period =
        if (since == null) {
            words.inThreeMonths()
        } else {
            words.since(sinceText(since, history.sessions.last().date, today))
        }
    return words.period(direction, period)
}

/** The month compared with, or its day when the latest session is in that month too. */
private fun sinceText(since: LocalDate, latest: LocalDate, today: LocalDate): String = when {
    YearMonth.from(since) != YearMonth.from(latest) -> monthCaption(YearMonth.from(since), today)
    since.year == today.year -> dayAndMonth.format(since)
    else -> dayMonthAndYear.format(since)
}

/** A tapped point, as "Sat 17 Oct: 67.5 kg × 7, estimate 83.5 kg". */
fun pointText(
    history: LiftHistory,
    session: LiftSession,
    unit: WeightUnit,
    today: LocalDate,
    words: LiftWords
): String {
    val set = history.bestSet(session)
    val figure = figureText(history, set, unit, words)
    val figures =
        if (history.countsReps) {
            figure
        } else {
            val estimate = estimateWeight(set.estimateGrams, set.sharePercent > 0, unit, words)
            words.withEstimate(figure, estimate)
        }
    return words.point(workoutDate(session.date, today), figures)
}

/** What the chart says as a whole; only for a lift with two sessions or more. */
fun chartLabel(history: LiftHistory, unit: WeightUnit, today: LocalDate, words: LiftWords): String =
    words.chartLabel(
        if (history.countsReps) words.repsSubject() else words.estimateSubject(),
        words.sessions(history.compared.size),
        changeText(history, unit, today, words).orEmpty().replaceFirstChar { it.lowercase() },
        estimateText(history, unit, words) ?: bestSetText(history, unit, words)
    )

/** Why there is no chart yet: under two [LiftHistory.compared] sessions. */
@StringRes
fun chartStartsNote(history: LiftHistory): Int = if (history.sessions.size < 2) {
    R.string.lift_chart_starts
} else {
    R.string.lift_chart_starts_body_weight
}

/** What the chart plots, under the heading. */
@StringRes
fun chartCaption(history: LiftHistory, grouping: Grouping): Int {
    val reps = history.countsReps
    return when (grouping) {
        Grouping.EACH -> if (reps) R.string.lift_reps_each else R.string.lift_estimate_each
        Grouping.WEEK -> if (reps) R.string.lift_reps_week else R.string.lift_estimate_week
        Grouping.MONTH -> if (reps) R.string.lift_reps_month else R.string.lift_estimate_month
    }
}

/** The weight of a row of best reps. */
fun repsWeightText(row: BestReps, unit: WeightUnit, words: LiftWords): String {
    val weight = words.withUnit(amountText(row.amount, unit), unit)
    return when {
        !row.onBody -> weight
        row.amount == 0L -> words.bodyWeight()
        else -> words.added(weight)
    }
}

/** A session's sets, as Workout detail writes each, breaking only between them. */
fun sessionSetsText(session: LiftSession, unit: WeightUnit, words: LiftWords): String =
    session.sets.joinToString(", ") {
        setText(it.weight, it.reps, it.sharePercent, unit, unit, words).replace(' ', '\u00A0')
    }

@Composable
fun liftWords(): LiftWords = ResourceLiftWords(LocalResources.current)

private class ResourceLiftWords(private val resources: Resources) :
    LiftWords,
    SetWords by ResourceSetWords(resources) {
    override fun added(weight: String) = resources.getString(R.string.lift_added, weight)

    override fun bodyWeight() = resources.getString(R.string.body_weight)

    override fun reps(count: Int) = resources.getQuantityString(R.plurals.lift_reps, count, count)

    override fun bothParts(first: String, second: String) =
        resources.getString(R.string.lift_both_parts, first, second)

    override fun totalParts(total: String, parts: String) =
        resources.getString(R.string.lift_total_parts, total, parts)

    override fun oneSession(date: String) = resources.getString(R.string.lift_one_session, date)

    override fun sessionsSince(count: Int, month: String) =
        resources.getString(R.string.lift_sessions_since, count, month)

    override fun up(amount: String) = resources.getString(R.string.lift_up, amount)

    override fun down(amount: String) = resources.getString(R.string.lift_down, amount)

    override fun noChange() = resources.getString(R.string.lift_no_change)

    override fun inThreeMonths() = resources.getString(R.string.lift_in_three_months)

    override fun since(date: String) = resources.getString(R.string.lift_since, date)

    override fun period(change: String, period: String) =
        resources.getString(R.string.lift_change_period, change, period)

    override fun point(date: String, figures: String) =
        resources.getString(R.string.lift_point, date, figures)

    override fun withEstimate(set: String, estimate: String) =
        resources.getString(R.string.lift_with_estimate, set, estimate)

    override fun estimateSubject() = resources.getString(R.string.lift_estimate)

    override fun repsSubject() = resources.getString(R.string.lift_reps_subject)

    override fun sessions(count: Int) =
        resources.getQuantityString(R.plurals.lift_session_count, count, count)

    override fun chartLabel(subject: String, sessions: String, change: String, best: String) =
        resources.getString(R.string.lift_chart_label, subject, sessions, change, best)
}
