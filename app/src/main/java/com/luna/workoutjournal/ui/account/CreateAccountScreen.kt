package com.luna.workoutjournal.ui.account

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.luna.workoutjournal.R

@Composable
internal fun CreateAccountScreen(
    state: AccountUiState,
    fields: AccountFields,
    viewModel: AccountViewModel,
    onGoogle: () -> Unit,
    onBack: (() -> Unit)?
) {
    val idle = state.busy == null
    val submit = { viewModel.submit(fields.typedEmail, fields.typedPassword) }
    val links = LocalUriHandler.current
    val policy = stringResource(R.string.privacy_policy_url)

    AccountLayout(
        heading = stringResource(R.string.create_account),
        onBack = onBack,
        bottomLine = {
            OtherPageLine(
                question = stringResource(R.string.have_account),
                link = stringResource(R.string.log_in),
                enabled = idle,
                onClick = viewModel::showLogIn
            )
        }
    ) {
        EmailField(
            field = fields.email,
            error = state.emailError,
            enabled = idle,
            focus = fields.emailFocus,
            imeAction = ImeAction.Next,
            onImeAction = { fields.passwordFocus.requestFocus() },
            onLogIn = viewModel::showLogIn
        )
        Spacer(Modifier.height(14.dp))
        PasswordField(
            field = fields.password,
            shown = state.passwordShown,
            newPassword = true,
            error = state.passwordError,
            enabled = idle,
            focus = fields.passwordFocus,
            onToggle = viewModel::togglePassword,
            onDone = submit,
            hint = stringResource(R.string.password_hint)
        )
        Spacer(Modifier.height(18.dp))
        state.formError?.let {
            MistakeLine(stringResource(formMessage(it)), Modifier.padding(bottom = 8.dp))
        }
        MainButton(
            label = stringResource(
                when (state.busy) {
                    Busy.SENDING -> R.string.creating_account
                    Busy.GETTING_DATA -> R.string.getting_data
                    Busy.GOOGLE, null -> R.string.create_account
                }
            ),
            enabled = idle,
            onClick = submit
        )
        LinkText(
            label = stringResource(R.string.privacy_policy),
            enabled = true,
            // A phone with no browser can't open it, and mustn't crash over it.
            onClick = {
                try {
                    links.openUri(policy)
                } catch (_: IllegalArgumentException) {
                    // Nothing on the phone can open it.
                }
            },
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
        OtherWays(
            enabled = idle,
            onGoogle = onGoogle,
            onGuest = viewModel::continueAsGuest.takeIf { onBack == null },
            modifier = Modifier.padding(top = 4.dp)
        )
    }
}
