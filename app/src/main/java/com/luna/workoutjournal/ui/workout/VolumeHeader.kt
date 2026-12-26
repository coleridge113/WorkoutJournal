package com.luna.workoutjournal.ui.workout

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.luna.workoutjournal.R
import com.luna.workoutjournal.domain.Goal
import com.luna.workoutjournal.domain.HeatLevel
import com.luna.workoutjournal.domain.VolumeGoal
import com.luna.workoutjournal.domain.distanceKgText
import com.luna.workoutjournal.domain.volumeKgText
import com.luna.workoutjournal.ui.theme.HeatColors

/** Today's square, the live volume, the bar toward the best and what is left to do. */
@Composable
fun VolumeHeader(volumeGrams: Long?, volume: VolumeGoal, modifier: Modifier = Modifier) {
    val square by animateColorAsState(
        targetValue = volume.level?.let(::heatColor) ?: MaterialTheme.colorScheme.background,
        animationSpec = tween(400),
        label = "square"
    )
    val description = stringResource(R.string.todays_square)
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(58.dp)
                .background(square, RoundedCornerShape(14.dp))
                .border(2.5.dp, MaterialTheme.colorScheme.onSurface, RoundedCornerShape(14.dp))
                .semantics {
                    role = Role.Image
                    contentDescription = description
                }
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Text(
                text = stringResource(R.string.volume_kg, volumeKgText(volumeGrams ?: 0)),
                style = MaterialTheme.typography.headlineSmall
            )
            volume.fraction?.let { Bar(it, volume.goal == Goal.NewBest) }
            Text(
                text = goalText(volume.goal),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun Bar(fraction: Float, newBest: Boolean) {
    val shape = RoundedCornerShape(3.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Box(
            Modifier
                .fillMaxWidth(fraction)
                .fillMaxHeight()
                .background(if (newBest) HeatColors.newBest else HeatColors.level3, shape)
        )
    }
}

private fun heatColor(level: HeatLevel): Color = when (level) {
    HeatLevel.ONE -> HeatColors.level1
    HeatLevel.TWO -> HeatColors.level2
    HeatLevel.THREE -> HeatColors.level3
    HeatLevel.FOUR -> HeatColors.level4
    HeatLevel.NEW_BEST -> HeatColors.newBest
}

@Composable
private fun goalText(goal: Goal): String = when (goal) {
    is Goal.NeedsMore -> stringResource(R.string.goal_needs_more, goal.finished)
    is Goal.ToUsual -> stringResource(R.string.goal_to_usual, distanceKgText(goal.grams))
    is Goal.ToBest -> stringResource(R.string.goal_to_best, distanceKgText(goal.grams))
    Goal.MatchesBest -> stringResource(R.string.goal_matches_best)
    Goal.NewBest -> stringResource(R.string.goal_new_best)
}
