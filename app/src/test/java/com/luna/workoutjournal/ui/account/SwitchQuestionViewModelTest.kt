package com.luna.workoutjournal.ui.account

import androidx.lifecycle.viewModelScope
import com.luna.workoutjournal.data.FakeAccountSignIn
import com.luna.workoutjournal.data.cloud.Account
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SwitchQuestionViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val accounts = FakeAccountSignIn()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `asks about the account waiting, and passes the answer on`() = runTest(dispatcher) {
        val viewModel = SwitchQuestionViewModel(accounts)
        backgroundScope.launch(dispatcher) { viewModel.uiState.collect {} }
        assertNull(viewModel.uiState.value)

        accounts.switchQuestion.value = Account("ana", "ana@example.com", hasPassword = true)
        assertEquals("ana@example.com", viewModel.uiState.value)

        viewModel.answer(add = true)

        assertEquals(listOf("answer true"), accounts.calls)
        assertNull(viewModel.uiState.value)
        viewModel.viewModelScope.cancel()
    }
}
