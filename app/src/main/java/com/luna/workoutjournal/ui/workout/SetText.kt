package com.luna.workoutjournal.ui.workout

import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalResources
import com.luna.workoutjournal.R
import com.luna.workoutjournal.ui.playlists.formatKg

/** The words a set is written with, so tests can write one without Android. */
interface SetWords {
    fun weighted(kg: String, reps: Int): String

    fun body(reps: Int): String

    fun bodyAdded(kg: String, reps: Int): String
}

/** A share above 0 means the weight is added to the body's. */
fun setText(weightGrams: Long, reps: Int, sharePercent: Int?, words: SetWords): String = when {
    sharePercent == null || sharePercent == 0 -> words.weighted(formatKg(weightGrams), reps)
    weightGrams == 0L -> words.body(reps)
    else -> words.bodyAdded(formatKg(weightGrams), reps)
}

@Composable
fun setText(weightGrams: Long, reps: Int, sharePercent: Int?): String =
    setText(weightGrams, reps, sharePercent, ResourceSetWords(LocalResources.current))

private class ResourceSetWords(private val resources: Resources) : SetWords {
    override fun weighted(kg: String, reps: Int) =
        resources.getString(R.string.set_weighted, kg, reps)

    override fun body(reps: Int) = resources.getString(R.string.set_body, reps)

    override fun bodyAdded(kg: String, reps: Int) =
        resources.getString(R.string.set_body_added, kg, reps)
}
