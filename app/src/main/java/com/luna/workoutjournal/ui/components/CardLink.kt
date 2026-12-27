package com.luna.workoutjournal.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** An underlined link on a card. It is 44 high without pushing the card's rows apart. */
@Composable
fun CardLink(@StringRes label: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .layout { measurable, constraints ->
                val into = 8.dp.roundToPx()
                val placeable = measurable.measure(constraints)
                layout(placeable.width, placeable.height - into * 2) {
                    placeable.place(0, -into)
                }
            }
            .heightIn(min = 44.dp)
            .widthIn(min = 44.dp)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.CenterEnd
    ) {
        Text(
            text = stringResource(label),
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp),
            textDecoration = TextDecoration.Underline
        )
    }
}
