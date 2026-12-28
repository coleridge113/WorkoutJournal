package com.luna.workoutjournal.ui.account

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

/**
 * Google's dark sign-in button: its fill, edge, text colour, font and "G", as its
 * branding rules give them, at this design's size.
 */
@Composable
internal fun GoogleButton(enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .alpha(if (enabled) 1f else 0.6f),
        border = BorderStroke(1.dp, Color(0xFF8E918F)),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = Color(0xFF131314),
            contentColor = Color(0xFFE3E3E3),
            disabledContainerColor = Color(0xFF131314),
            disabledContentColor = Color(0xFFE3E3E3)
        )
    ) {
        Image(painter = painterResource(R.drawable.ic_google), contentDescription = null)
        Spacer(Modifier.width(10.dp))
        Text(
            text = stringResource(R.string.continue_with_google),
            // Roboto, which the system's sans serif is.
            style = TextStyle(
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.Medium,
                fontSize = 16.sp,
                lineHeight = 20.sp
            )
        )
    }
}
