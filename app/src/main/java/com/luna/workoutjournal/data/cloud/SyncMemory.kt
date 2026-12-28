package com.luna.workoutjournal.data.cloud

import android.content.Context
import androidx.core.content.edit

private const val MERGED_ACCOUNT = "mergedAccount"
private const val LAST_ACCOUNT = "lastAccount"
private const val LAUNCH_CHOICE_MADE = "launchChoiceMade"
private const val APPROVED_ACCOUNT = "approvedAccount"

/** What this phone remembers about signing in. Accounts are Firebase uids. */
interface SyncMemory {
    /** The account whose cloud copy this phone's data is merged with. Uploads go only to it. */
    var mergedAccount: String?

    /** The account last merged here, kept after signing out. */
    var lastAccount: String?

    /** Signing in or staying a guest was chosen at launch. */
    var launchChoiceMade: Boolean

    /**
     * The account the person agreed to add this phone's data to, so that a merge
     * that failed is tried again without asking.
     */
    var approvedAccount: String?
}

/** In the app's preferences, which aren't backed up: a restored phone merges again. */
class SavedSyncMemory(context: Context) : SyncMemory {
    private val preferences = context.getSharedPreferences("sync", Context.MODE_PRIVATE)

    override var mergedAccount: String?
        get() = preferences.getString(MERGED_ACCOUNT, null)
        set(value) = preferences.edit { putString(MERGED_ACCOUNT, value) }

    override var lastAccount: String?
        get() = preferences.getString(LAST_ACCOUNT, null)
        set(value) = preferences.edit { putString(LAST_ACCOUNT, value) }

    override var launchChoiceMade: Boolean
        get() = preferences.getBoolean(LAUNCH_CHOICE_MADE, false)
        set(value) = preferences.edit { putBoolean(LAUNCH_CHOICE_MADE, value) }

    override var approvedAccount: String?
        get() = preferences.getString(APPROVED_ACCOUNT, null)
        set(value) = preferences.edit { putString(APPROVED_ACCOUNT, value) }
}
