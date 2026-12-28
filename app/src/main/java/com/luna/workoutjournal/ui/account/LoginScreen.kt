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

@Composable
internal fun LoginScreen(
    state: AccountUiState,
    fields: AccountFields,
    viewModel: AccountViewModel,
    onGoogle: () -> Unit,
    onBack: (() -> Unit)?
) {
    val idle = state.busy == null
    val submit = { viewModel.submit(fields.typedEmail, fields.typedPassword) }

    AccountLayout(
        heading = stringResource(R.string.log_in),
        onBack = onBack,
        bottomLine = {
            OtherPageLine(
                question = stringResource(R.string.new_here),
                link = stringResource(R.string.create_account),
                enabled = idle,
                onClick = viewModel::showCreateAccount
            )
        }
    ) {
        EmailField(
            field = fields.email,
            error = state.emailError,
            enabled = idle,
            focus = fields.emailFocus,
            imeAction = ImeAction.Next,
            onImeAction = { fields.passwordFocus.requestFocus() }
        )
        Spacer(Modifier.height(14.dp))
        PasswordField(
            field = fields.password,
            shown = state.passwordShown,
            newPassword = false,
            error = state.passwordError,
            enabled = idle,
            focus = fields.passwordFocus,
            onToggle = viewModel::togglePassword,
            onDone = submit
        )
        LinkText(
            label = stringResource(R.string.forgot_password),
            enabled = idle,
            onClick = viewModel::openReset,
            modifier = Modifier
                .align(Alignment.End)
                .padding(vertical = 14.dp)
        )
        state.formError?.let {
            MistakeLine(stringResource(formMessage(it)), Modifier.padding(bottom = 8.dp))
        }
        MainButton(
            label = stringResource(
                when (state.busy) {
                    Busy.SENDING -> R.string.logging_in
                    Busy.GETTING_DATA -> R.string.getting_data
                    Busy.GOOGLE, null -> R.string.log_in
                }
            ),
            enabled = idle,
            onClick = submit
        )
        OtherWays(
            enabled = idle,
            onGoogle = onGoogle,
            // Opened from Settings, the back arrow is the way to stay a guest.
            onGuest = viewModel::continueAsGuest.takeIf { onBack == null },
            modifier = Modifier.padding(top = 22.dp)
        )
    }
}
