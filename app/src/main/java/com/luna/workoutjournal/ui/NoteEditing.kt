package com.luna.workoutjournal.ui

import com.luna.workoutjournal.domain.cleanNote
import com.luna.workoutjournal.ui.workout.WorkoutQueue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A note being written. */
data class NoteForm(
    /** The exercise's or the workout's, as it was when the dialog opened. */
    val id: String,
    /** The exercise's name; null for a workout. */
    val name: String?,
    val limit: Int,
    val text: String,
    val saving: Boolean = false,
    val failed: Boolean = false
) {
    /** Of what would be saved. */
    val length: Int
        get() = cleanNote(text)?.length ?: 0

    val canSave: Boolean
        get() = !saving && length <= limit
}

/**
 * The note dialog of a page. [write] goes through [queue], so a save is finished
 * even if the page is left, and two land in the order asked.
 */
class NoteEditing(
    private val scope: CoroutineScope,
    private val queue: WorkoutQueue,
    /** Given the note as it was saved. */
    private val onSaved: (note: String?) -> Unit = {},
    private val write: suspend (id: String, text: String) -> Unit
) {
    private val form = MutableStateFlow<NoteForm?>(null)
    val state = form.asStateFlow()

    /** [note] is the saved one. Ignored while the dialog is up, which keeps its text. */
    fun open(id: String, name: String?, limit: Int, note: String?) {
        form.update { it ?: NoteForm(id, name, limit, note.orEmpty()) }
    }

    /** Ignored while saving: the dialog closes on what was saved. */
    fun typed(text: String) = form.update { if (it?.saving == false) it.copy(text = text) else it }

    /** Not while it is being saved. */
    fun close() = form.update { it?.takeIf { open -> open.saving } }

    /**
     * [shown] is what the field holds, which may be a character ahead of what
     * [typed] was given.
     */
    fun save(shown: String? = null) {
        if (shown != null) typed(shown)
        val asked = form.value?.takeIf { it.canSave } ?: return
        form.value = asked.copy(saving = true, failed = false)
        val done = queue.submit { write(asked.id, asked.text) }
        scope.launch {
            if (done.await().isSuccess) {
                form.value = null
                onSaved(cleanNote(asked.text))
            } else {
                form.update { it?.copy(saving = false, failed = true) }
            }
        }
    }
}
