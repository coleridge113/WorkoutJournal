package com.luna.workoutjournal.ui.account

import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.luna.workoutjournal.R
import com.luna.workoutjournal.ui.components.BackButton
import com.luna.workoutjournal.ui.splash.InnerPlateLit
import com.luna.workoutjournal.ui.splash.OuterPlateLit
import com.luna.workoutjournal.ui.theme.Background
import com.luna.workoutjournal.ui.theme.FieldOutline
import com.luna.workoutjournal.ui.theme.Mistake
import com.luna.workoutjournal.ui.theme.Raised
import com.luna.workoutjournal.ui.theme.TextPrimary
import com.luna.workoutjournal.ui.theme.TextSecondary
import com.luna.workoutjournal.ui.theme.archivo

/** The design's 350 wide column and its margins, which stays this wide on a tablet. */
private val PageWidth = 390.dp

// Each line is as tall as the design gives it, not trimmed to the letters.
private val wholeLine =
    LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)

private val headingStyle = TextStyle(
    fontFamily = archivo(850, 115f),
    fontWeight = FontWeight(850),
    lineHeight = 44.sp,
    lineHeightStyle = wholeLine,
    letterSpacing = (-0.035).em,
    color = TextPrimary,
    textAlign = TextAlign.Center
)

private fun text(weight: Int, size: Int, lineHeight: Int = 20) = TextStyle(
    fontFamily = archivo(weight, 100f),
    fontWeight = FontWeight(weight),
    fontSize = size.sp,
    lineHeight = lineHeight.sp,
    lineHeightStyle = wholeLine
)

private val labelStyle = text(weight = 600, size = 15)
private val fieldStyle = text(weight = 400, size = 17, lineHeight = 24)
private val smallStyle = text(weight = 400, size = 14)

/**
 * The page both account screens are: the logo and heading and [content], centered above
 * [bottomLine] at the foot. It scrolls when it doesn't fit, as with the keyboard up.
 * While [errorShown], the content keeps its place and grows downwards.
 */
@Composable
internal fun AccountLayout(
    heading: String,
    onBack: (() -> Unit)?,
    errorShown: Boolean,
    bottomLine: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(
                    WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom
                )
            )
    ) {
        val height = maxHeight
        val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val resting = remember { RestingHeight() }
        Box(Modifier.verticalScroll(rememberScrollState())) {
            Layout(
                content = {
                    Column {
                        Logo(Modifier.align(Alignment.CenterHorizontally))
                        BasicText(
                            text = heading,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 24.dp, bottom = 32.dp)
                                .semantics { heading() },
                            style = headingStyle,
                            maxLines = 1,
                            // Smaller on a narrow phone, so it stays on one line.
                            autoSize = TextAutoSize.StepBased(
                                minFontSize = 24.sp,
                                maxFontSize = 40.sp
                            )
                        )
                        content()
                    }
                    Row(
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        bottomLine()
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentWidth()
                    .widthIn(max = PageWidth)
                    .heightIn(min = height)
                    .padding(horizontal = 20.dp)
            ) { (above, below), constraints ->
                val width = constraints.maxWidth
                val fixed = Constraints(minWidth = width, maxWidth = width)
                val body = above.measure(fixed)
                val line = below.measure(fixed)
                val foot = line.height + 24.dp.roundToPx()
                val top = accountTop(
                    lineTop = constraints.minHeight - foot,
                    height = resting.of(body.height, errorShown),
                    highest = (statusBar + 8.dp).roundToPx()
                )
                val pageHeight = maxOf(
                    constraints.minHeight,
                    top + body.height + 12.dp.roundToPx() + foot
                )
                layout(width, pageHeight) {
                    body.placeRelative(0, top)
                    line.placeRelative(0, pageHeight - foot)
                }
            }
            if (onBack != null) {
                BackButton(
                    onBack,
                    Modifier
                        .statusBarsPadding()
                        .padding(start = 8.dp, top = 10.dp)
                )
            }
        }
    }
}

@Composable
private fun Logo(modifier: Modifier = Modifier) {
    val name = stringResource(R.string.app_name)
    Box(
        modifier
            .size(width = 126.dp, height = 68.dp)
            .semantics(mergeDescendants = true) { contentDescription = name }
    ) {
        LogoLayer(R.drawable.logo_pages)
        LogoLayer(R.drawable.logo_plates_inner, ColorFilter.tint(InnerPlateLit))
        LogoLayer(R.drawable.logo_plates_outer, ColorFilter.tint(OuterPlateLit))
    }
}

@Composable
private fun LogoLayer(drawable: Int, tint: ColorFilter? = null) {
    Image(
        painter = painterResource(drawable),
        contentDescription = null,
        modifier = Modifier.fillMaxSize(),
        colorFilter = tint
    )
}

