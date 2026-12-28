package com.luna.workoutjournal.data.cloud

import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

/** Firebase Auth. It keeps the login token itself, and never the password. */
class FirebaseAccountService : AccountService {
    private val auth by lazy { FirebaseAuth.getInstance() }

    override val account: Flow<Account?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { trySend(it.currentUser?.toAccount()) }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }.distinctUntilChanged()

    override fun current(): Account? = auth.currentUser?.toAccount()

    private fun FirebaseUser.toAccount() = Account(
        uid,
        email.orEmpty(),
        hasPassword = providerData.any { it.providerId == EmailAuthProvider.PROVIDER_ID }
    )

    override suspend fun signIn(email: String, password: String) {
        ask { auth.signInWithEmailAndPassword(email, password).await() }
    }

    override suspend fun createAccount(email: String, password: String) {
        ask { auth.createUserWithEmailAndPassword(email, password).await() }
    }

    override suspend fun signInWithGoogle(idToken: String) {
        ask { auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await() }
    }

    override fun sendConfirmation() {
        auth.currentUser?.sendEmailVerification()
    }

    override suspend fun sendReset(email: String) {
        ask { auth.sendPasswordResetEmail(email).await() }
    }

    override fun signOut() = auth.signOut()

    override suspend fun reauthenticate(proof: Proof) {
        ask {
            val user = signedIn()
            val credential =
                when (proof) {
                    is Proof.Password ->
                        EmailAuthProvider.getCredential(user.email.orEmpty(), proof.password)

                    is Proof.Google -> GoogleAuthProvider.getCredential(proof.idToken, null)
                }
            user.reauthenticate(credential).await()
        }
    }

    override suspend fun delete() {
        ask { signedIn().delete().await() }
    }

    private fun signedIn() = checkNotNull(auth.currentUser) { "Nobody is signed in" }

    /** Turns what Firebase throws into an [AccountException]. */
    private suspend fun <T> ask(request: suspend () -> T): T = try {
        request()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        throw AccountException(errorOf(e), e)
    }

    private fun errorOf(e: Exception) = when (e) {
        is FirebaseNetworkException -> AccountError.OFFLINE

        is FirebaseTooManyRequestsException -> AccountError.TOO_MANY_TRIES

        // Before the invalid credentials it is a kind of.
        is FirebaseAuthWeakPasswordException -> AccountError.EASY_PASSWORD

        is FirebaseAuthInvalidCredentialsException -> AccountError.WRONG_CREDENTIALS

        is FirebaseAuthUserCollisionException -> AccountError.EMAIL_IN_USE

        // A disabled account is something else: its password may well be right.
        is FirebaseAuthInvalidUserException ->
            if (e.errorCode == "ERROR_USER_NOT_FOUND") {
                AccountError.WRONG_CREDENTIALS
            } else {
                AccountError.OTHER
            }

        else -> AccountError.OTHER
    }
}
