package com.luna.workoutjournal.ui.account

import com.luna.workoutjournal.data.AccountResult
import com.luna.workoutjournal.data.FakeAccountSignIn
import com.luna.workoutjournal.data.cloud.AccountError
import com.luna.workoutjournal.data.cloud.FakeSyncMemory
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private const val ANA = "ana@example.com"

@OptIn(ExperimentalCoroutinesApi::class)
class AccountViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val accounts = FakeAccountSignIn()
    private val memory = FakeSyncMemory()
    private val viewModel by lazy { AccountViewModel(accounts, memory) }
    private val state get() = viewModel.uiState.value

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun test(body: suspend TestScope.() -> Unit) = runTest(dispatcher) { body() }

    private fun TestScope.submit(email: String = ANA, password: String = "long enough") {
        viewModel.submit(email, password)
        runCurrent()
    }

    private fun failed(error: AccountError) {
        accounts.result = AccountResult.Failed(error)
    }

    @Test
    fun `an empty form asks for both, and sends nothing`() = test {
        submit("  ", "")

        assertEquals(EmailError.EMPTY, state.emailError)
        assertEquals(PasswordError.EMPTY, state.passwordError)
        assertEquals(1, state.failedChecks)
        assertEquals(emptyList<String>(), accounts.calls)
    }

    @Test
    fun `an email has to look like one`() = test {
        for (email in listOf("ana", "ana@", "ana@example", "an a@example.com")) {
            submit(email)

            assertEquals(email, EmailError.INVALID, state.emailError)
        }
        assertEquals(emptyList<String>(), accounts.calls)
    }

    @Test
    fun `spaces around the email are ignored`() = test {
        submit("  $ANA ")

        assertEquals(listOf("signIn $ANA long enough"), accounts.calls)
    }

    @Test
    fun `logging in takes any password, a new account needs 8 characters`() = test {
        failed(AccountError.WRONG_CREDENTIALS)
        submit(password = "x")
        assertNull(state.passwordError)

        viewModel.showCreateAccount()
        for (password in listOf("", "1234567")) {
            submit(password = password)

            assertEquals(PasswordError.SHORT, state.passwordError)
        }
        submit(password = "12345678")

        assertNull(state.passwordError)
        assertEquals("createAccount $ANA 12345678", accounts.calls.last())
    }

    @Test
    fun `a double tap sends once`() = test {
        accounts.gate = CompletableDeferred()

        viewModel.submit(ANA, "long enough")
        viewModel.submit(ANA, "long enough")
        viewModel.google { GoogleToken.Received("token") }
        viewModel.continueAsGuest()
        viewModel.showCreateAccount()
        runCurrent()

        assertEquals(listOf("signIn $ANA long enough"), accounts.calls)
        assertEquals(Busy.SENDING, state.busy)
        assertEquals(AccountPage.LOG_IN, state.page)
        assertFalse(state.finished)
    }

    @Test
    fun `each refusal has its message, and the typed email is kept`() = test {
        val shown = mapOf(
            AccountError.WRONG_CREDENTIALS to FormError.WRONG_CREDENTIALS,
            AccountError.TOO_MANY_TRIES to FormError.TOO_MANY_TRIES,
            AccountError.OFFLINE to FormError.OFFLINE,
            AccountError.GOOGLE to FormError.GOOGLE,
            AccountError.OTHER to FormError.OTHER
        )
        for ((error, message) in shown) {
            failed(error)
            submit()

            assertEquals(message, state.formError)
            assertEquals(ANA, state.email)
            assertNull(state.busy)
            assertFalse(state.finished)
        }
        assertFalse(memory.launchChoiceMade)
    }

    @Test
    fun `an email in use and an easy password show under their fields`() = test {
        viewModel.showCreateAccount()

        failed(AccountError.EMAIL_IN_USE)
        submit()
        assertEquals(EmailError.IN_USE, state.emailError)
        assertNull(state.formError)

        failed(AccountError.EASY_PASSWORD)
        submit()
        assertNull(state.emailError)
        assertEquals(PasswordError.EASY, state.passwordError)
        assertNull(state.formError)
    }

    @Test
    fun `an error clears when its field is edited`() = test {
        submit("ana", "")
        viewModel.onEmail("ana@")
        assertNull(state.emailError)
        assertEquals(PasswordError.EMPTY, state.passwordError)

        viewModel.onPassword("p")
        assertNull(state.passwordError)

        failed(AccountError.OFFLINE)
        submit()
        viewModel.onPassword("long enough!")
        assertNull(state.formError)
    }

    @Test
    fun `the fields reporting the text already there clears nothing`() = test {
        failed(AccountError.WRONG_CREDENTIALS)
        submit()

        viewModel.onEmail(ANA)
        viewModel.onPassword("long enough")

        assertEquals(FormError.WRONG_CREDENTIALS, state.formError)
    }

    @Test
    fun `changing page keeps the email and clears the password and errors`() = test {
        viewModel.onEmail("ana")
        viewModel.onPassword("secret")
        viewModel.togglePassword()
        submit("ana", "")

        viewModel.showCreateAccount()

        assertEquals(
            AccountUiState(page = AccountPage.CREATE_ACCOUNT, email = "ana"),
            state
        )
        viewModel.showLogIn()
        assertEquals(AccountUiState(email = "ana"), state)
    }

    @Test
    fun `signing in shows Getting your data until the merge ends`() = test {
        accounts.merge = CompletableDeferred()

        submit()
        assertEquals(Busy.GETTING_DATA, state.busy)
        assertTrue(memory.launchChoiceMade)
        assertFalse(state.finished)

        accounts.merge?.complete(Unit)
        runCurrent()
        assertTrue(state.finished)
    }

    @Test
    fun `the app opens after 15 seconds whatever the merge does`() = test {
        accounts.merge = CompletableDeferred()

        submit()
        advanceTimeBy(14_999)
        runCurrent()
        assertFalse(state.finished)

        advanceTimeBy(2)
        assertTrue(state.finished)
        // The merge itself carries on.
        assertTrue(accounts.merge!!.isActive)
    }

    @Test
    fun `the switch question holds the page until Add`() = test {
        accounts.result = AccountResult.AskToAdd(ANA)

        submit()
        assertEquals(Busy.SENDING, state.busy)
        assertFalse(memory.launchChoiceMade)

        accounts.answerSwitch(add = true)
        runCurrent()

        assertTrue(state.finished)
        assertTrue(memory.launchChoiceMade)
    }

    @Test
    fun `Cancel at the switch question goes back to the form`() = test {
        accounts.result = AccountResult.AskToAdd(ANA)
        submit()

        accounts.answerSwitch(add = false)
        runCurrent()

        assertNull(state.busy)
        assertFalse(state.finished)
        assertFalse(memory.launchChoiceMade)
    }

    @Test
    fun `Google signs in with the token it gives`() = test {
        viewModel.google { GoogleToken.Received("token") }
        runCurrent()

        assertEquals(listOf("google token"), accounts.calls)
        assertTrue(state.finished)
    }

    @Test
    fun `backing out of Google shows nothing`() = test {
        viewModel.google { GoogleToken.Cancelled }
        runCurrent()

        assertEquals(AccountUiState(), state)
    }

    @Test
    fun `Google failing says so`() = test {
        viewModel.google { GoogleToken.Failed }
        runCurrent()

        assertEquals(FormError.GOOGLE, state.formError)
        assertNull(state.busy)
    }

    @Test
    fun `staying a guest is remembered`() = test {
        viewModel.continueAsGuest()

        assertTrue(state.finished)
        assertTrue(memory.launchChoiceMade)
        assertEquals(emptyList<String>(), accounts.calls)
    }

    @Test
    fun `a reset starts from the typed email and is sent once`() = test {
        viewModel.onEmail(ANA)
        viewModel.openReset()
        assertEquals(ResetState(ANA), state.reset)

        accounts.gate = CompletableDeferred()
        viewModel.sendReset(" $ANA ")
        viewModel.sendReset(" $ANA ")
        runCurrent()
        assertTrue(state.reset!!.sending)

        accounts.gate?.complete(Unit)
        runCurrent()
        assertTrue(state.reset!!.sent)
        assertEquals(listOf("reset $ANA"), accounts.calls)

        viewModel.closeReset()
        assertNull(state.reset)
    }

    @Test
    fun `a reset checks the email, and says why it couldn't be sent`() = test {
        viewModel.openReset()
        viewModel.sendReset("")
        assertEquals(EmailError.EMPTY, state.reset?.emailError)
        viewModel.sendReset("ana")
        assertEquals(EmailError.INVALID, state.reset?.emailError)
        viewModel.onResetEmail(ANA)
        assertNull(state.reset?.emailError)

        failed(AccountError.OFFLINE)
        viewModel.sendReset(ANA)
        runCurrent()

        assertEquals(FormError.OFFLINE, state.reset?.error)
        assertFalse(state.reset!!.sent)
        assertFalse(state.reset!!.sending)
    }

    @Test
    fun `a reset closed while sending stays closed`() = test {
        accounts.gate = CompletableDeferred()
        viewModel.openReset()
        viewModel.sendReset(ANA)
        runCurrent()

        viewModel.closeReset()
        accounts.gate?.complete(Unit)
        runCurrent()

        assertNull(state.reset)
    }
}
