package com.luna.workoutjournal.data

import com.luna.workoutjournal.data.cloud.Account
import com.luna.workoutjournal.data.cloud.Proof
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow

/** A guest until [account] holds one. Signing out and deleting make it one again. */
class FakeAccountSettings : AccountSettings {
    override val account = MutableStateFlow<Account?>(null)
    override val loginExpired = MutableStateFlow(false)
    override val syncStatus = MutableStateFlow<SyncStatus?>(null)
    override val waitingCount = MutableStateFlow(0)

    /** What deleting answers with. */
    var deleteResult: DeleteResult = DeleteResult.Done

    /** What was asked, in order. */
    val calls = mutableListOf<String>()

    /** While set, signing out and deleting wait for it. */
    var gate: CompletableDeferred<Unit>? = null

    override suspend fun signOut() {
        calls += "signOut"
        gate?.await()
        account.value = null
    }

    override suspend fun deleteAccount(proof: Proof): DeleteResult {
        calls +=
            when (proof) {
                is Proof.Password -> "delete password ${proof.password}"
                is Proof.Google -> "delete google ${proof.idToken}"
            }
        gate?.await()
        val result = deleteResult
        if (result == DeleteResult.Done) account.value = null
        return result
    }
}
