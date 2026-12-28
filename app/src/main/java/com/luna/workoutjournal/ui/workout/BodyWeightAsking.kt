package com.luna.workoutjournal.ui.workout

import com.luna.workoutjournal.data.WorkoutRepository
import com.luna.workoutjournal.domain.BODY_WEIGHT_GRAMS
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Where the body weight question stands on a page. */
data class BodyWeightAsk(
    val open: Boolean = false,
    /** Cancelled or saved once, so it isn't asked unprompted again. */
    val answered: Boolean = false,
    val saving: Boolean = false,
    val failed: Boolean = false
) {
    /** What the dialog shows, [currentGrams] being the saved weight. */
    fun question(currentGrams: Long?) = BodyWeightQuestion(currentGrams, saving, failed)
}

/**
 * Asks for the body weight and saves it through [queue]. A save that fails after the
 * question was closed has to be said by the page itself: [pageFailed] is true then,
 * and false once another save starts.
 */
class BodyWeightAsking(
    private val scope: CoroutineScope,
    private val queue: WorkoutQueue,
    private val workouts: WorkoutRepository,
    private val pageFailed: (Boolean) -> Unit
) {
    private val asked = MutableStateFlow(BodyWeightAsk())
    val state = asked.asStateFlow()

    fun ask() = asked.update { it.copy(open = true, failed = false) }

    fun cancel() = asked.update { it.copy(open = false, answered = true, failed = false) }

    /** Saved by the workouts, which count it for an unfinished one too. */
    fun save(grams: Long) {
        if (asked.value.saving || grams !in BODY_WEIGHT_GRAMS) return
        // Held open until the save is done, so a failed one can be tried again.
        asked.update { it.copy(open = true, saving = true, failed = false) }
        pageFailed(false)
        val done = queue.submit { workouts.setBodyWeight(grams) }
        scope.launch {
            val failed = done.await().isFailure
            val unseen = failed && !asked.value.open
            asked.update {
                it.copy(
                    open = it.open && failed,
                    answered = it.answered || !failed,
                    saving = false,
                    failed = failed && it.open
                )
            }
            if (unseen) pageFailed(true)
        }
    }
}
