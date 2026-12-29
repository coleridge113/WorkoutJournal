package com.luna.workoutjournal.domain

import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale

private val GRAMS_PER_POUND = BigDecimal("453.59237")

private const val KG_STEP_GRAMS = 2_500L
private const val GRAMS_PER_HUNDREDTH_KG = 10L

/** 5 lb, in the tenths that pounds are shown in. */
private const val LB_STEP_TENTHS = 50L

private const val SIDE_KG_STEP_GRAMS = 1_250L

/** 2.5 lb, in tenths. */
private const val SIDE_LB_STEP_TENTHS = 25L

private const val BODY_KG_STEP_GRAMS = 500L
private const val BODY_LB_STEP_TENTHS = 10L

/** 0.5 kg, in grams and in the hundredths shown. */
private const val ESTIMATE_KG_STEP_GRAMS = 500L
private const val ESTIMATE_KG_STEP = 50L

/** 1 lb, in tenths. */
private const val ESTIMATE_LB_STEP = 10L

private val typedNumber = Regex("""\d+([.,]\d*)?|[.,]\d+""")

/** Decimal places between the unit and its [shownAmount]. */
private val WeightUnit.places
    get() =
        when (this) {
            WeightUnit.KG -> 2
            WeightUnit.LBS -> 1
        }

/**
 * A set's weight: the total, and how much of it was loaded in lb; the rest is kg.
 * Without [lbPartGrams] the whole weight was typed in the main box alone.
 */
data class Weight(val grams: Long, val lbPartGrams: Long? = null)

/** A saved or copied weight, where a part that isn't within the total is dropped. */
fun weightOf(grams: Long, lbPartGrams: Long?): Weight =
    Weight(grams, lbPartGrams?.takeIf { it in 0..grams })

/**
 * The box that takes the part in [unit]. [shown] is the exercise's unit, or else
 * the app's: its box is the main one. With a [barGrams] the box holds one side's
 * plates, and the main one's part has the bar in it; without, it holds the part.
 */
data class WeightBox(val unit: WeightUnit, val shown: WeightUnit, val barGrams: Long?) {
    val isMain: Boolean get() = unit == shown
}

val WeightUnit.other: WeightUnit
    get() =
        when (this) {
            WeightUnit.KG -> WeightUnit.LBS
            WeightUnit.LBS -> WeightUnit.KG
        }

fun Weight.part(box: WeightBox): Long = when {
    lbPartGrams == null -> if (box.isMain) grams else 0
    box.unit == WeightUnit.LBS -> lbPartGrams
    else -> grams - lbPartGrams
}

/** What the box shows: its part, or one side of it without the bar. */
fun Weight.inBox(box: WeightBox): Long {
    val part = part(box)
    val bar = box.barGrams ?: return part
    val plates = if (box.isMain) part - bar else part
    return (plates.coerceAtLeast(0) + 1) / 2
}

/**
 * The weight with its main part no lighter than the bar. The other part gives
 * way first, so the total stays where it can. Unchanged without a bar.
 */
fun Weight.holdingBar(barGrams: Long?, shown: WeightUnit): Weight {
    val main = WeightBox(shown, shown, null)
    if (barGrams == null || part(main) >= barGrams) return this
    return ofParts(barGrams, (grams - barGrams).coerceAtLeast(0), shown)
}

/** The same plates on another bar, within the limit for the total. */
fun Weight.withBar(from: Long, to: Long, shown: WeightUnit): Weight {
    val main = part(WeightBox(shown, shown, null))
    val kept = grams - main
    val changed = ((main - from).coerceAtLeast(0) + to)
        .coerceAtMost((WEIGHT_GRAMS.last - kept).coerceAtLeast(0))
    if (lbPartGrams == null) return Weight(changed)
    return Weight(changed + kept, if (shown == WeightUnit.LBS) changed else kept)
}

private fun ofParts(main: Long, other: Long, shown: WeightUnit): Weight {
    val lb = if (shown == WeightUnit.LBS) main else other
    return Weight(main + other, lb.takeIf { other > 0 })
}

fun Weight.isMixed(shown: WeightUnit): Boolean = part(WeightBox(shown.other, shown, null)) > 0

