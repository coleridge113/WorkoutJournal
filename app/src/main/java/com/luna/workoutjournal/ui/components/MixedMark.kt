package com.luna.workoutjournal.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.luna.workoutjournal.R
import com.luna.workoutjournal.domain.Weight
import com.luna.workoutjournal.domain.WeightUnit
import com.luna.workoutjournal.domain.formatWeight
import com.luna.workoutjournal.domain.isMixed

/** After the number of a set loaded with kg and lb together. */
private const val MIXED_MARK = "*"

/** The mark, and the unit word written after it, if one is. */
private val markAndUnit = Regex("""\*( [a-z]+)?""")

/** A set's weight as a number in [shown], with the mark if it is mixed. */
fun markedWeight(weight: Weight, shown: WeightUnit): String =
    formatWeight(weight.grams, shown) + if (weight.isMixed(shown)) MIXED_MARK else ""

/** [text] as it is read out, with each mark said as [mixed] after its number and unit. */
fun spokenWeight(text: String, mixed: String): String =
    text.replace(markAndUnit) { "${it.groupValues[1]} $mixed" }

/** What [text] is read out as. */
@Composable
fun spokenWeight(text: String): String = spokenWeight(text, stringResource(R.string.mixed_weight))

/** For a text that may carry the mark, which is read out in words. */
@Composable
fun Modifier.readsMixed(text: String): Modifier {
    if (MIXED_MARK !in text) return this
    val spoken = spokenWeight(text)
    return semantics { contentDescription = spoken }
}
