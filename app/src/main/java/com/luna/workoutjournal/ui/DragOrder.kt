package com.luna.workoutjournal.ui

import com.luna.workoutjournal.data.inOrder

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

/** The id one place above or below [id], if there is one. */
internal fun List<String>.neighbour(id: String, up: Boolean): String? {
    val from = indexOf(id)
    if (from < 0) return null
    return getOrNull(if (up) from - 1 else from + 1)
}
