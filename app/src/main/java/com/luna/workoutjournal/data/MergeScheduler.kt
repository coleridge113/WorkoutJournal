package com.luna.workoutjournal.data

import com.luna.workoutjournal.data.cloud.MergeResult
import com.luna.workoutjournal.data.cloud.SyncMerger
import com.luna.workoutjournal.data.cloud.Uploader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** How long after a failed merge before another is tried. */
internal const val RETRY_FAILED_AFTER_MILLIS = 10 * 60 * 1_000L

/** How far the merge with the account signed in has got. */
internal sealed interface Merging {
    data object NotStarted : Merging

    data object Running : Merging

    data class Ended(val result: MergeResult) : Merging
}

/**
 * Runs one merge at a time and remembers how it ended, which decides whether
 * another may run. Who may be merged with is not its business.
 *
 * [scope] has to run on one thread. [elapsed] counts milliseconds, and changing
 * the clock doesn't move it.
 */
internal class MergeScheduler(
    private val merger: SyncMerger,
    private val uploader: Uploader,
    private val scope: CoroutineScope,
    private val elapsed: () -> Long
) {
    private val current = MutableStateFlow<Merging>(Merging.NotStarted)
    val state: StateFlow<Merging> = current.asStateFlow()

    private var job: Job? = null

    /** A merge that failed doesn't run again before this. Null for no wait. */
    private var retryAt: Long? = null

    /** Merges with [uid], unless a merge is running or it is too soon for one. */
    fun start(uid: String) {
        if (job?.isActive == true || mustWait()) return
        current.value = Merging.Running
        // Started only once it is [job], which it asks about when it ends.
        val next =
            scope.launch(start = CoroutineStart.LAZY) {
                val result = merger.merge(uid)
                // Not if it was forgotten meanwhile.
                if (job === currentCoroutineContext()[Job]) ended(result)
                if (result == MergeResult.Done) uploader.uploadPending()
            }
        job = next
        next.start()
    }

    /** Returns when the merge running now ends. */
    suspend fun await() {
        job?.join()
    }

    /** A change of account stops what a running merge would save. */
    fun forget() {
        job = null
        current.value = Merging.NotStarted
    }

    /** A deletion stopped partway: it counts as failed, and may be tried at once. */
    fun deletionStopped() {
        retryAt = null
        current.value = Merging.Ended(MergeResult.Failed)
    }

    private fun ended(result: MergeResult) {
        retryAt =
            if (result == MergeResult.Failed) elapsed() + RETRY_FAILED_AFTER_MILLIS else null
        current.value = Merging.Ended(result)
    }

    private fun mustWait(): Boolean = when ((current.value as? Merging.Ended)?.result) {
        // Only a new version of the app can read it, and that starts over.
        MergeResult.NeedsUpdate -> true

        MergeResult.Failed -> retryAt?.let { elapsed() < it } ?: false

        else -> false
    }
}
