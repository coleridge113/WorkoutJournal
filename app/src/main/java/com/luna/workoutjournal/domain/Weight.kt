package com.luna.workoutjournal.domain

import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale

private val GRAMS_PER_POUND = BigDecimal("453.59237")

private const val KG_STEP_GRAMS = 2_500L
private const val GRAMS_PER_HUNDREDTH_KG = 10L

/** 5 lb, in the tenths that pounds are shown in. */
private const val LB_STEP_TENTHS = 50L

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
 * the app's: its box is the main one.
 */
data class WeightBox(val unit: WeightUnit, val shown: WeightUnit) {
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

fun Weight.isMixed(shown: WeightUnit): Boolean = part(WeightBox(shown.other, shown)) > 0

/**
 * The weight with [grams] in one box and the other as it was. An empty box is 0;
 * the weight is blank only if the main one is emptied with nothing in the other.
 * The limit is for the total, so the part being changed gives way.
 */
fun Weight?.withPart(box: WeightBox, grams: Long?): Weight? {
    val current = this?.part(box) ?: 0
    val kept = this?.part(box.copy(unit = box.unit.other)) ?: 0
    if (grams == null && box.isMain && kept == 0L) return null
    val changed = (grams ?: 0).coerceAtMost((WEIGHT_GRAMS.last - kept).coerceAtLeast(0))
    // A blank weight holds nothing in the other box, but its main one can be typed as 0.
    if (changed == current && (this != null || !box.isMain)) return this
    val inMain = if (box.isMain) changed else kept
    val added = if (box.isMain) kept else changed
    val lb = if (box.unit == WeightUnit.LBS) changed else kept
    return Weight(inMain + added, lb.takeIf { added > 0 })
}

/** One step up in one box. */
fun Weight?.heavier(box: WeightBox): Weight =
    checkNotNull(withPart(box, heavier(this?.part(box), box.unit)))

/** One step down in one box. A blank weight stays blank. */
fun Weight?.lighter(box: WeightBox): Weight? =
    this?.let { withPart(box, lighter(it.part(box), box.unit)) }

/**
 * The weight with [text] typed in one box. Text that reads the same as that part
 * of one of the [replaced] weights, or as what is there, gives those exact grams.
 * Text that is no number changes nothing.
 */
fun Weight?.typed(box: WeightBox, text: String, vararg replaced: Weight?): Weight? {
    if (text.isBlank()) return withPart(box, null)
    val parts = (replaced.asList() + this).map { it?.part(box) }
    val grams = readWeight(text, box.unit, *parts.toTypedArray()) ?: return this
    return withPart(box, grams)
}

/** One step up from a lifted weight: of the main part, or of the other if that is all. */
fun Weight.stepUp(shown: WeightUnit): Weight {
    val main = WeightBox(shown, shown)
    val onlyOther = part(main) == 0L && isMixed(shown)
    return heavier(if (onlyOther) WeightBox(shown.other, shown) else main)
}

/** Whether both boxes show the same for [other]. */
fun Weight.readsAs(other: Weight, shown: WeightUnit): Boolean = WeightUnit.entries.all {
    val box = WeightBox(it, shown)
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
    val trimmed = text.trim()
    if (!typedNumber.matches(trimmed)) return null
    val typed = BigDecimal(trimmed.replace(',', '.'))
    replaced.forEach { grams ->
        if (grams != null &&
            typed.compareTo(BigDecimal(amountText(shownAmount(grams, unit), unit))) == 0
        ) {
            return grams
        }
    }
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

private fun stepUp(grams: Long, unit: WeightUnit, kgStep: Long, lbStep: Long): Long = when (unit) {
    WeightUnit.KG -> shownGrams(grams) + kgStep

    WeightUnit.LBS -> {
        val steps = shownAmount(grams, unit) / lbStep
        gramsOfTenths((steps + 1) * lbStep)
    }
}

private fun stepDown(grams: Long, unit: WeightUnit, kgStep: Long, lbStep: Long): Long =
    when (unit) {
        WeightUnit.KG -> (shownGrams(grams) - kgStep).coerceAtLeast(0)

        WeightUnit.LBS -> {
            // Rounded up to a step first, so that a weight between two goes to the lower one.
            val steps = (shownAmount(grams, unit) + lbStep - 1) / lbStep
            gramsOfTenths((steps - 1).coerceAtLeast(0) * lbStep)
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