/**
 * The weight with [grams] as the part in one box and the other as it was. An
 * empty box is 0, or the bar; the weight is blank only if the main one is emptied
 * with nothing in the other. The limit is for the total, so the part being
 * changed gives way.
 */
fun Weight?.withPart(box: WeightBox, grams: Long?): Weight? {
    val current = this?.part(box) ?: 0
    var kept = this?.part(box.copy(unit = box.unit.other)) ?: 0
    val bar = box.barGrams ?: 0
    if (grams == null && box.isMain && kept == 0L) return null
    // Beside a part in the other box, the bar is under the main one.
    if (!box.isMain) kept = maxOf(kept, bar)
    val empty = if (box.isMain) bar else 0
    val changed = (grams ?: empty).coerceAtMost((WEIGHT_GRAMS.last - kept).coerceAtLeast(0))
    // A blank weight holds nothing in the other box, but its main one can be typed as 0.
    if (changed == current && (this != null || !box.isMain)) return this
    val inMain = if (box.isMain) changed else kept
    val added = if (box.isMain) kept else changed
    val lb = if (box.unit == WeightUnit.LBS) changed else kept
    return Weight(inMain + added, lb.takeIf { added > 0 })
}

/**
 * The weight without the part in the box in the other unit than [shown]. With
 * nothing in the main box it goes blank, as it was before that box was filled.
 */
fun Weight?.withoutOther(shown: WeightUnit, barGrams: Long?): Weight? {
    val box = WeightBox(shown.other, shown, barGrams)
    val main = this?.part(box.copy(unit = shown)) ?: 0
    val closed = this?.part(box) ?: 0
    return if (main == 0L && closed > 0) null else withPart(box, null)
}

/** One step up in one box. */
fun Weight?.heavier(box: WeightBox): Weight {
    if (box.barGrams == null) {
        return checkNotNull(withPart(box, heavier(this?.part(box), box.unit)))
    }
    val side = this?.inBox(box) ?: 0
    return checkNotNull(withPart(box, box.partOf(heavierSides(side, box.unit))))
}

/** One step down in one box. A blank weight stays blank. */
fun Weight?.lighter(box: WeightBox): Weight? = this?.let {
    val part = if (box.barGrams == null) {
        lighter(it.part(box), box.unit)
    } else {
        box.partOf(lighterSides(it.inBox(box), box.unit))
    }
    withPart(box, part)
}

/** The part a box holds with [plates] on both sides of it. */
private fun WeightBox.partOf(plates: Long): Long =
    plates.coerceAtMost(WEIGHT_GRAMS.last) + if (isMain) barGrams ?: 0 else 0

/**
 * The weight with [text] typed in one box. Text that reads the same as what the
 * box shows of one of the [replaced] weights, or of what is there, gives that
 * exact part. Text that is no number changes nothing.
 */
fun Weight?.typed(box: WeightBox, text: String, vararg replaced: Weight?): Weight? {
    if (text.isBlank()) return withPart(box, null)
    val weights = (replaced.asList() + this)
    if (box.barGrams == null) {
        val parts = weights.map { it?.part(box) }
        val grams = readWeight(text, box.unit, *parts.toTypedArray()) ?: return this
        return withPart(box, grams)
    }
    val typed = typedAmount(text) ?: return this
    // A part lighter than the bar shows as 0, which is not what 0 typed here means.
    val same = weights.filterNotNull().firstOrNull {
        (!box.isMain || it.part(box) >= box.barGrams) && typed.reads(it.inBox(box), box.unit)
    }
    // Doubled before it is rounded to the gram.
    val part = same?.part(box) ?: box.partOf(gramsOf(typed.multiply(BigDecimal(2)), box.unit))
    return withPart(box, part)
}

/**
 * One step up from a lifted weight: of the main box, or of the other where the
 * main one holds no plates and the weight is mixed.
 */
fun Weight.stepUp(main: WeightBox): Weight {
    val onlyOther = inBox(main) == 0L && isMixed(main.shown)
    return heavier(if (onlyOther) main.copy(unit = main.unit.other) else main)
}