/**
 * The email field with its error under it. With [onLogIn], an email already in use
 * offers that way out.
 */
@Composable
internal fun EmailField(
    field: TextFieldState,
    error: EmailError?,
    enabled: Boolean,
    focus: FocusRequester,
    imeAction: ImeAction,
    onImeAction: () -> Unit,
    onLogIn: (() -> Unit)? = null
) {
    val message = error?.let { stringResource(emailMessage(it)) }
    FieldWithMessage(message) { interaction, focused ->
        BasicTextField(
            state = field,
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focus)
                .semantics {
                    contentType = ContentType.Username + ContentType.EmailAddress
                    if (message != null) error(message)
                },
            enabled = enabled,
            textStyle = fieldStyle.copy(color = TextPrimary),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Email,
                imeAction = imeAction
            ),
            onKeyboardAction = { onImeAction() },
            lineLimits = TextFieldLineLimits.SingleLine,
            interactionSource = interaction,
            cursorBrush = SolidColor(TextPrimary),
            decorator = decorator(stringResource(R.string.email), focused, message != null)
        )
    }
    if (message != null) {
        if (error == EmailError.IN_USE && onLogIn != null) {
            InUseMessage(message, onLogIn)
        } else {
            MistakeLine(message, Modifier.padding(top = 6.dp))
        }
    }
}

/** The password field with Show or Hide inside it, and [hint] or its error under it. */
@Composable
internal fun PasswordField(
    field: TextFieldState,
    shown: Boolean,
    newPassword: Boolean,
    error: PasswordError?,
    enabled: Boolean,
    focus: FocusRequester,
    onToggle: () -> Unit,
    onDone: () -> Unit,
    hint: String? = null
) {
    val message = error?.let { stringResource(passwordMessage(it)) }
    FieldWithMessage(message) { interaction, focused ->
        BasicSecureTextField(
            state = field,
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focus)
                .semantics {
                    contentType =
                        if (newPassword) ContentType.NewPassword else ContentType.Password
                    if (message != null) error(message)
                },
            enabled = enabled,
            textStyle = fieldStyle.copy(color = TextPrimary),
            keyboardOptions = KeyboardOptions(
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done
            ),
            onKeyboardAction = { onDone() },
            interactionSource = interaction,
            cursorBrush = SolidColor(TextPrimary),
            textObfuscationMode = if (shown) {
                TextObfuscationMode.Visible
            } else {
                TextObfuscationMode.RevealLastTyped
            },
            decorator = decorator(
                stringResource(R.string.password),
                focused,
                message != null
            ) {
                ShowButton(shown, enabled, onToggle)
            }
        )
    }
    if (message != null) {
        MistakeLine(message, Modifier.padding(top = 6.dp))
    } else if (hint != null) {
        Text(
            text = hint,
            style = smallStyle,
            color = TextSecondary,
            modifier = Modifier.padding(top = 6.dp)
        )
    }
}

/** Keeps the field being typed in, and its message, above the keyboard. */
@Composable
private fun FieldWithMessage(
    message: String?,
    field: @Composable (MutableInteractionSource, focused: Boolean) -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val view = remember { BringIntoViewRequester() }
    val keyboard = WindowInsets.ime.getBottom(LocalDensity.current)
    LaunchedEffect(focused, message, keyboard) {
        if (focused) view.bringIntoView()
    }
    Box(Modifier.bringIntoViewRequester(view)) { field(interaction, focused) }
}

/** The label above the box, inside the field so that a screen reader reads them as one. */
private fun decorator(
    label: String,
    focused: Boolean,
    wrong: Boolean,
    trailing: (@Composable () -> Unit)? = null
) = TextFieldDecorator { input ->
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(text = label, style = labelStyle, color = TextPrimary)
        val shape = RoundedCornerShape(16.dp)
        val edge = when {
            focused -> TextPrimary
            wrong -> Mistake
            else -> FieldOutline
        }
        Row(
            Modifier
                .fillMaxWidth()
                .height(56.dp)
                .background(Raised, shape)
                .border(if (focused) 2.dp else 1.5.dp, edge, shape)
                .padding(start = 16.dp, end = if (trailing == null) 16.dp else 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.weight(1f)) { input() }
            trailing?.invoke()
        }
    }
}

@Composable
private fun ShowButton(shown: Boolean, enabled: Boolean, onToggle: () -> Unit) {
    val spoken = stringResource(if (shown) R.string.hide_password else R.string.show_password)
    Box(
        Modifier
            .size(width = 60.dp, height = 44.dp)
            .clickable(enabled = enabled, role = Role.Button, onClick = onToggle)
            .semantics { contentDescription = spoken },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = stringResource(if (shown) R.string.hide else R.string.show),
            style = labelStyle,
            color = TextPrimary
        )
    }
}

