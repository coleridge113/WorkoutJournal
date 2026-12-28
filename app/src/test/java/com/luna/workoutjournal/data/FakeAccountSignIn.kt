package com.luna.workoutjournal.data

import com.luna.workoutjournal.data.cloud.Account
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow

/** Answers with [result]. */
class FakeAccountSignIn : AccountSignIn {
    override val switchQuestion = MutableStateFlow<Account?>(null)
    override var signedIn = false

    var result: AccountResult = AccountResult.Done

    /** What was asked, in order. */
    val calls = mutableListOf<String>()

    /** While set, signing in and sending a reset wait for it. */
    var gate: CompletableDeferred<Unit>? = null

    /** While set, the merge runs until it completes. */
    var merge: CompletableDeferred<Unit>? = null

    private suspend fun enter(call: String): AccountResult {
        calls += call
        gate?.await()
        val answer = result
        if (answer is AccountResult.Done) signedIn = true
        if (answer is AccountResult.AskToAdd) {
            signedIn = true
            switchQuestion.value = Account("ana", answer.email, hasPassword = true)
        }
        return answer
    }

    override suspend fun signIn(email: String, password: String) = enter("signIn $email $password")

    override suspend fun createAccount(email: String, password: String) =
        enter("createAccount $email $password")

    override suspend fun signInWithGoogle(idToken: String) = enter("google $idToken")

    override suspend fun sendReset(email: String): AccountResult {
        calls += "reset $email"
        gate?.await()
        return result
    }

    override suspend fun answerSwitch(add: Boolean) {
        calls += "answer $add"
        if (!add) signedIn = false
        switchQuestion.value = null
    }

    override suspend fun awaitChange() = Unit

    override suspend fun awaitMerge() {
        merge?.await()
    }
}
