package com.luna.workoutjournal.data.cloud

import kotlinx.coroutines.flow.MutableStateFlow

/** A sign-in service with accounts in memory. A Google token is the person's email. */
class FakeAccountService : AccountService {
    private class Login(val uid: String, var password: String?)

    private val logins = mutableMapOf<String, Login>()
    private val signedIn = MutableStateFlow<Account?>(null)
    override val account = signedIn

    /** Thrown by the call of this name while set. */
    val failures = mutableMapOf<String, Exception>()

    /** The emails a confirmation or a reset was asked for. */
    val confirmations = mutableListOf<String>()
    val resets = mutableListOf<String>()

    fun add(uid: String, email: String = "$uid@example.com", password: String? = "password-$uid") {
        logins[email] = Login(uid, password)
    }

    fun has(email: String) = email in logins

    /** Run while [signIn] waits for its answer. */
    var beforeSignIn: suspend () -> Unit = {}

    /** Run once signed in, before [signIn] returns. */
    var afterSignIn: suspend () -> Unit = {}

    /** As the server does to a login that was disabled. */
    fun expire() {
        signedIn.value = null
    }

    override fun current() = signedIn.value

    private fun fail(call: String) {
        failures[call]?.let { throw it }
    }

    private fun enter(email: String) {
        val login = logins.getValue(email)
        signedIn.value = Account(login.uid, email, login.password != null)
    }

    private fun refuse(error: AccountError): Nothing = throw AccountException(error)

    override suspend fun signIn(email: String, password: String) {
        beforeSignIn()
        fail("signIn")
        if (logins[email]?.password != password) refuse(AccountError.WRONG_CREDENTIALS)
        enter(email)
        afterSignIn()
    }

    override suspend fun createAccount(email: String, password: String) {
        fail("createAccount")
        if (email in logins) refuse(AccountError.EMAIL_IN_USE)
        add(email.substringBefore('@'), email, password)
        enter(email)
    }

    override suspend fun signInWithGoogle(idToken: String) {
        fail("signInWithGoogle")
        if (idToken !in logins) add(idToken.substringBefore('@'), idToken, password = null)
        enter(idToken)
    }

    override fun sendConfirmation() {
        fail("sendConfirmation")
        confirmations += checkNotNull(current()).email
    }

    override suspend fun sendReset(email: String) {
        fail("sendReset")
        if (email !in logins) refuse(AccountError.WRONG_CREDENTIALS)
        resets += email
    }

    override fun signOut() {
        signedIn.value = null
    }

    override suspend fun reauthenticate(proof: Proof) {
        fail("reauthenticate")
        val email = checkNotNull(current()).email
        val right =
            when (proof) {
                is Proof.Password -> logins.getValue(email).password == proof.password
                is Proof.Google -> proof.idToken == email
            }
        if (!right) refuse(AccountError.WRONG_CREDENTIALS)
    }

    override suspend fun delete() {
        fail("delete")
        logins.remove(checkNotNull(current()).email)
        signedIn.value = null
    }
}
