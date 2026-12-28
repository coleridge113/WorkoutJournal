package com.luna.workoutjournal.ui.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.luna.workoutjournal.data.AccountSignIn
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Whether this phone's data is added to the account just signed in. */
class SwitchQuestionViewModel(private val accounts: AccountSignIn) : ViewModel() {
    /** The email to ask about, or null for no question. */
    val uiState: StateFlow<String?> =
        accounts.switchQuestion
            .map { it?.email }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun answer(add: Boolean) {
        viewModelScope.launch { accounts.answerSwitch(add) }
    }
}
