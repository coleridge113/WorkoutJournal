package com.luna.workoutjournal.ui.settings

import com.luna.workoutjournal.data.AppSettings
import com.luna.workoutjournal.data.DeleteResult
import com.luna.workoutjournal.data.FakeAccountSettings
import com.luna.workoutjournal.data.FakeSettingsRepository
import com.luna.workoutjournal.data.FakeWorkoutRepository
import com.luna.workoutjournal.data.SyncStatus
import com.luna.workoutjournal.data.cloud.Account
import com.luna.workoutjournal.data.cloud.AccountError
import com.luna.workoutjournal.domain.WeightUnit
import com.luna.workoutjournal.ui.account.FormError
import com.luna.workoutjournal.ui.account.GoogleToken
import com.luna.workoutjournal.ui.account.PasswordError
import com.luna.workoutjournal.ui.workout.BodyWeightQuestion
import com.luna.workoutjournal.ui.workout.WorkoutQueue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val settings = FakeSettingsRepository()
    private val workouts = FakeWorkoutRepository()
    private val queue = WorkoutQueue(CoroutineScope(dispatcher))
    private val accounts = FakeAccountSettings()
    private val ana = Account("ana", "ana@example.com", hasPassword = true)
    private val googleOnly = Account("gil", "gil@example.com", hasPassword = false)
    private val saved = AppSettings(WeightUnit.KG, 90, 70_000)

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun test(body: suspend TestScope.() -> Unit) = runTest(dispatcher) { body() }

    /** A ViewModel with the screen watching it. */
    private fun TestScope.watched(): SettingsViewModel {
        val viewModel = SettingsViewModel(settings, workouts, queue, accounts)
        backgroundScope.launch(dispatcher) { viewModel.uiState.collect {} }
        return viewModel
    }

    private suspend fun TestScope.opened(with: AppSettings = saved): SettingsViewModel {
        settings.saved.emit(with)
        return watched()
    }

    private val SettingsViewModel.page get() = uiState.value as SettingsUiState.Page

    private fun hold() {
        settings.gate = CompletableDeferred()
    }

    private fun release() {
        settings.gate?.complete(Unit)
    }

    @Test
    fun `loading, then filled`() = test {
        val viewModel = watched()
        assertEquals(SettingsUiState.Loading, viewModel.uiState.value)

        settings.saved.emit(saved)

        assertEquals(
            SettingsUiState.Page(
                WeightUnit.KG,
                bodyWeightGrams = 70_000,
                restSeconds = 90,
                account = AccountSection.Guest()
            ),
            viewModel.uiState.value
        )
    }

    @Test
    fun `a failed read can be tried again`() = test {
        settings.readFailing = true
        val viewModel = opened()
        assertEquals(SettingsUiState.Failed, viewModel.uiState.value)

        settings.readFailing = false
        viewModel.retry()

        assertEquals(90, viewModel.page.restSeconds)
    }

    @Test
    fun `the unit and the rest are saved`() = test {
        val viewModel = opened()

        viewModel.setUnit(WeightUnit.LBS)
        viewModel.longerRest()
        viewModel.shorterRest()

        assertEquals(
            listOf("setUnit LBS", "setDefaultRest 105", "setDefaultRest 90"),
            settings.writes
        )
        assertEquals(WeightUnit.LBS, viewModel.page.unit)
    }

    @Test
    fun `choosing what is chosen saves nothing`() = test {
        val viewModel = opened()

        viewModel.setUnit(WeightUnit.KG)

        assertTrue(settings.writes.isEmpty())
    }

    @Test
    fun `quick taps show at once and are saved in order`() = test {
        val viewModel = opened()
        hold()

        repeat(3) { viewModel.longerRest() }
        assertEquals(135, viewModel.page.restSeconds)

        release()
        assertEquals(
            listOf("setDefaultRest 105", "setDefaultRest 120", "setDefaultRest 135"),
            settings.writes
        )
        assertEquals(135, viewModel.page.restSeconds)
    }

    // A merge from the cloud changes what is saved while the page is open.
    @Test
    fun `what was tapped and saved gives way to a later change`() = test {
        val viewModel = opened()
        viewModel.setUnit(WeightUnit.LBS)
        viewModel.longerRest()

        settings.saved.emit(saved.copy(unit = WeightUnit.KG, defaultRestSeconds = 30))

        assertEquals(WeightUnit.KG, viewModel.page.unit)
        assertEquals(30, viewModel.page.restSeconds)
        viewModel.longerRest()
        assertEquals("setDefaultRest 45", settings.writes.last())
    }

    @Test
    fun `the rest stops at both ends`() = test {
        val viewModel = opened(saved.copy(defaultRestSeconds = 600))
        viewModel.longerRest()
        assertTrue(settings.writes.isEmpty())

        settings.saved.emit(saved.copy(defaultRestSeconds = 0))
        val other = watched()
        other.shorterRest()

        assertTrue(settings.writes.isEmpty())
        assertEquals(0, other.page.restSeconds)
    }

    @Test
    fun `a failed save returns to what is saved`() = test {
        val viewModel = opened()
        settings.failing = true
        hold()

        viewModel.setUnit(WeightUnit.LBS)
        viewModel.longerRest()
        assertEquals(WeightUnit.LBS, viewModel.page.unit)
        assertEquals(105, viewModel.page.restSeconds)
        release()

        assertEquals(WeightUnit.KG, viewModel.page.unit)
        assertEquals(90, viewModel.page.restSeconds)
        assertTrue(viewModel.page.saveFailed)

        settings.failing = false
        viewModel.longerRest()
        assertEquals(false, viewModel.page.saveFailed)
    }

    @Test
    fun `the body weight is asked for and cancelled`() = test {
        val viewModel = opened()

        viewModel.askBodyWeight()
        assertEquals(BodyWeightQuestion(70_000), viewModel.page.bodyWeight)
        viewModel.cancelBodyWeight()

        assertNull(viewModel.page.bodyWeight)
        assertTrue(workouts.writes.isEmpty())
    }

    @Test
    fun `the body weight is saved through the workouts, which counts it`() = test {
        val viewModel = opened()
        viewModel.askBodyWeight()
        workouts.gate = CompletableDeferred()

        viewModel.saveBodyWeight(72_000)
        assertEquals(true, viewModel.page.bodyWeight?.saving)
        viewModel.saveBodyWeight(73_000)
        workouts.gate?.complete(Unit)

        assertEquals(listOf("setBodyWeight 72000"), workouts.writes)
        assertNull(viewModel.page.bodyWeight)
    }

    @Test
    fun `a failed body weight keeps the question open`() = test {
        val viewModel = opened()
        viewModel.askBodyWeight()
        workouts.failing = true

        viewModel.saveBodyWeight(72_000)

        assertEquals(BodyWeightQuestion(70_000, failed = true), viewModel.page.bodyWeight)
    }

    @Test
    fun `a body weight that fails after Cancel is still said`() = test {
        val viewModel = opened()
        viewModel.askBodyWeight()
        workouts.gate = CompletableDeferred()
        workouts.failing = true

        viewModel.saveBodyWeight(72_000)
        viewModel.cancelBodyWeight()
        assertFalse(viewModel.page.saveFailed)
        workouts.gate?.complete(Unit)

        assertNull(viewModel.page.bodyWeight)
        assertTrue(viewModel.page.saveFailed)

        workouts.failing = false
        viewModel.askBodyWeight()
        viewModel.saveBodyWeight(72_000)

        assertFalse(viewModel.page.saveFailed)
    }

    @Test
    fun `a body weight out of range is refused`() = test {
        val viewModel = opened()
        viewModel.askBodyWeight()

        viewModel.saveBodyWeight(19_999)
        viewModel.saveBodyWeight(300_001)

        assertTrue(workouts.writes.isEmpty())
        assertEquals(BodyWeightQuestion(70_000), viewModel.page.bodyWeight)
    }

    private val SettingsViewModel.signedIn get() = page.account as AccountSection.SignedIn

    private suspend fun TestScope.signedIn(account: Account = ana): SettingsViewModel {
        accounts.account.value = account
        return opened()
    }

    private val noToken: suspend () -> GoogleToken = { error("Google wasn't to be asked") }

    @Test
    fun `a guest row, and one asking to sign in again`() = test {
        val viewModel = opened()
        assertEquals(AccountSection.Guest(), viewModel.page.account)

        accounts.loginExpired.value = true

        assertEquals(AccountSection.Guest(loginExpired = true), viewModel.page.account)
    }

    @Test
    fun `the signed in row holds the email`() = test {
        val viewModel = signedIn()

        assertEquals(
            AccountSection.SignedIn(ana.email, hasPassword = true, status = null, waiting = 0),
            viewModel.page.account
        )
    }

    @Test
    fun `each status reaches the row`() = test {
        val viewModel = signedIn()

        listOf(
            SyncStatus.Uploaded,
            SyncStatus.Waiting(3),
            SyncStatus.CouldntSync,
            SyncStatus.NeedsUpdate,
            null
        ).forEach {
            accounts.syncStatus.value = it
            assertEquals(it, viewModel.signedIn.status)
        }
    }

    @Test
    fun `signing out asks first, with the number not uploaded`() = test {
        accounts.waitingCount.value = 2
        val viewModel = signedIn()

        viewModel.askSignOut()
        assertTrue(viewModel.page.signOutAsked)
        assertEquals(2, viewModel.signedIn.waiting)
        accounts.waitingCount.value = 3
        assertEquals(3, viewModel.signedIn.waiting)
        viewModel.cancelSignOut()

        assertFalse(viewModel.page.signOutAsked)
        assertTrue(accounts.calls.isEmpty())
    }

    @Test
    fun `signing out happens once, and leaves a guest`() = test {
        val viewModel = signedIn()
        accounts.gate = CompletableDeferred()
        viewModel.askSignOut()

        viewModel.signOut()
        viewModel.signOut()
        assertTrue(viewModel.page.signingOut)
        assertFalse(viewModel.page.signOutAsked)
        viewModel.askDelete()
        assertNull(viewModel.page.deletion)
        accounts.gate?.complete(Unit)

        assertEquals(listOf("signOut"), accounts.calls)
        assertFalse(viewModel.page.signingOut)
        assertEquals(AccountSection.Guest(), viewModel.page.account)
    }

    @Test
    fun `deleting asks first, and can be left`() = test {
        val viewModel = signedIn()

        viewModel.askDelete()
        assertEquals(Deletion.Confirm, viewModel.page.deletion)
        viewModel.cancelDelete()

        assertNull(viewModel.page.deletion)
        assertTrue(accounts.calls.isEmpty())
    }

    @Test
    fun `an account with a password is asked for it`() = test {
        val viewModel = signedIn()
        viewModel.askDelete()

        viewModel.confirmDelete(noToken)

        assertEquals(Deletion.Password(), viewModel.page.deletion)
        viewModel.togglePassword()
        assertEquals(Deletion.Password(shown = true), viewModel.page.deletion)
        viewModel.cancelDelete()
        assertNull(viewModel.page.deletion)
    }

    private suspend fun TestScope.askedForPassword(): SettingsViewModel {
        val viewModel = signedIn()
        viewModel.askDelete()
        viewModel.confirmDelete(noToken)
        return viewModel
    }

    @Test
    fun `an empty password deletes nothing`() = test {
        val viewModel = askedForPassword()

        viewModel.deleteWithPassword("")

        assertEquals(
            Deletion.Password(passwordError = PasswordError.EMPTY),
            viewModel.page.deletion
        )
        assertTrue(accounts.calls.isEmpty())
        viewModel.onPassword("p")
        assertEquals(Deletion.Password(), viewModel.page.deletion)
    }

    @Test
    fun `deleting with the password happens once and can't be left halfway`() = test {
        val viewModel = askedForPassword()
        accounts.gate = CompletableDeferred()

        viewModel.deleteWithPassword("secret")
        viewModel.deleteWithPassword("secret")
        viewModel.cancelDelete()
        assertEquals(Deletion.Password(deleting = true), viewModel.page.deletion)
        accounts.gate?.complete(Unit)

        assertEquals(listOf("delete password secret"), accounts.calls)
        assertNull(viewModel.page.deletion)
        assertNull(viewModel.page.deleteFailure)
        assertEquals(AccountSection.Guest(), viewModel.page.account)
    }

    @Test
    fun `a wrong password shows its message until it is edited`() = test {
        val viewModel = askedForPassword()
        accounts.deleteResult = DeleteResult.NotStarted(AccountError.WRONG_CREDENTIALS)
        viewModel.onPassword("secret")

        viewModel.deleteWithPassword("secret")

        assertEquals(
            Deletion.Password(error = FormError.WRONG_CREDENTIALS),
            viewModel.page.deletion
        )
        viewModel.onPassword("secret")
        assertEquals(
            Deletion.Password(error = FormError.WRONG_CREDENTIALS),
            viewModel.page.deletion
        )
        viewModel.onPassword("secret2")
        assertEquals(Deletion.Password(), viewModel.page.deletion)
    }

    @Test
    fun `a deletion that stopped partway says so and is offered again`() = test {
        val viewModel = askedForPassword()
        accounts.deleteResult = DeleteResult.Stopped(offline = true)

        viewModel.deleteWithPassword("secret")

        assertNull(viewModel.page.deletion)
        assertEquals(DeleteFailure.Stopped(offline = true), viewModel.page.deleteFailure)
        viewModel.askDelete()
        assertEquals(Deletion.Confirm, viewModel.page.deletion)
        assertNull(viewModel.page.deleteFailure)
    }

    private suspend fun TestScope.confirmedWithGoogle(
        token: suspend () -> GoogleToken
    ): SettingsViewModel {
        val viewModel = signedIn(googleOnly)
        viewModel.askDelete()
        viewModel.confirmDelete(token)
        return viewModel
    }

    @Test
    fun `an account without a password is asked by Google`() = test {
        accounts.gate = CompletableDeferred()
        val token = CompletableDeferred<GoogleToken>()
        val viewModel = confirmedWithGoogle { token.await() }
        assertEquals(Deletion.Google, viewModel.page.deletion)

        token.complete(GoogleToken.Received("token"))
        assertEquals(Deletion.Deleting, viewModel.page.deletion)
        viewModel.cancelDelete()
        assertEquals(Deletion.Deleting, viewModel.page.deletion)
        accounts.gate?.complete(Unit)

        assertEquals(listOf("delete google token"), accounts.calls)
        assertNull(viewModel.page.deletion)
        assertEquals(AccountSection.Guest(), viewModel.page.account)
    }

    @Test
    fun `backing out of Google says nothing`() = test {
        val viewModel = confirmedWithGoogle { GoogleToken.Cancelled }

        assertNull(viewModel.page.deletion)
        assertNull(viewModel.page.deleteFailure)
        assertTrue(accounts.calls.isEmpty())
    }

    @Test
    fun `a failure at Google shows its message`() = test {
        val viewModel = confirmedWithGoogle { GoogleToken.Failed }

        assertEquals(DeleteFailure.NotStarted(FormError.GOOGLE), viewModel.page.deleteFailure)
        assertTrue(accounts.calls.isEmpty())
    }

    @Test
    fun `a deletion Google's account can't start shows why`() = test {
        accounts.deleteResult = DeleteResult.NotStarted(AccountError.OFFLINE)

        val viewModel = confirmedWithGoogle { GoogleToken.Received("token") }

        assertNull(viewModel.page.deletion)
        assertEquals(DeleteFailure.NotStarted(FormError.OFFLINE), viewModel.page.deleteFailure)
        viewModel.askSignOut()
        assertNull(viewModel.page.deleteFailure)
    }

    @Test
    fun `a login that expires takes its questions with it`() = test {
        val viewModel = signedIn()
        viewModel.askSignOut()

        accounts.account.value = null

        assertFalse(viewModel.page.signOutAsked)
        assertNull(viewModel.page.deletion)
    }
}
