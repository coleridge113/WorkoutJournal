package com.luna.workoutjournal.ui

import androidx.lifecycle.ViewModel
import com.luna.workoutjournal.data.inOrder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** A list's order as dragged on a page, which is ahead of the saved one while saving. */
internal data class DragOrder(
    /** Null when the page shows the saved order. */
    val ids: List<String>? = null,
    /** [ids] has changed since it was last saved. */
    val moved: Boolean = false,
    val saving: Int = 0
) {
    /** The order still to be saved. */
    val unsaved: List<String>? get() = ids.takeIf { moved }

    /** A newer order still being saved, or dragged, will put a failed save right. */
    val hasNewer: Boolean get() = saving > 1 || moved

    fun <T> arrange(items: List<T>, id: (T) -> String): List<T> =
        ids?.let { items.inOrder(it, id) } ?: items

    /** [fromId] moved to where [toId] is among the [shown] ids, or null if nothing moves. */
    fun move(shown: List<String>, fromId: String, toId: String): DragOrder? {
        val from = shown.indexOf(fromId)
        val to = shown.indexOf(toId)
        if (from < 0 || to < 0 || from == to) return null
        val next = shown.toMutableList()
        next.add(to, next.removeAt(from))
        return copy(ids = next, moved = true)
    }

    fun saveStarted() = copy(moved = false, saving = saving + 1)

    fun saveEnded() = copy(saving = saving - 1)

    /** Back to the saved order. */
    fun dropped() = copy(ids = null)

    /** True once the saved items match, so later changes to them can show again. */
    fun <T> caughtUp(saved: List<T>, id: (T) -> String): Boolean =
        ids != null && !moved && saving == 0 && arrange(saved, id) == saved
}

/** A page state holding a list that can be dragged. */
internal interface DragPage<S : DragPage<S>> {
    val drag: DragOrder

    fun withDrag(drag: DragOrder): S

    /** The dragged order couldn't be saved. */
    fun orderLost(): S
}

/**
 * Saves the dragged order that [page] holds, if one is still to be saved, with [write] on
 * [appScope]. A failure that nothing newer will put right shows the saved order again,
 * and marks the page's state as failed.
 */
internal fun <S : DragPage<S>> ViewModel.saveDragged(
    appScope: CoroutineScope,
    page: MutableStateFlow<S>,
    write: suspend (List<String>) -> Unit
) {
    val order = page.value.drag.unsaved ?: return
    page.update { it.withDrag(it.drag.saveStarted()) }
    save(
        appScope,
        write = { write(order) },
        failed = {
            page.update {
                val ended = it.drag.saveEnded()
                if (it.drag.hasNewer) {
                    it.withDrag(ended)
                } else {
                    it.withDrag(ended.dropped()).orderLost()
                }
            }
        },
        done = { page.update { it.withDrag(it.drag.saveEnded()) } }
    )
}

/** The id one place above or below [id], if there is one. */
internal fun List<String>.neighbour(id: String, up: Boolean): String? {
    val from = indexOf(id)
    if (from < 0) return null
    return getOrNull(if (up) from - 1 else from + 1)
}
