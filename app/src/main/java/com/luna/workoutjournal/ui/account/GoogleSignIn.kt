package com.luna.workoutjournal.ui.account

import android.content.Context
import com.luna.workoutjournal.R

/**
 * The id Google sign-in asks a token for. It is generated from `google-services.json`, so a
 * build fails here if the Firebase project has no web client.
 */
fun googleWebClientId(context: Context): String = context.getString(R.string.default_web_client_id)
