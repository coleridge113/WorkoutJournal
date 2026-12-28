package com.luna.workoutjournal.ui.past

import com.luna.workoutjournal.domain.DraftExercise
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update

/** Exercises picked for a workout being filled in, with the shares answered. */
data class Picks(val exercises: List<DraftExercise>, val shares: Map<String, Int>)

/** Where the picker leaves them for that workout's page, which takes them once. */
class PickedExercises {
    private val left = MutableStateFlow<Map<String, Picks>>(emptyMap())

    /** By workout id. */
    val waiting: StateFlow<Map<String, Picks>> = left.asStateFlow()

    fun put(workoutId: String, picks: Picks) = left.update { it + (workoutId to picks) }

    fun take(workoutId: String): Picks? = left.getAndUpdate { it - workoutId }[workoutId]
}
