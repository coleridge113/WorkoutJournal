package com.luna.workoutjournal.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luna.workoutjournal.R
import com.luna.workoutjournal.domain.HeatLevel
import com.luna.workoutjournal.ui.theme.heatColor

private val LetterGrey = Color(0xFF8F8F8F)

@Composable
private fun keyStyle() =
    MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp, lineHeight = 16.sp)

/** The letters above a month's columns. Each day already says its own. */
@Composable
fun WeekdayLetters(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clearAndSetSemantics {},
        horizontalArrangement = Arrangement.spacedBy(HEATMAP_GAP)
    ) {
        stringArrayResource(R.array.weekday_letters).forEach {
            Text(
                text = it,
                style = keyStyle(),
                color = LetterGrey,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

/** What the colors stand for. */
@Composable
fun ColorKey(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        KeyWord(R.string.key_lighter)
        Spacer(Modifier.width(0.dp))
        HeatLevel.entries.filter { it != HeatLevel.NEW_BEST }.forEach { KeySquare(it) }
        Spacer(Modifier.width(0.dp))
        KeyWord(R.string.key_heavier)
        Spacer(Modifier.weight(1f))
        KeySquare(HeatLevel.NEW_BEST)
        Spacer(Modifier.width(0.dp))
        KeyWord(R.string.goal_new_best)
    }
}

@Composable
private fun KeyWord(text: Int) {
    Text(
        text = stringResource(text),
        style = keyStyle(),
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun KeySquare(level: HeatLevel) {
    Box(
        Modifier
            .size(14.dp)
            .background(heatColor(level), RoundedCornerShape(4.dp))
    )
}
