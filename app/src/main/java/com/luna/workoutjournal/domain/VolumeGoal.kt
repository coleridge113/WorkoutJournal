package com.luna.workoutjournal.domain

import java.math.BigDecimal
import java.util.Locale

/** What the volume is working toward in this playlist. */
sealed interface Goal {
    /** Too few workouts to have a usual; [finished] so far. */
    data class NeedsMore(val finished: Int) : Goal

    data class ToUsual(val grams: Long) : Goal

    data class ToBest(val grams: Long) : Goal

    data object MatchesBest : Goal

    data object NewBest : Goal
}

/** A null [level] is a workout with no sets; a null [fraction] is no bar. */
data class VolumeGoal(val level: HeatLevel?, val fraction: Float?, val goal: Goal)

/**
 * Where a workout in progress stands. [volumeGrams] is null before the first set;
 * sets can also add up to 0. [earlierVolumes] are newest first.
 */
fun volumeGoal(volumeGrams: Long?, earlierVolumes: List<Long>): VolumeGoal {
    val volume = volumeGrams ?: 0
    val rating = rateWorkout(volume, earlierVolumes)
    val level = rating.level.takeIf { volumeGrams != null }
    val usual =
        rating.usualGrams
            ?: return VolumeGoal(level, null, Goal.NeedsMore(earlierVolumes.size))

    val best = earlierVolumes.max()
    val goal =
        when {
            volume > best -> Goal.NewBest
            volume == best -> Goal.MatchesBest
            volume < usual -> Goal.ToUsual(usual - volume)
            else -> Goal.ToBest(best - volume)
        }
    val fraction = if (volume >= best) 1f else volume.toFloat() / best
    return VolumeGoal(level, fraction, goal)
}

/** A volume in whole kilograms, to the nearest one. */
fun volumeKgText(grams: Long): String = kgText(wholeKg(grams))

/** Grams as kilograms, with no more decimals than they need. */
fun formatKg(grams: Long): String =
    BigDecimal.valueOf(grams).movePointLeft(3).stripTrailingZeros().toPlainString()

/** To the nearest whole kilogram. */
fun wholeKg(grams: Long): Long = (grams + 500) / 1_000

/** A distance still to lift in whole kilograms, rounded up so it never reads 0. */
fun distanceKgText(grams: Long): String = kgText((grams + 999) / 1_000)

private fun kgText(kg: Long) = String.format(Locale.US, "%,d", kg)
