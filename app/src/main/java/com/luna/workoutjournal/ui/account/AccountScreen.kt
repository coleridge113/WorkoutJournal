package com.luna.workoutjournal.ui.account

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalAutofillManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.koin.compose.viewmodel.koinViewModel

/**
 * Log in and Create account. With no [onBack] this is the first launch, which offers
 * to carry on as a guest; [onDone] leaves it, signed in or not.
 */
@Composable
fun AccountScreen(
    onDone: () -> Unit,
    onBack: (() -> Unit)? = null,
    viewModel: AccountViewModel = koinViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val activity = LocalActivity.current
    val autofill = LocalAutofillManager.current
    val done by rememberUpdatedState(onDone)

    LaunchedEffect(state.finished) {
        if (state.finished) {
            // Signed in: a password manager may offer to save what was typed.
            if (state.busy == Busy.GETTING_DATA) autofill?.commit()
            done()
        }
    }
    BackHandler(
        enabled = state.page == AccountPage.CREATE_ACCOUNT && state.busy == null,
        onBack = viewModel::showLogIn
    )

    val google = {
        activity?.let { viewModel.google { requestGoogleIdToken(it) } }
        Unit
    }
    // Each page has fields of its own, starting with the email typed so far.
    key(state.page) {
        val email = rememberTextFieldState(state.email)
        // Not saved with the screen, unlike the email.
        val password = remember { TextFieldState() }
        val fields =
            remember(email, password) {
                AccountFields(email, password, FocusRequester(), FocusRequester())
            }
        LaunchedEffect(fields) {
            snapshotFlow { fields.typedEmail }.collect(viewModel::onEmail)
        }
        LaunchedEffect(fields) {
            snapshotFlow { fields.typedPassword }.collect(viewModel::onPassword)
        }
        LaunchedEffect(state.failedChecks) {
            if (state.failedChecks == 0) return@LaunchedEffect
            if (state.emailError != null) {
                fields.emailFocus.requestFocus()
            } else if (state.passwordError != null) {
                fields.passwordFocus.requestFocus()
            }
        }
        when (state.page) {
            AccountPage.LOG_IN -> LoginScreen(state, fields, viewModel, google, onBack)

            AccountPage.CREATE_ACCOUNT ->
                CreateAccountScreen(state, fields, viewModel, google, onBack)
        }
    }
    state.reset?.let {
        ResetPassword(it, viewModel::onResetEmail, viewModel::sendReset, viewModel::closeReset)
    }
}
