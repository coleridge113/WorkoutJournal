package com.luna.workoutjournal.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.luna.workoutjournal.data.AccountSettings
import com.luna.workoutjournal.data.AppSettings
import com.luna.workoutjournal.data.DeleteResult
import com.luna.workoutjournal.data.SettingsRepository
import com.luna.workoutjournal.data.SyncStatus
import com.luna.workoutjournal.data.WorkoutRepository
import com.luna.workoutjournal.data.cloud.Proof
import com.luna.workoutjournal.domain.BODY_WEIGHT_GRAMS
import com.luna.workoutjournal.domain.WeightUnit
import com.luna.workoutjournal.domain.longerRest
import com.luna.workoutjournal.domain.shorterRest
import com.luna.workoutjournal.ui.account.AccountPage
import com.luna.workoutjournal.ui.account.FormError
import com.luna.workoutjournal.ui.account.GoogleToken
import com.luna.workoutjournal.ui.account.PasswordError
import com.luna.workoutjournal.ui.account.checkPassword
import com.luna.workoutjournal.ui.account.formError
import com.luna.workoutjournal.ui.workout.BodyWeightQuestion
import com.luna.workoutjournal.ui.workout.WorkoutQueue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the Account section is about. */
sealed interface AccountSection {
    /** [loginExpired] asks to sign in again. */
    data class Guest(val loginExpired: Boolean = false) : AccountSection

    data class SignedIn(
        val email: String,
        /** Decides what is asked before deleting. */
        val hasPassword: Boolean,
        /** Null shows no line. */
        val status: SyncStatus?,
        /** Changes not uploaded yet. */
        val waiting: Int
    ) : AccountSection {
        // Never the email.
        override fun toString() = "SignedIn"
    }
}

/** How far deleting the account has got. */
sealed interface Deletion {
    /** "Delete account?" */
    data object Confirm : Deletion

    data class Password(
        val shown: Boolean = false,
        val passwordError: PasswordError? = null,
        val error: FormError? = null,
        val deleting: Boolean = false
    ) : Deletion

    /** Google's account chooser is up. */
    data object Google : Deletion

    /** Confirmed with Google, and on its way. */
    data object Deleting : Deletion
}

/** Why the account is still there, for the section to say. */
sealed interface DeleteFailure {
    /** Nothing was deleted. */
    data class NotStarted(val error: FormError) : DeleteFailure

    /** Some of the cloud copy may be gone. */
    data class Stopped(val offline: Boolean) : DeleteFailure
}

sealed interface SettingsUiState {
    data object Loading : SettingsUiState

    data object Failed : SettingsUiState

    data class Page(
        val unit: WeightUnit,
        /** Null until it is given. */
        val bodyWeightGrams: Long?,
        /** The default rest; 0 is off. */
        val restSeconds: Int,
        /** Set while asking for the body weight. */
        val bodyWeight: BodyWeightQuestion? = null,
        val saveFailed: Boolean = false,
        /** Null until it is read. */
        val account: AccountSection? = null,
        /** Set while asking whether to sign out. */
        val signOutAsked: Boolean = false,
        val signingOut: Boolean = false,
        val deletion: Deletion? = null,
        val deleteFailure: DeleteFailure? = null
    ) : SettingsUiState
}

private data class Screen(
    /** Tapped here, which is ahead of the saved one while saving. */
    val unit: WeightUnit? = null,
    val restSeconds: Int? = null,
    val bodyWeightOpen: Boolean = false,
    val bodyWeightSaving: Boolean = false,
    val bodyWeightFailed: Boolean = false,
    val saveFailed: Boolean = false,
    val signOutAsked: Boolean = false,
    val signingOut: Boolean = false,
    val deletion: Deletion? = null,
    val deleteFailure: DeleteFailure? = null
)

