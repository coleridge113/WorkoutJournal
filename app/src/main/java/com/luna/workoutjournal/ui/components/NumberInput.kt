package com.luna.workoutjournal.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import com.luna.workoutjournal.R

private val SidePadding = 12.dp
private val CursorRoom = 4.dp

/** A plus or minus button beside a number. */
@Composable
fun StepButton(
    icon: Int,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    FilledIconButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
        )
    ) {
        Icon(painter = painterResource(icon), contentDescription = label)
    }
}

/**
 * Shows [value] until it is focused; what is typed applies on Done or on leaving.
 *
 * [onType] is the one the box had when it was tapped, unlike [onCommit], so it must
 * not read a value that changes while typing: wrap such a value in
 * [rememberUpdatedState].
 */
@Composable
fun NumberField(
    label: String,
    value: String,
    keyboard: KeyboardType,
    onStart: () -> Unit,
    onType: (String) -> Unit,
    onCommit: () -> Unit,
    modifier: Modifier = Modifier,
    textStyle: TextStyle = MaterialTheme.typography.headlineSmall,
    background: Color = MaterialTheme.colorScheme.secondaryContainer
) {
    val field = rememberTextFieldState(value)
    var focused by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val commit by rememberUpdatedState(onCommit)

    LaunchedEffect(value, focused) {
        if (!focused) field.setTextAndPlaceCursorAtEnd(value)
    }
    LaunchedEffect(focused) {
        if (focused) {
            // So typing replaces the number.
            field.edit { selection = TextRange(0, length) }
            field.reportText(onType)
        }
    }
    // Only the box being typed in: another one leaving would end what this one is typing.
    DisposableEffect(Unit) { onDispose { if (focused) commit() } }

    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier) {
        // A number too long for the box is written smaller, so that all of it shows.
        val density = LocalDensity.current
        val room = with(density) { (maxWidth - SidePadding * 2 - CursorRoom).toPx() }
        val full =
            measurer.measure(field.text.toString(), textStyle, softWrap = false, maxLines = 1)
                .size
        val size = textStyle.fontSize * if (full.width > room) room / full.width else 1f
        // The box stays as tall as it is with the full size.
        val height = max(52.dp, with(density) { full.height.toDp() } + 16.dp)
        BasicTextField(
            state = field,
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged {
                    if (it.isFocused != focused) {
                        focused = it.isFocused
                        if (it.isFocused) onStart() else onCommit()
                    }
                }
                .semantics { contentDescription = label },
            textStyle = textStyle.copy(
                fontSize = size,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            ),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.onSurface),
            lineLimits = TextFieldLineLimits.SingleLine,
            keyboardOptions = KeyboardOptions(keyboardType = keyboard, imeAction = ImeAction.Done),
            onKeyboardAction = { focus.clearFocus() },
            decorator = { input ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = height)
                        .background(background, RoundedCornerShape(16.dp))
                        .padding(horizontal = SidePadding, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (field.text.isEmpty() && !focused) {
                        Text(
                            text = stringResource(R.string.blank_value),
                            style = textStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    input()
                }
            }
        )
    }
}

/** A label over a value with a button each side. [value] takes the width between them. */
@Composable
fun StepRow(
    label: String,
    fewerLabel: String,
    moreLabel: String,
    canLower: Boolean,
    canRaise: Boolean,
    onFewer: () -> Unit,
    onMore: () -> Unit,
    onClose: (() -> Unit)? = null,
    value: @Composable (Modifier) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            onClose?.let { CloseBoxButton(label, it) }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StepButton(R.drawable.ic_minus, fewerLabel, canLower, onFewer, Modifier.size(52.dp))
            value(Modifier.weight(1f))
            StepButton(R.drawable.ic_add, moreLabel, canRaise, onMore, Modifier.size(52.dp))
        }
    }
}

/** Takes away a weight box that can be done without. */
@Composable
fun CloseBoxButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    IconButton(onClick = onClick, modifier = modifier.size(48.dp)) {
        Icon(
            painter = painterResource(R.drawable.ic_close),
            contentDescription = stringResource(R.string.close_weight_box, label),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** A labelled number with a button each side. Tapping the number types it. */
@Composable
fun NumberRow(
    label: String,
    value: String,
    keyboard: KeyboardType,
    fewerLabel: String,
    moreLabel: String,
    canLower: Boolean,
    canRaise: Boolean,
    onFewer: () -> Unit,
    onMore: () -> Unit,
    onStart: () -> Unit,
    onType: (String) -> Unit,
    onCommit: () -> Unit,
    onClose: (() -> Unit)? = null
) {
    StepRow(
        label,
        fewerLabel,
        moreLabel,
        canLower,
        canRaise,
        onFewer,
        onMore,
        onClose
    ) { modifier ->
        NumberField(
            label = label,
            value = value,
            keyboard = keyboard,
            onStart = onStart,
            onType = onType,
            onCommit = onCommit,
            modifier = modifier
        )
    }
}
