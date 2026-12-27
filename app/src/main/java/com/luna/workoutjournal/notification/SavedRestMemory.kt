package com.luna.workoutjournal.notification

import android.content.Context
import androidx.core.content.edit
import com.luna.workoutjournal.ui.workout.RestMemory

private const val STOPPED_AT = "stoppedAt"

/** In the app's preferences: one number, and no part of the workout log. */
class SavedRestMemory(context: Context) : RestMemory {
    private val preferences = context.getSharedPreferences("rest", Context.MODE_PRIVATE)

    override var stoppedAt: Long?
        get() = preferences.getLong(STOPPED_AT, -1).takeIf { it >= 0 }
        set(value) = preferences.edit { if (value != null) putLong(STOPPED_AT, value) }
}
