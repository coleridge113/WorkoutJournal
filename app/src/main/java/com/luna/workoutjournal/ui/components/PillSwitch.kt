package com.luna.workoutjournal.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.luna.workoutjournal.ui.theme.Raised

private val PILL = RoundedCornerShape(percent = 50)

/** Choices side by side in one pill, the chosen one filled white. */
@Composable
fun <T> PillSwitch(
    choices: List<T>,
    chosen: T,
    label: @Composable (T) -> String,
    role: Role,
    onChoose: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(Raised, PILL)
            .padding(4.dp)
            .selectableGroup()
    ) {
        choices.forEach { choice ->
            val selected = choice == chosen
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
                    .clip(PILL)
                    .background(if (selected) Color.White else Color.Transparent)
                    .selectable(selected, role = role) { onChoose(choice) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label(choice),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (selected) {
                        Color.Black
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
        }
    }
}
