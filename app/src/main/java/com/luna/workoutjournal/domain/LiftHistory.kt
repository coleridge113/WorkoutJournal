package com.luna.workoutjournal.domain

import java.time.LocalDate

/** One working set, with the body weight and share saved with it. */
data class LiftHistorySet(
    val weight: Weight,
    val reps: Int,
    val bodyWeightGrams: Long,
    val sharePercent: Int
) {
    val estimateGrams: Long
        get() = oneRepMaxGrams(weight.grams, reps, bodyWeightGrams, sharePercent)
}

/** A finished workout's sets of one exercise, by set number; never empty. */
data class LiftSession(
    val workoutId: String,
    val date: LocalDate,
    val playlistName: String,
    val sets: List<LiftHistorySet>
)

data class BestSet(val set: LiftHistorySet, val session: LiftSession)

/**
 * The most [reps] done at a weight; [amount] is the weight in [shownAmount], and
 * [weight] the one of the first set that did them.
 */
data class BestReps(val amount: Long, val onBody: Boolean, val reps: Int, val weight: Weight)

/**
 * The exact difference, in grams, or reps for a lift that counts them. [since]
 * is the date compared with; null means three months back.
 */
data class LiftChange(val amount: Long, val since: LocalDate?)

private const val NOW_DAYS = 30L
private const val BEFORE_DAYS = 90L

/** Every session of one exercise, oldest first; never empty. */
data class LiftHistory(
    val name: String,
    val sessions: List<LiftSession>,
    /** The exercise's own; null is the app's. */
    val unit: WeightUnit? = null
) {
    /** No set has any weight, so reps are what is compared. */
    val countsReps: Boolean = sessions.all { session -> session.sets.all { it.weight.grams == 0L } }

    /**
     * What the chart, best set, estimate and change are worked out from: the sets
     * where body weight counts as in the last set of the latest session, and the
     * sessions that have any. Reps compare either way, so all of those count.
     */
    val compared: List<LiftSession> = if (countsReps) {
        sessions
    } else {
        val onBody = countsBodyWeight(sessions.last().sets.last().sharePercent)
        sessions.mapNotNull { session ->
            val sets = session.sets.filter { countsBodyWeight(it.sharePercent) == onBody }
            if (sets.isEmpty()) null else session.copy(sets = sets)
        }
    }

    private fun value(set: LiftHistorySet): Long =
        if (countsReps) set.reps.toLong() else set.estimateGrams

    /** The highest value, then the heavier set, then more reps. */
    private val better =
        compareBy<LiftHistorySet> { value(it) }.thenBy { it.weight.grams }.thenBy { it.reps }

    /** The first of equals. */
    fun bestSet(session: LiftSession): LiftHistorySet = session.sets.maxWith(better)

    /** The session's estimate, or its most reps. */
    fun value(session: LiftSession): Long = value(bestSet(session))

    /** The earliest of equal sessions. */
    fun bestOf(among: List<LiftSession>): LiftSession =
        among.maxWith { one, other -> better.compare(bestSet(one), bestSet(other)) }

    val best: BestSet by lazy { bestOf(compared).let { BestSet(bestSet(it), it) } }

    /** By shown weight, heaviest first; added to body weight after the same without. */
    fun bestReps(unit: WeightUnit): List<BestReps> = sessions.flatMap { it.sets }
        .groupBy { shownAmount(it.weight.grams, unit) to (it.sharePercent > 0) }
        .map { (weight, sets) ->
            val record = sets.maxBy { it.reps }
            BestReps(weight.first, weight.second, record.reps, record.weight)
        }
        .sortedWith(compareByDescending<BestReps> { it.amount }.thenBy { it.onBody })

    private val latestChange: LiftChange? by lazy { findChange() }

    /**
     * The best of the 30 days ending on the latest session against the best of
     * the 30 days ending 90 days before it, else the last session before those.
     * With nothing that old, the latest session against the first. All of them
     * [compared] sessions; null with only one.
     */
    fun change(): LiftChange? = latestChange

    private fun findChange(): LiftChange? {
        if (compared.size < 2) return null
        val latest = compared.last()
        val then = latest.date.minusDays(BEFORE_DAYS)
        val old = compared.filter { it.date <= then }
        if (old.isEmpty()) {
            val first = compared.first()
            return LiftChange(value(latest) - value(first), first.date)
        }
        val now = compared.filter { it.date > latest.date.minusDays(NOW_DAYS) }
        val before =
            old.filter { it.date > then.minusDays(NOW_DAYS) }.ifEmpty { listOf(old.last()) }
        return LiftChange(now.maxOf(::value) - before.maxOf(::value), null)
    }
}
