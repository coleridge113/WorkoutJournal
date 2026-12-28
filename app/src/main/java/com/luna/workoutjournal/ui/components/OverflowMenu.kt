package com.luna.workoutjournal.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.luna.workoutjournal.R

/** One thing the menu offers. */
internal data class MenuAction(
    @param:StringRes val label: Int,
    val onClick: () -> Unit,
    val color: Color = Color.Unspecified
)

/** Three dots that open [actions]; choosing one closes the menu. */
@Composable
internal fun OverflowMenu(
    description: String,
    actions: List<MenuAction>,
    modifier: Modifier = Modifier,
    tint: Color? = null
) {
    var open by rememberSaveable { mutableStateOf(false) }
    Box(modifier) {
        IconButton(onClick = { open = true }, modifier = Modifier.size(48.dp)) {
            Icon(
                painter = painterResource(R.drawable.ic_more),
                contentDescription = description,
                tint = tint ?: LocalContentColor.current
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            actions.forEach { action ->
                DropdownMenuItem(
                    text = { Text(stringResource(action.label), color = action.color) },
                    onClick = {
                        open = false
                        action.onClick()
                    }
                )
            }
        }
    }
}
