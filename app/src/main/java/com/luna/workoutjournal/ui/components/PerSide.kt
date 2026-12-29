package com.luna.workoutjournal.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.luna.workoutjournal.R
import com.luna.workoutjournal.domain.BAR_GRAMS
import com.luna.workoutjournal.domain.Weight
import com.luna.workoutjournal.domain.WeightBox
import com.luna.workoutjournal.domain.WeightUnit
import com.luna.workoutjournal.domain.barChoices
import com.luna.workoutjournal.domain.formatWeight
import com.luna.workoutjournal.domain.heavierBar
import com.luna.workoutjournal.domain.inBox
import com.luna.workoutjournal.domain.isMixed
import com.luna.workoutjournal.domain.lighterBar
import com.luna.workoutjournal.domain.other
import com.luna.workoutjournal.domain.readWeight
import com.luna.workoutjournal.ui.theme.archivo

// The pieces for typing a weight per side, on the workout screen and in the set panel.

/** The numbers under the boxes: the bar, then one side in each unit. */
internal data class LoadSum(val bar: String?, val main: String, val other: String?)

internal fun loadSum(weight: Weight, barGrams: Long, shown: WeightUnit): LoadSum {
    val main = WeightBox(shown, shown, barGrams)
    val other = WeightBox(shown.other, shown, barGrams)
    return LoadSum(
        bar = formatWeight(barGrams, shown).takeIf { barGrams > 0 },
        main = formatWeight(weight.inBox(main), shown),
        other = formatWeight(weight.inBox(other), shown.other).takeIf { weight.isMixed(shown) }
    )
}

/** One side of the hint's weight, or null where only the total is given. */
internal fun hintSide(next: Weight, barGrams: Long?, shown: WeightUnit): String? {
    if (barGrams == null || next.isMixed(shown)) return null
    return formatWeight(next.inBox(WeightBox(shown, shown, barGrams)), shown)
}

/**
 * The toggle, then the bar while it is on, then [trailing], in a row that wraps.
 * Without [offered] only [trailing] is there.
 */
@Composable
private fun PerSideRow(
    barGrams: Long?,
    offered: Boolean,
    unit: WeightUnit,
    onToggle: (Boolean) -> Unit,
    onBar: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: @Composable () -> Unit
) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        itemVerticalAlignment = Alignment.CenterVertically
    ) {
        if (offered) {
            PerSideToggle(barGrams != null, onToggle)
            if (barGrams != null) {
                TextButton(onClick = onBar, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(barName(barGrams, unit))
                }
            }
        }
        trailing()
    }
}

@Composable
private fun PerSideToggle(on: Boolean, onToggle: (Boolean) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val spoken = stringResource(R.string.per_side_spoken)
    Text(
        text = stringResource(R.string.per_side_toggle),
        style = MaterialTheme.typography.labelLarge,
        color = if (on) scheme.onPrimary else scheme.onSurfaceVariant,
        modifier = Modifier
            .clip(RoundedCornerShape(24.dp))
            .background(if (on) scheme.primary else scheme.surfaceContainerHigh)
            .toggleable(value = on, role = Role.Switch, onValueChange = onToggle)
            .semantics { contentDescription = spoken }
            .heightIn(min = 48.dp)
            .wrapContentHeight()
            .padding(horizontal = 16.dp)
    )
}

@Composable
private fun barName(grams: Long, unit: WeightUnit): String = if (grams == 0L) {
    stringResource(R.string.no_bar)
} else {
    stringResource(R.string.bar_button, weightWithUnit(grams, unit))
}

/**
 * What goes under the box of [unit]: the other unit's [otherBox], or the button
 * that opens it, then the per-side row and the total. [underRow] goes between
 * those two while per side is on.
 */
