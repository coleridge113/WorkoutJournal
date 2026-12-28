package com.luna.workoutjournal.ui.workout

import com.luna.workoutjournal.domain.WeightUnit
/** A set written without Android. */
internal object FakeSetWords : SetWords {
    override fun withUnit(number: String, unit: WeightUnit) =
        if (unit == WeightUnit.KG) "$number kg" else "$number lb"

    override fun weighted(weight: String, reps: Int) = "$weight × $reps"

    override fun body(reps: Int) = "Body × $reps"

    override fun bodyAdded(weight: String, reps: Int) = "Body + $weight × $reps"
}
