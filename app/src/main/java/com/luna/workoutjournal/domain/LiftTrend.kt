package com.luna.workoutjournal.domain

/** One logged set of a finished workout. */
data class LiftSet(
    val exerciseId: String,
    val exerciseName: String,
    val workoutId: String,
    val startedAt: Long,
    val weightGrams: Long,
    val reps: Int,
    /** Above 0 when the weight was added to body weight. */
    val sharePercent: Int,
    /** The exercise's own; null is the app's. */
    val unit: WeightUnit? = null
)

/** How an exercise moved over its sessions. */
data class LiftTrend(
    val exerciseId: String,
    val name: String,
    /** The values are reps, as no session had any weight; otherwise grams. */
    val countsReps: Boolean,
    /** The best set of each session, oldest first. */
    val values: List<Long>,
    /** The latest heaviest set was added to body weight. */
    val addedToBodyWeight: Boolean,
    /** The oldest and latest used body weight otherwise, so their weights say nothing. */
    val endsDiffer: Boolean = false,
    /** The exercise's own; null is the app's. */
    val unit: WeightUnit? = null
) {
    /** Latest against oldest; null with one session, or weights that can't be compared. */
    val change: Long?
        get() = if (values.size < 2 || endsDiffer) null else values.last() - values.first()

    /**
     * With its weights as [shown] shows them, in [shownAmount], so that the value,
     * the change and the line agree. Reps are left as they are.
     */
    fun shownIn(shown: WeightUnit): LiftTrend =
        if (countsReps) this else copy(values = values.map { shownAmount(it, shown) })
}

/** The latest trained first; exercises of one workout A to Z. */
fun liftTrends(sets: List<LiftSet>): List<LiftTrend> = sets.groupBy { it.exerciseId }
    .values
    .sortedWith(
        compareByDescending<List<LiftSet>> { exercise -> exercise.maxOf { it.startedAt } }
            .thenBy(String.CASE_INSENSITIVE_ORDER) { it.first().exerciseName }
    )
    .map(::liftTrend)

private fun liftTrend(sets: List<LiftSet>): LiftTrend {
    val sessions =
        sets.groupBy { it.workoutId }
            .values
            .sortedWith(
                compareBy<List<LiftSet>> { it.first().startedAt }.thenBy { it.first().workoutId }
            )
    val countsReps = sets.all { it.weightGrams == 0L }
    return LiftTrend(
        exerciseId = sets.first().exerciseId,
        name = sets.first().exerciseName,
        countsReps = countsReps,
        values =
            sessions.map { session ->
                session.maxOf { if (countsReps) it.reps.toLong() else it.weightGrams }
            },
        addedToBodyWeight = sessions.last().maxBy { it.weightGrams }.sharePercent > 0,
        endsDiffer = !countsReps &&
            (sessions.first() + sessions.last()).any {
                !sameWeightMeaning(it.sharePercent, sessions.last().first().sharePercent)
            },
        unit = sets.first().unit
    )
}

/** Both from 0 to 1; y is 1 at the highest value. */
data class ChartPoint(val x: Float, val y: Float)

/** A lone value sits on the right, and equal values half way up. */
fun chartPoints(values: List<Long>): List<ChartPoint> {
    val lowest = values.minOrNull() ?: return emptyList()
    val range = values.max() - lowest
    return values.mapIndexed { index, value ->
        ChartPoint(
            x = if (values.size == 1) 1f else index.toFloat() / (values.size - 1),
            y = if (range == 0L) 0.5f else (value - lowest).toFloat() / range
        )
    }
}
