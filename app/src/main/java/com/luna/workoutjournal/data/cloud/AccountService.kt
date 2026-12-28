package com.luna.workoutjournal.data.cloud

import kotlinx.coroutines.flow.Flow

/** The account signed in. Never log it: it holds the email. */
data class Account(
    val uid: String,
    val email: String,
    /** False for one that only signs in with Google. */
    val hasPassword: Boolean
) {
    override fun toString() = "Account"
}

/** What shows that the person deleting the account is its owner. */
sealed interface Proof {
    class Password(val password: String) : Proof

    class Google(val idToken: String) : Proof
}

/** Why the sign-in service said no, one for each message. */
enum class AccountError {
    /** A wrong password, or an email with no account: never told apart. */
    WRONG_CREDENTIALS,
    TOO_MANY_TRIES,
    OFFLINE,
    EMAIL_IN_USE,
    EASY_PASSWORD,

    /** "Couldn't connect to Google. Try again." */
    GOOGLE,
    OTHER
}

class AccountException(val error: AccountError, cause: Throwable? = null) :
    Exception(error.name, cause)

/**
 * The sign-in service. A sign-in takes effect at once, before anything here has
 * been asked about the phone's data: nothing may follow from being signed in alone.
 *
 * Every call that suspends throws [AccountException] when it fails.
 */
interface AccountService : SignedInAccount {
    /** Null for a guest, and again once a login expires or is disabled. */
    val account: Flow<Account?>

    fun current(): Account?

    override fun uid(): String? = current()?.uid

    suspend fun signIn(email: String, password: String)

    suspend fun createAccount(email: String, password: String)

    suspend fun signInWithGoogle(idToken: String)

    /** Asks for the confirmation email, and doesn't wait for it. */
    fun sendConfirmation()

    suspend fun sendReset(email: String)

    fun signOut()

    /** A fresh sign-in to the account already signed in, which deleting it needs. */
    suspend fun reauthenticate(proof: Proof)

    /** Deletes the login of the account signed in, and signs out. */
    suspend fun delete()
}