/** The Settings page. Saves go through [queue], so they land in order and outlive the page. */
class SettingsViewModel(
    private val settings: SettingsRepository,
    private val workouts: WorkoutRepository,
    private val queue: WorkoutQueue,
    private val accounts: AccountSettings
) : ViewModel() {
    private val screen = MutableStateFlow(Screen())
    private val attempt = MutableStateFlow(0)

    /** What is saved, as of the last read. */
    private var saved: AppSettings? = null

    /** Null while loading. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val read: Flow<Result<AppSettings>?> = attempt.flatMapLatest {
        settings.settings
            .onEach {
                saved = it
                caughtUp(it)
            }
            .map<AppSettings, Result<AppSettings>?> { Result.success(it) }
            .catch { emit(Result.failure(it)) }
            .onStart { emit(null) }
    }

    /** The Account section as of the last read. */
    private var section: AccountSection? = null

    /** What was last in the password field, to tell an edit from a report of it. */
    private var typed = ""

    /** Null until it is read. */
    private val account: Flow<AccountSection?> =
        combine(
            accounts.account,
            accounts.loginExpired,
            // The status can take a moment, and the rest of the section needn't wait.
            accounts.syncStatus.onStart { emit(null) },
            accounts.waitingCount.onStart { emit(0) }
        ) { account, expired, status, waiting ->
            if (account == null) {
                AccountSection.Guest(expired)
            } else {
                AccountSection.SignedIn(account.email, account.hasPassword, status, waiting)
            }
        }
            .onEach {
                section = it
                // Nothing is left to ask about, or to say, without an account.
                if (it is AccountSection.Guest) {
                    screen.update { shown ->
                        shown.copy(signOutAsked = false, deletion = null, deleteFailure = null)
                    }
                }
            }
            .map<AccountSection, AccountSection?> { it }
            // The rest of the page works without it.
            .catch { emit(null) }
            .onStart { emit(null) }

    val uiState: StateFlow<SettingsUiState> =
        combine(screen, read, account, ::state)
            .stateIn(viewModelScope, SharingStarted.Lazily, SettingsUiState.Loading)

    private fun state(
        screen: Screen,
        read: Result<AppSettings>?,
        account: AccountSection?
    ): SettingsUiState {
        if (read == null) return SettingsUiState.Loading
        val saved = read.getOrNull() ?: return SettingsUiState.Failed
        return SettingsUiState.Page(
            unit = screen.unit ?: saved.unit,
            bodyWeightGrams = saved.bodyWeightGrams,
            restSeconds = screen.restSeconds ?: saved.defaultRestSeconds,
            bodyWeight =
                BodyWeightQuestion(
                    saved.bodyWeightGrams,
                    screen.bodyWeightSaving,
                    screen.bodyWeightFailed
                ).takeIf { screen.bodyWeightOpen },
            saveFailed = screen.saveFailed,
            account = account,
            signOutAsked = screen.signOutAsked,
            signingOut = screen.signingOut,
            deletion = screen.deletion,
            deleteFailure = screen.deleteFailure
        )
    }

    /** The account signed in, or null for a guest or while signing out. */
    private val signedIn
        get() = (section as? AccountSection.SignedIn).takeUnless { screen.value.signingOut }

    fun askSignOut() {
        if (signedIn == null || screen.value.deletion != null) return
        screen.update { it.copy(signOutAsked = true, deleteFailure = null) }
    }

    fun cancelSignOut() = screen.update { it.copy(signOutAsked = false) }

    fun signOut() {
        if (!screen.value.signOutAsked || screen.value.signingOut) return
        screen.update { it.copy(signOutAsked = false, signingOut = true) }
        viewModelScope.launch {
            accounts.signOut()
            screen.update { it.copy(signingOut = false) }
        }
    }

    fun askDelete() {
        if (signedIn == null || screen.value.deletion != null) return
        screen.update {
            it.copy(signOutAsked = false, deletion = Deletion.Confirm, deleteFailure = null)
        }
    }

    /** Once it is on its way, it can't be left. */
    fun cancelDelete() = screen.update {
        when (val deletion = it.deletion) {
            Deletion.Confirm -> it.copy(deletion = null)
            is Deletion.Password -> if (deletion.deleting) it else it.copy(deletion = null)
            Deletion.Google, Deletion.Deleting, null -> it
        }
    }

    /**
     * Goes on to the password, or to Google for an account without one.
     * [requestToken] shows Google's account chooser.
     */
    fun confirmDelete(requestToken: suspend () -> GoogleToken) {
        val account = signedIn ?: return
        if (screen.value.deletion != Deletion.Confirm) return
        if (account.hasPassword) {
            typed = ""
            screen.update { it.copy(deletion = Deletion.Password()) }
            return
        }
        screen.update { it.copy(deletion = Deletion.Google) }
        viewModelScope.launch {
            when (val token = requestToken()) {
                is GoogleToken.Received -> {
                    screen.update { it.copy(deletion = Deletion.Deleting) }
                    val result = accounts.deleteAccount(Proof.Google(token.idToken))
                    screen.update { it.copy(deletion = null, deleteFailure = failure(result)) }
                }

                GoogleToken.Cancelled -> screen.update { it.copy(deletion = null) }

                GoogleToken.Failed -> screen.update {
                    it.copy(
                        deletion = null,
                        deleteFailure = DeleteFailure.NotStarted(FormError.GOOGLE)
                    )
                }
            }
        }
    }

    fun onPassword(text: String) {
        if (text == typed) return
        typed = text
        updatePassword { it.copy(passwordError = null, error = null) }
    }

    fun togglePassword() = updatePassword { it.copy(shown = !it.shown) }

    fun deleteWithPassword(password: String) {
        val asked = screen.value.deletion as? Deletion.Password ?: return
        if (asked.deleting) return
        typed = password
        val passwordError = checkPassword(password, AccountPage.LOG_IN)
        val sending = passwordError == null
        updatePassword {
            it.copy(passwordError = passwordError, error = null, deleting = sending)
        }
        if (!sending) return
        viewModelScope.launch {
            val result = accounts.deleteAccount(Proof.Password(password))
            if (result is DeleteResult.NotStarted) {
                // Nothing is gone, so the question stays, with what was typed.
                updatePassword { it.copy(deleting = false, error = formError(result.error)) }
            } else {
                typed = ""
                screen.update { it.copy(deletion = null, deleteFailure = failure(result)) }
            }
        }
    }

    /** Does nothing unless the password is being asked for. */
    private fun updatePassword(change: (Deletion.Password) -> Deletion.Password) = screen.update {
        val asked = it.deletion as? Deletion.Password ?: return@update it
        it.copy(deletion = change(asked))
    }

    private fun failure(result: DeleteResult): DeleteFailure? = when (result) {
        DeleteResult.Done -> null
        is DeleteResult.NotStarted -> DeleteFailure.NotStarted(formError(result.error))
        is DeleteResult.Stopped -> DeleteFailure.Stopped(result.offline)
    }

    fun retry() = attempt.update { it + 1 }

    fun setUnit(unit: WeightUnit) {
        val saved = saved ?: return
        if (unit == (screen.value.unit ?: saved.unit)) return
        screen.update { it.copy(unit = unit, saveFailed = false) }
        // A newer tap still being saved keeps what it shows.
        save({ settings.setUnit(unit) }) {
            if (it.unit == unit) it.copy(unit = null) else it
        }
    }

    fun longerRest() = step(::longerRest)

    fun shorterRest() = step(::shorterRest)

    /** Counted from what is shown, so quick taps each count. */
    private fun step(next: (Int) -> Int) {
        val saved = saved ?: return
        val shown = screen.value.restSeconds ?: saved.defaultRestSeconds
        val seconds = next(shown)
        if (seconds == shown) return
        screen.update { it.copy(restSeconds = seconds, saveFailed = false) }
        save({ settings.setDefaultRest(seconds) }) {
            if (it.restSeconds == seconds) it.copy(restSeconds = null) else it
        }
    }

    /** [dropped] takes back what was tapped once it has failed to save. */
    private fun save(write: suspend () -> Unit, dropped: (Screen) -> Screen) {
        val done = queue.submit(write)
        viewModelScope.launch {
            if (done.await().isFailure) {
                screen.update { dropped(it).copy(saveFailed = true) }
            } else {
                // Taps that ended where they began may bring no new read.
                saved?.let(::caughtUp)
            }
        }
    }

    /**
     * Forgets a tapped value once it is the saved one, so that a later change from
     * elsewhere, such as a merge, shows.
     */
    private fun caughtUp(read: AppSettings) = screen.update {
        it.copy(
            unit = it.unit.takeUnless { unit -> unit == read.unit },
            restSeconds = it.restSeconds.takeUnless { rest -> rest == read.defaultRestSeconds }
        )
    }

    fun askBodyWeight() {
        screen.update { it.copy(bodyWeightOpen = true, bodyWeightFailed = false) }
    }

    fun cancelBodyWeight() {
        screen.update { it.copy(bodyWeightOpen = false, bodyWeightFailed = false) }
    }

    /** Saved by the workouts, which count it for an unfinished one too. */
    fun saveBodyWeight(grams: Long) {
        if (screen.value.bodyWeightSaving || grams !in BODY_WEIGHT_GRAMS) return
        // Held open until the save is done, so a failed one can be tried again.
        screen.update { it.copy(bodyWeightSaving = true, bodyWeightFailed = false) }
        val done = queue.submit { workouts.setBodyWeight(grams) }
        viewModelScope.launch {
            val failed = done.await().isFailure
            screen.update {
                it.copy(
                    bodyWeightSaving = false,
                    bodyWeightFailed = failed,
                    bodyWeightOpen = failed && it.bodyWeightOpen
                )
            }
        }
    }
}
