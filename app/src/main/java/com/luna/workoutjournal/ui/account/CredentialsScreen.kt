package com.luna.workoutjournal.ui.account

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.luna.workoutjournal.R
import com.luna.workoutjournal.ui.components.privacyPolicyOpener

/** Log in or Create account, whichever [AccountUiState.page] says. */
@Composable
internal fun CredentialsScreen(
    state: AccountUiState,
    fields: AccountFields,
    viewModel: AccountViewModel,
    onGoogle: () -> Unit,
    onBack: (() -> Unit)?
) {
    val creating = state.page == AccountPage.CREATE_ACCOUNT
    val idle = state.busy == null
    val submit = { viewModel.submit(fields.typedEmail, fields.typedPassword) }
    val title = if (creating) R.string.create_account else R.string.log_in
    val openPolicy = privacyPolicyOpener()

    AccountLayout(
        heading = stringResource(title),
        onBack = onBack,
        errorShown = state.emailError != null ||
            state.passwordError != null ||
            state.formError != null,
        bottomLine = {
            OtherPageLine(
                question = stringResource(
                    if (creating) R.string.have_account else R.string.new_here
                ),
                link = stringResource(
                    if (creating) R.string.log_in else R.string.create_account
                ),
                enabled = idle,
                onClick = if (creating) viewModel::showLogIn else viewModel::showCreateAccount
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
            onLogIn = if (creating) viewModel::showLogIn else null
        )
        Spacer(Modifier.height(14.dp))
        PasswordField(
            field = fields.password,
            shown = state.passwordShown,
            newPassword = creating,
            error = state.passwordError,
            enabled = idle,
            focus = fields.passwordFocus,
            onToggle = viewModel::togglePassword,
            onDone = submit,
            hint = if (creating) stringResource(R.string.password_hint) else null
        )
        if (creating) {
            Spacer(Modifier.height(18.dp))
        } else {
            LinkText(
                label = stringResource(R.string.forgot_password),
                enabled = idle,
                onClick = viewModel::openReset,
                modifier = Modifier
                    .align(Alignment.End)
                    .padding(top = 4.dp, bottom = 10.dp)
            )
        }
        state.formError?.let {
            MistakeLine(stringResource(formMessage(it)), Modifier.padding(bottom = 8.dp))
        }
        MainButton(
            label = stringResource(
                when (state.busy) {
                    Busy.SENDING ->
                        if (creating) R.string.creating_account else R.string.logging_in

                    Busy.GETTING_DATA -> R.string.getting_data

                    Busy.GOOGLE, null -> title
                }
            ),
            enabled = idle,
            onClick = submit
        )
        if (creating) {
            LinkText(
                label = stringResource(R.string.privacy_policy),
                enabled = true,
                onClick = openPolicy,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
        }
        OtherWays(
            enabled = idle,
            onGoogle = onGoogle,
            // Opened from Settings, the back arrow is the way to stay a guest.
            onGuest = viewModel::continueAsGuest.takeIf { onBack == null },
            modifier = Modifier.padding(top = if (creating) 4.dp else 22.dp)
        )
    }
}