/** Whether both boxes show the same for [other]. */
fun Weight.readsAs(other: Weight, shown: WeightUnit): Boolean = WeightUnit.entries.all {
    val box = WeightBox(it, shown, null)
    shownAmount(part(box), it) == shownAmount(other.part(box), it)
}

/**
 * A weight as the unit shows it, in the smallest amount it shows: 10 g (0.01 kg)
 * in kg and a tenth of a pound in lbs.
 */
fun shownAmount(grams: Long, unit: WeightUnit): Long = when (unit) {
    WeightUnit.KG -> (grams + GRAMS_PER_HUNDREDTH_KG / 2) / GRAMS_PER_HUNDREDTH_KG

    WeightUnit.LBS ->
        BigDecimal.valueOf(grams)
            .movePointRight(1)
            .divide(GRAMS_PER_POUND, 0, RoundingMode.HALF_UP)
            .toLong()
}

/** A weight in kg or pounds with nothing rounded off, for drawing to scale. */
fun unroundedWeight(grams: Long, unit: WeightUnit): Double = when (unit) {
    WeightUnit.KG -> grams / 1_000.0
    WeightUnit.LBS -> grams / GRAMS_PER_POUND.toDouble()
}

/**
 * An estimate or a change, to the nearest 0.5 kg or 1 lb with a half going away
 * from 0, in the [shownAmount] scale.
 */
fun estimateAmount(grams: Long, unit: WeightUnit): Long {
    val (step, amount) =
        when (unit) {
            WeightUnit.KG -> BigDecimal.valueOf(ESTIMATE_KG_STEP_GRAMS) to ESTIMATE_KG_STEP
            WeightUnit.LBS -> GRAMS_PER_POUND to ESTIMATE_LB_STEP
        }
    return BigDecimal.valueOf(grams).divide(step, 0, RoundingMode.HALF_UP).toLong() * amount
}

/** A [shownAmount] as a number, with no more decimals than it needs. */
fun amountText(amount: Long, unit: WeightUnit): String =
    BigDecimal.valueOf(amount).movePointLeft(unit.places).stripTrailingZeros().toPlainString()

fun formatWeight(grams: Long, unit: WeightUnit): String = amountText(shownAmount(grams, unit), unit)

/**
 * A typed weight as grams, or null if it isn't a number; the limits are the
 * caller's. A number that reads the same as one of the [replaced] weights gives
 * that weight back exactly, so typing what is already there changes nothing.
 */
fun readWeight(text: String, unit: WeightUnit, vararg replaced: Long?): Long? {
    val typed = typedAmount(text) ?: return null
    return replaced.firstOrNull { it != null && typed.reads(it, unit) } ?: gramsOf(typed, unit)
}

/** Whether what is in a weight box can be taken: a number, or nothing. */
fun readableWeight(text: String): Boolean = text.isBlank() || typedAmount(text) != null

private fun typedAmount(text: String): BigDecimal? {
    val trimmed = text.trim()
    if (!typedNumber.matches(trimmed)) return null
    return BigDecimal(trimmed.replace(',', '.'))
}

/** Whether this is the number [grams] shows as. */
private fun BigDecimal.reads(grams: Long, unit: WeightUnit): Boolean =
    compareTo(BigDecimal(formatWeight(grams, unit))) == 0

private fun gramsOf(typed: BigDecimal, unit: WeightUnit): Long {
    val grams =
        when (unit) {
            WeightUnit.KG -> typed.movePointRight(3)
            WeightUnit.LBS -> typed.multiply(GRAMS_PER_POUND)
        }
    return grams
        .setScale(0, RoundingMode.HALF_UP)
        .min(BigDecimal.valueOf(Long.MAX_VALUE))
        .toLong()
}

/** One step up from the weight shown; blank counts as 0. The upper limit is the caller's. */
fun heavier(grams: Long?, unit: WeightUnit): Long =
    stepUp(grams ?: 0, unit, KG_STEP_GRAMS, LB_STEP_TENTHS)

/** One step down, not below 0. A blank weight stays blank. */
fun lighter(grams: Long?, unit: WeightUnit): Long? =
    grams?.let { stepDown(it, unit, KG_STEP_GRAMS, LB_STEP_TENTHS) }