@Composable
internal fun OtherBoxAndTotal(
    weight: Weight?,
    barGrams: Long?,
    offersPerSide: Boolean,
    unit: WeightUnit,
    showsOther: Boolean,
    onMix: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onBar: () -> Unit,
    underRow: @Composable (barGrams: Long) -> Unit = {},
    otherBox: @Composable () -> Unit
) {
    if (showsOther) otherBox()
    PerSideRow(
        barGrams = barGrams,
        offered = offersPerSide,
        unit = unit,
        onToggle = onToggle,
        onBar = onBar
    ) {
        if (!showsOther) {
            TextButton(onClick = onMix, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(addUnitLabel(unit.other)))
            }
        }
    }
    if (barGrams != null) {
        underRow(barGrams)
        weight?.let { LoadLine(it, barGrams, unit) }
    } else if (showsOther && weight?.isMixed(unit) == true) {
        Caption(
            stringResource(R.string.weight_total, withUnit(formatWeight(weight.grams, unit), unit))
        )
    }
}

/** "100 kg total  20 bar + 2 × 40". */
@Composable
private fun LoadLine(weight: Weight, barGrams: Long, unit: WeightUnit) {
    val sum = loadSum(weight, barGrams, unit)
    val total = stringResource(R.string.load_total, weightWithUnit(weight.grams, unit))
    var plates = stringResource(
        R.string.load_plates,
        sum.other?.let { withUnit(sum.main, unit) } ?: sum.main
    )
    sum.other?.let {
        plates = stringResource(
            R.string.load_sum,
            plates,
            stringResource(R.string.load_plates, withUnit(it, unit.other))
        )
    }
    val parts = sum.bar?.let {
        stringResource(R.string.load_sum, stringResource(R.string.load_bar, it), plates)
    } ?: plates
    val strong = MaterialTheme.colorScheme.onSurface
    Text(
        text = buildAnnotatedString {
            // The style's family holds one weight, so bold needs its own.
            withStyle(
                SpanStyle(
                    fontFamily = archivo(weight = 700, width = 100f),
                    fontWeight = FontWeight.Bold,
                    color = strong
                )
            ) { append(total) }
            append("  ")
            append(parts)
        },
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

/** The bar that [text] picks, or null where it is no number or the [current] bar. */
internal fun typedBar(text: String, unit: WeightUnit, current: Long): Long? =
    readWeight(text, unit, current)?.coerceIn(BAR_GRAMS)?.takeIf { it != current }

/** The bars to pick from, and a box to set another. [onPick] takes effect at once. */
@Composable
internal fun BarChoices(barGrams: Long, unit: WeightUnit, onPick: (Long) -> Unit) {
    val focus = LocalFocusManager.current
    // The box keeps the callback it was tapped with, so that must read the bar of now.
    val current by rememberUpdatedState(barGrams)
    val names = listOf(R.string.bar_olympic, R.string.bar_womens, R.string.bar_light)
    Column {
        barChoices(unit).forEachIndexed { index, grams ->
            val none = grams == 0L
            val selected = grams == barGrams
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .selectable(selected = selected, role = Role.RadioButton) {
                        // So the box below shows what is picked, not what was typed.
                        focus.clearFocus()
                        onPick(grams)
                    },
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (none) {
                        stringResource(R.string.no_bar)
                    } else {
                        formatWeight(grams, unit)
                    },
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = stringResource(
                        if (none) R.string.bar_plates_only else names[index]
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                if (selected) {
                    Icon(
                        painter = painterResource(R.drawable.ic_check),
                        contentDescription = null,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
    val label = stringResource(barOwnLabel(unit))
    StepRow(
        label = label,
        fewerLabel = stringResource(R.string.less_bar),
        moreLabel = stringResource(R.string.more_bar),
        canLower = lighterBar(barGrams, unit) != barGrams,
        canRaise = heavierBar(barGrams, unit) != barGrams,
        onFewer = focus.tap { onPick(lighterBar(barGrams, unit)) },
        onMore = focus.tap { onPick(heavierBar(barGrams, unit)) }
    ) { modifier ->
        NumberField(
            label = label,
            value = formatWeight(barGrams, unit),
            keyboard = KeyboardType.Decimal,
            onStart = {},
            onType = { text -> typedBar(text, unit, current)?.let(onPick) },
            onCommit = {},
            modifier = modifier
        )
    }
}
