package com.luna.workoutjournal.ui.account

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.luna.workoutjournal.R
import kotlin.coroutines.cancellation.CancellationException

/**
 * The id Google sign-in asks a token for. It is generated from `google-services.json`, so a
 * build fails here if the Firebase project has no web client.
 */
fun googleWebClientId(context: Context): String = context.getString(R.string.default_web_client_id)

sealed interface GoogleToken {
    class Received(val idToken: String) : GoogleToken

    /** The person backed out: show nothing. */
    data object Cancelled : GoogleToken

    data object Failed : GoogleToken
}

/** Shows Google's account chooser over [activity], which has to be an activity. */
suspend fun requestGoogleIdToken(activity: Context): GoogleToken = try {
    val request =
        GetCredentialRequest.Builder()
            .addCredentialOption(
                GetSignInWithGoogleOption.Builder(googleWebClientId(activity)).build()
            )
            .build()
    val credential = CredentialManager.create(activity).getCredential(activity, request).credential
    val isGoogle =
        credential is CustomCredential &&
            (
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL ||
                    credential.type ==
                    GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_SIWG_CREDENTIAL
                )
    if (isGoogle) {
        GoogleToken.Received(GoogleIdTokenCredential.createFrom(credential.data).idToken)
    } else {
        GoogleToken.Failed
    }
} catch (e: CancellationException) {
    throw e
} catch (_: GetCredentialCancellationException) {
    GoogleToken.Cancelled
} catch (_: NoCredentialException) {
    // No Google account on the phone.
    GoogleToken.Failed
} catch (_: Exception) {
    GoogleToken.Failed
}
