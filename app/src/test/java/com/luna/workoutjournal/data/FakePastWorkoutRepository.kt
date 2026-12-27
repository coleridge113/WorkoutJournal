package com.luna.workoutjournal.data

import com.luna.workoutjournal.domain.PastWorkout
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow

/** The flow emits nothing until given a value, like a database still loading. */
class FakePastWorkoutRepository : PastWorkoutRepository {
    /** What [workout] gives, whatever the id. */
    val past = MutableSharedFlow<PastWorkout?>(replay = 1)

    override fun workout(id: String): Flow<PastWorkout?> = past
}
