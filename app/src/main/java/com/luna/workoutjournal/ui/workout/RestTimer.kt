package com.luna.workoutjournal.ui.workout

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.launch

private const val MILLIS = 1_000L

/** How long after a failed read of the open workout it is read again, doubling each time. */
private const val RETRY_MILLIS = 1_000L
private const val MOST_DOUBLINGS = 6L

/** The set a rest leads to. */
data class NextSet(val exerciseName: String, val setNumber: Int)

/**
 * Tells the phone when rest ends, so it can say so off screen. Neither call may
 * throw: they are made while a set is being saved.
 */
interface RestAlarm {
    /** Replaces any alarm set before. [endsAt] counts from when the phone started. */
    fun set(endsAt: Long, next: NextSet?)

    fun cancel()
}

/** When a rest was last stopped, kept for after the app is killed. */
interface RestMemory {
    /** Epoch milliseconds; null before the first stop. */
    var stoppedAt: Long?
}

/**
 * The one rest of the app. It counts from when the phone started, so changing the
 * clock doesn't move it. Call it from the main thread only.
 */
class RestTimer(
    private val alarm: RestAlarm,
    private val memory: RestMemory,
    private val now: () -> Long = System::currentTimeMillis,
    private val elapsed: () -> Long
) {
    private val end = MutableStateFlow<Long?>(null)

    /** When the last rest started ends, which may be past; null once stopped. */
    val endsAt: StateFlow<Long?> = end

    /** What the alarm was last told comes after the rest. */
    private var next: NextSet? = null

    /** A rest has been started or stopped since the app was opened. */
    private var used = false

    /**
     * Call once. From then on the rest stops when the open workout ends or gives way
     * to another, however that happened: there is nothing left for it to lead to.
     * [openWorkout] is the id of the unfinished workout, or null with none.
     */
    fun watch(openWorkout: Flow<String?>, scope: CoroutineScope) {
        scope.launch {
            var workout: String? = null
            openWorkout
                // Nothing else stops a rest when its workout ends, so never given up.
                .retryWhen { _, failures ->
                    delay(RETRY_MILLIS shl failures.coerceAtMost(MOST_DOUBLINGS).toInt())
                    true
                }
                .collect {
                    // With no rest counting too: an alarm can outlive the app that set it.
                    if (workout != null && it != workout) stop()
                    workout = it
                }
        }
    }

    /** Whether a rest was skipped or otherwise stopped at [time] or later. */
    fun stoppedSince(time: Long): Boolean = memory.stoppedAt?.let { it >= time } ?: false

    fun millisLeft(): Long = end.value?.let { (it - elapsed()).coerceAtLeast(0) } ?: 0

    /** Starts over, or stops the one running if [seconds] is 0, which is off. */
    fun start(seconds: Int, next: NextSet) {
        if (seconds > 0) count(seconds * MILLIS, next) else stop()
    }

    /**
     * Takes up a rest the app was closed during. Does nothing once this run has
     * started or stopped one, so a skipped rest stays skipped.
     */
    fun resume(millisLeft: Long, next: NextSet) {
        if (!used) count(millisLeft, next)
    }

    /** Changes what comes after a running rest, without moving its end. */
    fun upNext(next: NextSet?) {
        val endsAt = end.value
        if (next == this.next || endsAt == null || millisLeft() == 0L) return
        this.next = next
        alarm.set(endsAt, next)
    }

    /** Sets the alarm of a running rest again, for one that can only now be shown. */
    fun refresh() {
        val endsAt = end.value ?: return
        if (millisLeft() > 0) alarm.set(endsAt, next)
    }

    fun stop() {
        used = true
        memory.stoppedAt = now()
        end.value = null
        alarm.cancel()
    }

    private fun count(millis: Long, next: NextSet) {
        used = true
        val endsAt = elapsed() + millis
        this.next = next
        end.value = endsAt
        alarm.set(endsAt, next)
    }
}

/** Seconds as minutes and seconds, "1:24". */
fun formatRest(seconds: Int): String = "%d:%02d".format(seconds / 60, seconds % 60)
