package com.luna.workoutjournal.ui

import com.luna.workoutjournal.ui.workout.WorkoutQueue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NoteEditingTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val page = CoroutineScope(dispatcher)
    private val queue = WorkoutQueue(CoroutineScope(dispatcher))
    private val written = mutableListOf<Pair<String, String>>()
    private val saved = mutableListOf<String?>()
    private var failing = false
    private var gate: CompletableDeferred<Unit>? = null

    private val notes = NoteEditing(page, queue, onSaved = { saved += it }) { id, text ->
        gate?.await()
        check(!failing) { "The disk is full" }
        written += id to text
    }

    private val form get() = notes.state.value!!

    private fun open(id: String = "bench", note: String? = null, limit: Int = 200) =
        notes.open(id, "Bench", limit, note)

    private fun save() = notes.save()

    @Test
    fun `it opens with the saved note`() {
        open(note = "Seat 4")

        assertEquals(NoteForm("bench", "Bench", 200, "Seat 4"), form)
        assertEquals(6, form.length)
    }

    @Test
    fun `a save closes the dialog and gives the note as saved`() {
        open()
        notes.typed(" Seat 4 ")

        save()

        assertEquals(listOf("bench" to " Seat 4 "), written)
        assertEquals(listOf<String?>("Seat 4"), saved)
        assertNull(notes.state.value)
    }

    @Test
    fun `a save takes what the field shows, and keeps it if it fails`() {
        failing = true
        open()
        notes.typed("Seat ")

        notes.save("Seat 4")
        assertEquals("Seat 4" to true, form.text to form.failed)

        failing = false
        save()

        assertEquals(listOf("bench" to "Seat 4"), written)
    }

    @Test
    fun `a double tap saves once`() {
        gate = CompletableDeferred()
        open()
        notes.typed("Seat 4")

        save()
        save()
        gate!!.complete(Unit)

        assertEquals(listOf("bench" to "Seat 4"), written)
        assertEquals(1, saved.size)
    }

    @Test
    fun `the note stays with what it was opened for`() {
        open("bench")
        notes.typed("Seat 4")

        open("row", note = "Pin 7")
        save()

        assertEquals(listOf("bench" to "Seat 4"), written)
    }

    @Test
    fun `close is ignored while saving`() {
        gate = CompletableDeferred()
        open()
        save()

        notes.close()

        assertEquals(true, form.saving)
        gate!!.complete(Unit)
        assertNull(notes.state.value)
    }

    @Test
    fun `nothing typed during a save is taken`() {
        gate = CompletableDeferred()
        failing = true
        open()
        notes.typed("Seat 4")
        save()

        notes.typed("Seat 4 and pin 7")
        assertEquals("Seat 4", form.text)

        // After a failed save it is typed into again.
        gate!!.complete(Unit)
        notes.typed("Pin 7")
        assertEquals("Pin 7", form.text)
    }

    @Test
    fun `close drops what was typed`() {
        open(note = "Seat 4")
        notes.typed("Pin 7")

        notes.close()
        open(note = "Seat 4")

        assertEquals("Seat 4", form.text)
        assertEquals(emptyList<Pair<String, String>>(), written)
    }

    @Test
    fun `a failed save keeps the text, and the next try saves it`() {
        failing = true
        open()
        notes.typed("Seat 4")

        save()

        assertEquals("Seat 4" to true, form.text to form.failed)
        assertEquals(false, form.saving)
        assertEquals(emptyList<String?>(), saved)

        failing = false
        save()

        assertEquals(listOf("bench" to "Seat 4"), written)
        assertNull(notes.state.value)
    }

    @Test
    fun `a note over the limit isn't saved or cut`() {
        listOf(200, 500).forEach { limit ->
            written.clear()
            open(limit = limit)
            val over = "x".repeat(limit + 1)
            notes.typed(over)

            save()

            assertEquals(false, form.canSave)
            assertEquals(over, form.text)
            assertEquals(emptyList<Pair<String, String>>(), written)

            // Spaces at the ends don't count.
            notes.typed(" ${"x".repeat(limit)}\n")
            assertEquals(limit, form.length)
            save()

            assertEquals(1, written.size)
        }
    }

    @Test
    fun `a save outlives the page, and two land in order`() {
        gate = CompletableDeferred()
        open("bench")
        save()
        val other = NoteEditing(CoroutineScope(dispatcher), queue) { id, text ->
            written += id to text
        }
        other.open("row", "Row", 200, null)
        other.save()

        page.cancel()
        assertEquals(emptyList<Pair<String, String>>(), written)
        gate!!.complete(Unit)

        assertEquals(listOf("bench" to "", "row" to ""), written)
    }
}
