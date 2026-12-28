package com.luna.workoutjournal.ui.settings

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.luna.workoutjournal.R
import com.luna.workoutjournal.data.SyncStatus
import com.luna.workoutjournal.ui.account.LinkText
import com.luna.workoutjournal.ui.account.MistakeLine
import com.luna.workoutjournal.ui.account.PasswordField
import com.luna.workoutjournal.ui.account.formMessage
import com.luna.workoutjournal.ui.account.requestGoogleIdToken
import com.luna.workoutjournal.ui.components.Confirmation
import com.luna.workoutjournal.ui.components.KeyboardSafeDialog
import com.luna.workoutjournal.ui.components.privacyPolicyOpener
import com.luna.workoutjournal.ui.theme.Destructive

/** The Account section, last on the page, and what it asks over it. */
@Composable
internal fun AccountRows(
    page: SettingsUiState.Page,
    viewModel: SettingsViewModel,
    onSignIn: () -> Unit
) {
    val account = page.account ?: return
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = stringResource(R.string.account),
            style = MaterialTheme.typography.titleMedium
        )
        when (account) {
            is AccountSection.Guest -> {
                Text(
                    text = stringResource(
                        if (account.loginExpired) {
                            R.string.account_expired
                        } else {
                            R.string.account_guest
                        }
                    ),
                    style = MaterialTheme.typography.bodyLarge
                )
                AccountButton(R.string.sign_in, onSignIn)
            }

            is AccountSection.SignedIn -> SignedInRows(account, page, viewModel)
        }
    }
    Questions(account, page, viewModel)
}

@Composable
private fun SignedInRows(
    account: AccountSection.SignedIn,
    page: SettingsUiState.Page,
    viewModel: SettingsViewModel
) {
    Text(text = account.email, style = MaterialTheme.typography.bodyLarge)
    account.status?.let {
        Text(
            text = statusText(it),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
        )
    }
    page.deleteFailure?.let { MistakeLine(failureText(it)) }
    val enabled = !page.signingOut && page.deletion == null
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AccountButton(R.string.sign_out, viewModel::askSignOut, enabled = enabled)
        AccountButton(
            R.string.delete_account,
            viewModel::askDelete,
            enabled = enabled,
            destructive = true
        )
    }
}

/** A text button whose words line up with the text above it. */
@Composable
private fun AccountButton(
    label: Int,
    onClick: () -> Unit,
    enabled: Boolean = true,
    destructive: Boolean = false
) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .offset(x = (-12).dp)
            .heightIn(min = 48.dp),
        colors = if (destructive) {
            ButtonDefaults.textButtonColors(contentColor = Destructive)
        } else {
            ButtonDefaults.textButtonColors()
        }
    ) {
        Text(stringResource(label))
    }
}

/** Shown to everyone, signed in or not. */
@Composable
internal fun PrivacyPolicyLink() {
    LinkText(
        label = stringResource(R.string.privacy_policy),
        enabled = true,
        onClick = privacyPolicyOpener()
    )
}

@Composable
private fun statusText(status: SyncStatus) = when (status) {
    SyncStatus.Uploaded -> stringResource(R.string.sync_uploaded)

    is SyncStatus.Waiting ->
        pluralStringResource(R.plurals.sync_waiting, status.count, status.count)

    SyncStatus.CouldntSync -> stringResource(R.string.sync_failed)

    SyncStatus.NeedsUpdate -> stringResource(R.string.sync_needs_update)
}

@Composable
private fun failureText(failure: DeleteFailure) = stringResource(
    when (failure) {
        is DeleteFailure.NotStarted -> formMessage(failure.error)

        is DeleteFailure.Stopped ->
            if (failure.offline) {
                R.string.delete_account_stopped_offline
            } else {
                R.string.delete_account_stopped
            }
    }
)

@Composable
private fun Questions(
    account: AccountSection,
    page: SettingsUiState.Page,
    viewModel: SettingsViewModel
) {
    if (account !is AccountSection.SignedIn) return
    if (page.signOutAsked) {
        Confirmation(
            question = stringResource(R.string.sign_out_question),
            confirmLabel = stringResource(R.string.sign_out),
            onConfirm = viewModel::signOut,
            onCancel = viewModel::cancelSignOut,
            message = if (account.waiting == 0) {
                stringResource(R.string.sign_out_message)
            } else {
                pluralStringResource(
                    R.plurals.sign_out_waiting,
                    account.waiting,
                    account.waiting
                )
            }
        )
    }
    val activity = LocalActivity.current
    when (val deletion = page.deletion) {
        Deletion.Confirm -> Confirmation(
            question = stringResource(R.string.delete_account_question),
            confirmLabel = stringResource(R.string.delete_account),
            onConfirm = {
                activity?.let { viewModel.confirmDelete { requestGoogleIdToken(it) } }
            },
            onCancel = viewModel::cancelDelete,
            message = stringResource(R.string.delete_account_message)
        )

        is Deletion.Password -> PasswordQuestion(deletion, viewModel)

        // Nothing to press: it can't be left halfway.
        Deletion.Deleting -> AlertDialog(
            onDismissRequest = {},
            text = {
                Text(
                    text = stringResource(R.string.deleting_account),
                    style = MaterialTheme.typography.bodyLarge
                )
            },
            confirmButton = {}
        )

        // Google's chooser is over the page.
        Deletion.Google, null -> Unit
    }
}

@Composable
private fun PasswordQuestion(asked: Deletion.Password, viewModel: SettingsViewModel) {
    // Not saved with the screen.
    val password = rememberTextFieldState()
    val focus = remember { FocusRequester() }
    LaunchedEffect(password) {
        snapshotFlow { password.text.toString() }.collect(viewModel::onPassword)
    }
    val delete = { viewModel.deleteWithPassword(password.text.toString()) }

    KeyboardSafeDialog(
        title = stringResource(R.string.delete_account_question),
        onDismiss = viewModel::cancelDelete,
        confirmButton = {
            TextButton(
                onClick = delete,
                enabled = !asked.deleting,
                colors = ButtonDefaults.textButtonColors(contentColor = Destructive)
            ) {
                Text(
                    stringResource(
                        if (asked.deleting) R.string.deleting else R.string.delete_account
                    )
                )
            }
        },
        dismissButton = {
            TextButton(onClick = viewModel::cancelDelete, enabled = !asked.deleting) {
                Text(stringResource(R.string.cancel))
            }
        }
    ) {
        Text(
            text = stringResource(R.string.delete_account_password),
            style = MaterialTheme.typography.bodyLarge
        )
        PasswordField(
            field = password,
            shown = asked.shown,
            newPassword = false,
            error = asked.passwordError,
            enabled = !asked.deleting,
            focus = focus,
            onToggle = viewModel::togglePassword,
            onDone = delete
        )
        asked.error?.let { MistakeLine(stringResource(formMessage(it))) }
        // Inside the dialog's window, where the field is.
        LaunchedEffect(Unit) { focus.requestFocus() }
    }
}
