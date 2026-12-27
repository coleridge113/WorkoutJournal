package com.luna.workoutjournal.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.luna.workoutjournal.R
import com.luna.workoutjournal.domain.ResultLine

/** "5% above your usual" and its siblings, or null with no usual to compare with. */
@Composable
internal fun usualText(comparison: ResultLine?): String? = when (comparison) {
    is ResultLine.AboveUsual -> stringResource(R.string.line_above_usual, comparison.percent)
    is ResultLine.BelowUsual -> stringResource(R.string.line_below_usual, comparison.percent)
    ResultLine.SameAsUsual -> stringResource(R.string.line_same_as_usual)
    else -> null
}
