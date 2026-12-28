package com.luna.workoutjournal.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.luna.workoutjournal.R
import sh.calvin.reorderable.ReorderableCollectionItemScope

/** The shadow of a row, which rises while it is dragged. */
@Composable
fun liftElevation(isDragging: Boolean): State<Dp> =
    animateDpAsState(if (isDragging) 6.dp else 0.dp, label = "lift")

/** "Move up" and "Move down" for screen readers, on the row called [name]. */
@Composable
fun moveActions(
    name: String,
    isFirst: Boolean,
    isLast: Boolean,
    onMove: (up: Boolean) -> Unit
): List<CustomAccessibilityAction> {
    val up = stringResource(R.string.move_up, name)
    val down = stringResource(R.string.move_down, name)
    return listOfNotNull(
        CustomAccessibilityAction(up) {
            onMove(true)
            true
        }.takeUnless { isFirst },
        CustomAccessibilityAction(down) {
            onMove(false)
            true
        }.takeUnless { isLast }
    )
}

/** What a row is dragged by. Screen readers use [moveActions] instead. */
@Composable
fun ReorderableCollectionItemScope.DragHandle(onDragStopped: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    Box(
        modifier = Modifier
            .draggableHandle(
                onDragStarted = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                },
                onDragStopped = onDragStopped
            )
            .size(48.dp),
        contentAlignment = Alignment.Center
    ) {
        Icon(painter = painterResource(R.drawable.ic_drag), contentDescription = null)
    }
}