/** As [heavier], in body-weight steps and limits. Up from blank gives the lowest. */
fun heavierBody(grams: Long?, unit: WeightUnit): Long = grams
    ?.let { stepUp(it, unit, BODY_KG_STEP_GRAMS, BODY_LB_STEP_TENTHS) }
    ?.coerceIn(BODY_WEIGHT_GRAMS)
    ?: BODY_WEIGHT_GRAMS.first

/** As [lighter], in body-weight steps and limits. */
fun lighterBody(grams: Long?, unit: WeightUnit): Long? = grams?.let {
    stepDown(it, unit, BODY_KG_STEP_GRAMS, BODY_LB_STEP_TENTHS).coerceIn(BODY_WEIGHT_GRAMS)
}

internal fun stepUp(grams: Long, unit: WeightUnit, kgStep: Long, lbStep: Long): Long = when (unit) {
    WeightUnit.KG -> shownGrams(grams) + kgStep

    WeightUnit.LBS -> {
        val steps = shownAmount(grams, unit) / lbStep
        gramsOfTenths((steps + 1) * lbStep)
    }
}

internal fun stepDown(grams: Long, unit: WeightUnit, kgStep: Long, lbStep: Long): Long =
    when (unit) {
        WeightUnit.KG -> (shownGrams(grams) - kgStep).coerceAtLeast(0)

        WeightUnit.LBS -> {
            // Rounded up to a step first, so that a weight between two goes to the lower one.
            val steps = (shownAmount(grams, unit) + lbStep - 1) / lbStep
            gramsOfTenths((steps - 1).coerceAtLeast(0) * lbStep)
        }
    }

/** The plates of both sides, one step above a side of [grams]. */
private fun heavierSides(grams: Long, unit: WeightUnit): Long = when (unit) {
    WeightUnit.KG -> 2 * (shownGrams(grams) + SIDE_KG_STEP_GRAMS)

    WeightUnit.LBS -> {
        val steps = shownAmount(grams, unit) / SIDE_LB_STEP_TENTHS
        gramsOfTenths(2 * (steps + 1) * SIDE_LB_STEP_TENTHS)
    }
}

/** As [heavierSides], one step below, not under 0. */
private fun lighterSides(grams: Long, unit: WeightUnit): Long = when (unit) {
    WeightUnit.KG -> 2 * (shownGrams(grams) - SIDE_KG_STEP_GRAMS).coerceAtLeast(0)

    WeightUnit.LBS -> {
        val steps =
            (shownAmount(grams, unit) + SIDE_LB_STEP_TENTHS - 1) / SIDE_LB_STEP_TENTHS
        gramsOfTenths(2 * (steps - 1).coerceAtLeast(0) * SIDE_LB_STEP_TENTHS)
    }
}

/** The grams of the number shown in kg. */
private fun shownGrams(grams: Long): Long =
    shownAmount(grams, WeightUnit.KG) * GRAMS_PER_HUNDREDTH_KG

private fun gramsOfTenths(tenths: Long): Long = BigDecimal.valueOf(tenths)
    .movePointLeft(1)
    .multiply(GRAMS_PER_POUND)
    .setScale(0, RoundingMode.HALF_UP)
    .toLong()

/** A volume in whole kilograms or pounds, to the nearest one. */
fun volumeText(grams: Long, unit: WeightUnit): String = wholeText(whole(grams, unit))

/** A distance still to lift, rounded up so it never reads 0. */
fun distanceText(grams: Long, unit: WeightUnit): String =
    wholeText(whole(grams, unit, RoundingMode.CEILING))

/** How far apart two totals are, as they are shown. */
fun volumeDifference(grams: Long, previousGrams: Long, unit: WeightUnit): Long =
    whole(grams, unit) - whole(previousGrams, unit)

/** A whole number with its thousands separated. */
fun wholeText(number: Long): String = String.format(Locale.US, "%,d", number)

private fun whole(grams: Long, unit: WeightUnit, rounding: RoundingMode = RoundingMode.HALF_UP) =
    BigDecimal.valueOf(grams)
        .divide(
            when (unit) {
                WeightUnit.KG -> BigDecimal.valueOf(1_000)
                WeightUnit.LBS -> GRAMS_PER_POUND
            },
            0,
            rounding
        )
        .toLong()
