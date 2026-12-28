package com.luna.workoutjournal.ui.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.luna.workoutjournal.data.AccountResult
import com.luna.workoutjournal.data.AccountSignIn
import com.luna.workoutjournal.data.cloud.AccountError
import com.luna.workoutjournal.data.cloud.SyncMemory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** How long "Getting your data…" holds the page. The merge carries on after it. */
private const val MERGE_WAIT_MILLIS = 15_000L

enum class AccountPage { LOG_IN, CREATE_ACCOUNT }

/** What the buttons and fields are disabled for. */
enum class Busy { SENDING, GOOGLE, GETTING_DATA }

data class ResetState(
    val email: String,
    val emailError: EmailError? = null,
    val error: FormError? = null,
    val sending: Boolean = false,
    val sent: Boolean = false
)

data class AccountUiState(
    val page: AccountPage = AccountPage.LOG_IN,
    /** What the email field starts with when it is built. */
    val email: String = "",
    val passwordShown: Boolean = false,
    val busy: Busy? = null,
    val emailError: EmailError? = null,
    val passwordError: PasswordError? = null,
    val formError: FormError? = null,
    /** Goes up each time the form check fails, to move to the first field with an error. */
    val failedChecks: Int = 0,
    val reset: ResetState? = null,
    /** Signed in, or staying a guest: leave these pages. */
    val finished: Boolean = false
)

/** Behind Log in and Create account, which are one form in two wordings. */
class AccountViewModel(private val accounts: AccountSignIn, private val memory: SyncMemory) :
    ViewModel() {
    private val state = MutableStateFlow(AccountUiState())
    val uiState: StateFlow<AccountUiState> = state.asStateFlow()

    /** Kept only to tell an edit from a field reporting the text it already has. */
    private var password = ""

    private val idle get() = state.value.busy == null && !state.value.finished

    fun onEmail(text: String) {
        if (text == state.value.email) return
        state.update { it.copy(email = text, emailError = null, formError = null) }
    }

    fun onPassword(text: String) {
        if (text == password) return
        password = text
        state.update { it.copy(passwordError = null, formError = null) }
    }

    fun togglePassword() = state.update { it.copy(passwordShown = !it.passwordShown) }

    fun showCreateAccount() = show(AccountPage.CREATE_ACCOUNT)

    fun showLogIn() = show(AccountPage.LOG_IN)

    private fun show(page: AccountPage) {
        if (!idle) return
        password = ""
        state.update { AccountUiState(page = page, email = it.email) }
    }

    fun submit(email: String, password: String) {
        if (!idle) return
        this.password = password
        val page = state.value.page
        val emailError = checkEmail(email)
        val passwordError = checkPassword(password, page)
        state.update {
            it.copy(
                email = email,
                emailError = emailError,
                passwordError = passwordError,
                formError = null
            )
        }
        if (emailError != null || passwordError != null) {
            state.update { it.copy(failedChecks = it.failedChecks + 1) }
            return
        }
        state.update { it.copy(busy = Busy.SENDING) }
        viewModelScope.launch {
            enter(
                when (page) {
                    AccountPage.LOG_IN -> accounts.signIn(email.trim(), password)
                    AccountPage.CREATE_ACCOUNT -> accounts.createAccount(email.trim(), password)
                }
            )
        }
    }

    /** [requestToken] shows Google's account chooser. */
    fun google(requestToken: suspend () -> GoogleToken) {
        if (!idle) return
        state.update {
            it.copy(busy = Busy.GOOGLE, emailError = null, passwordError = null, formError = null)
        }
        viewModelScope.launch {
            when (val token = requestToken()) {
                is GoogleToken.Received -> enter(accounts.signInWithGoogle(token.idToken))

                GoogleToken.Cancelled -> state.update { it.copy(busy = null) }

                GoogleToken.Failed ->
                    state.update { it.copy(busy = null, formError = FormError.GOOGLE) }
            }
        }
    }

    fun continueAsGuest() {
        if (!idle) return
        memory.launchChoiceMade = true
        finish()
    }

    private suspend fun enter(result: AccountResult) {
        when (result) {
            AccountResult.Done -> getData()

            is AccountResult.AskToAdd -> {
                // The question is asked over the whole app. Cancel there signs out.
                accounts.switchQuestion.first { it == null }
                accounts.awaitChange()
                if (accounts.signedIn) getData() else state.update { it.copy(busy = null) }
            }

            is AccountResult.Failed -> state.update { it.refused(result.error) }
        }
    }

    private suspend fun getData() {
        memory.launchChoiceMade = true
        state.update { it.copy(busy = Busy.GETTING_DATA) }
        withTimeoutOrNull(MERGE_WAIT_MILLIS) { accounts.awaitMerge() }
        finish()
    }

    private fun finish() {
        // At first launch this lives as long as the activity: the password doesn't stay.
        password = ""
        state.update { it.copy(finished = true) }
    }

    private fun AccountUiState.refused(error: AccountError) = when (error) {
        AccountError.EMAIL_IN_USE -> copy(busy = null, emailError = EmailError.IN_USE)
        AccountError.EASY_PASSWORD -> copy(busy = null, passwordError = PasswordError.EASY)
        else -> copy(busy = null, formError = formError(error))
    }

    fun openReset() {
        if (idle) state.update { it.copy(reset = ResetState(it.email.trim())) }
    }

    fun closeReset() = state.update { it.copy(reset = null) }

    fun onResetEmail(text: String) = updateReset {
        if (text == it.email) it else it.copy(email = text, emailError = null, error = null)
    }

    fun sendReset(email: String) {
        val reset = state.value.reset ?: return
        if (reset.sending || reset.sent) return
        val emailError = checkEmail(email)
        val sending = emailError == null
        updateReset {
            it.copy(email = email, emailError = emailError, error = null, sending = sending)
        }
        if (!sending) return
        viewModelScope.launch {
            val result = accounts.sendReset(email.trim())
            updateReset {
                when (result) {
                    is AccountResult.Failed ->
                        it.copy(sending = false, error = formError(result.error))

                    else -> it.copy(sending = false, sent = true)
                }
            }
        }
    }

    /** Does nothing once the question is closed. */
    private fun updateReset(change: (ResetState) -> ResetState) =
        state.update { it.copy(reset = it.reset?.let(change)) }
}
