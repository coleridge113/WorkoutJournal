package com.luna.workoutjournal.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import com.luna.workoutjournal.R

/** What tapping "Privacy policy" does: opens it in the browser. */
@Composable
internal fun privacyPolicyOpener(): () -> Unit {
    val links = LocalUriHandler.current
    val policy = stringResource(R.string.privacy_policy_url)
    return {
        // A phone with no browser can't open it, and mustn't crash over it.
        try {
            links.openUri(policy)
        } catch (_: IllegalArgumentException) {
            // Nothing on the phone can open it.
        }
    }
}
