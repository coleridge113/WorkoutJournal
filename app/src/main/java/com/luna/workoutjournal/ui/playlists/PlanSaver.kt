package com.luna.workoutjournal.ui.playlists

import com.luna.workoutjournal.data.PlaylistRepository
import com.luna.workoutjournal.domain.Plan
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * One queue for every plan edit, outliving the screen that made it. Each turn
 * saves the newest whole plan, so an old one never lands last. Call it from the
 * main thread only, on a [scope] that runs there.
 */
class PlanSaver(private val repository: PlaylistRepository, private val scope: CoroutineScope) {
    private val waiting = mutableMapOf<Pair<String, String>, Plan>()
    private val queue = Mutex()

    /** False if the save failed and no newer plan is waiting to put it right. */
    fun save(playlistId: String, exerciseId: String, plan: Plan): Deferred<Boolean> {
        val key = playlistId to exerciseId
        waiting[key] = plan
        return scope.async {
            queue.withLock {
                val newest = waiting.remove(key) ?: return@withLock true
                try {
                    repository.savePlan(playlistId, exerciseId, newest)
                    true
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    key in waiting
                }
            }
        }
    }
}
