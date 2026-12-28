package com.luna.workoutjournal.ui.workout

/** A set written without Android. */
internal object FakeSetWords : SetWords {
    override fun weighted(weight: String, reps: Int) = "$weight × $reps"

    override fun body(reps: Int) = "Body × $reps"

    override fun bodyAdded(weight: String, reps: Int) = "Body + $weight × $reps"
}