/** An icon and why something is wrong, read out as it appears. */
@Composable
internal fun MistakeLine(
    message: String,
    modifier: Modifier = Modifier,
    shown: AnnotatedString = AnnotatedString(message)
) {
    Row(
        modifier = modifier.semantics(mergeDescendants = true) {
            liveRegion = LiveRegionMode.Polite
        },
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_error),
            contentDescription = null,
            tint = Mistake
        )
        Text(text = shown, style = smallStyle, color = Mistake)
    }
}

/** The whole line leads to Log in: the two words alone are too small to tap. */
@Composable
private fun InUseMessage(message: String, onLogIn: () -> Unit) {
    val link = stringResource(R.string.log_in)
    val start = message.indexOf(link)
    val shown = buildAnnotatedString {
        append(message)
        if (start >= 0) {
            addStyle(
                SpanStyle(
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    textDecoration = TextDecoration.Underline
                ),
                start,
                start + link.length
            )
        }
    }
    Box(
        Modifier
            .heightIn(min = 44.dp)
            .clickable(onClickLabel = link, role = Role.Button, onClick = onLogIn),
        contentAlignment = Alignment.CenterStart
    ) {
        MistakeLine(message, Modifier, shown)
    }
}

@Composable
internal fun MainButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = TextPrimary,
            contentColor = Background,
            // Still easy to read: it says what is being waited for.
            disabledContainerColor = TextSecondary,
            disabledContentColor = Background
        )
    ) {
        Text(label, style = text(weight = 750, size = 18, lineHeight = 24))
    }
}

/** An underlined, tappable piece of text. */
@Composable
internal fun LinkText(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: TextStyle = labelStyle
) {
    Box(
        modifier
            .heightIn(min = 44.dp)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = style,
            color = TextPrimary,
            textDecoration = TextDecoration.Underline
        )
    }
}

/** The line at the foot of a page, leading to the other one. */
@Composable
internal fun OtherPageLine(question: String, link: String, enabled: Boolean, onClick: () -> Unit) {
    Text(text = question, style = text(weight = 400, size = 16), color = TextSecondary)
    LinkText(
        label = link,
        enabled = enabled,
        onClick = onClick,
        modifier = Modifier.padding(start = 6.dp),
        style = text(weight = 700, size = 16)
    )
}

/** "or", then the ways in that need no password. */
@Composable
internal fun OtherWays(
    enabled: Boolean,
    onGoogle: () -> Unit,
    onGuest: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = stringResource(R.string.or),
            style = smallStyle,
            color = TextSecondary,
            modifier = Modifier.padding(bottom = 12.dp)
        )
        GoogleButton(enabled, onGoogle)
        if (onGuest != null) {
            Box(
                Modifier
                    .padding(top = 10.dp)
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable(enabled = enabled, role = Role.Button, onClick = onGuest),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.continue_as_guest),
                    style = text(weight = 650, size = 16),
                    color = TextPrimary
                )
            }
            Text(
                text = stringResource(R.string.guest_note),
                // Balanced, so no word is left alone on the second line.
                style = smallStyle.copy(lineBreak = LineBreak.Heading),
                color = TextSecondary,
                textAlign = TextAlign.Center
            )
        }
    }
}

@StringRes
private fun emailMessage(error: EmailError) = when (error) {
    EmailError.EMPTY -> R.string.email_empty
    EmailError.INVALID -> R.string.email_invalid
    EmailError.IN_USE -> R.string.email_in_use
}

@StringRes
private fun passwordMessage(error: PasswordError) = when (error) {
    PasswordError.EMPTY -> R.string.password_empty
    PasswordError.SHORT -> R.string.password_short
    PasswordError.EASY -> R.string.password_easy
}

@StringRes
internal fun formMessage(error: FormError) = when (error) {
    FormError.WRONG_CREDENTIALS -> R.string.wrong_credentials
    FormError.TOO_MANY_TRIES -> R.string.too_many_tries
    FormError.OFFLINE -> R.string.cant_connect
    FormError.GOOGLE -> R.string.google_failed
    FormError.OTHER -> R.string.went_wrong
}

/** What the two pages' fields hold, and where their focus goes. */
internal class AccountFields(
    val email: TextFieldState,
    val password: TextFieldState,
    val emailFocus: FocusRequester,
    val passwordFocus: FocusRequester
) {
    val typedEmail get() = email.text.toString()
    val typedPassword get() = password.text.toString()
}
