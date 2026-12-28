package com.luna.workoutjournal.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DragOrderTest {
    private val saved = listOf("a", "b", "c")
    private val dragged = listOf("b", "c", "a")

    private fun drag() = DragOrder().move(saved, "a", "c")!!

    private fun DragOrder.shows(items: List<String>) = arrange(items) { it }

    private fun DragOrder.hasCaughtUp(items: List<String>) = caughtUp(items) { it }

    @Test
    fun `a move takes the other's place, still to be saved`() {
        assertEquals(dragged, drag().shows(saved))
        assertEquals(dragged, drag().unsaved)
    }

    @Test
    fun `moving onto itself or an unknown id changes nothing`() {
        assertNull(DragOrder().move(saved, "a", "a"))
        assertNull(DragOrder().move(saved, "a", "z"))
        assertNull(DragOrder().move(saved, "z", "a"))
    }

    @Test
    fun `a save under way has nothing left to save`() {
        assertNull(drag().saveStarted().unsaved)
    }

    @Test
    fun `only another save or drag is newer than a save`() {
        val saving = drag().saveStarted()
        assertFalse(saving.hasNewer)

        val draggedAgain = saving.move(dragged, "a", "b")!!
        assertTrue(draggedAgain.hasNewer)
        assertTrue(draggedAgain.saveStarted().hasNewer)
    }

    @Test
    fun `it has caught up only once saved and read back`() {
        assertFalse(DragOrder().hasCaughtUp(saved))
        assertFalse(drag().hasCaughtUp(dragged))
        assertFalse(drag().saveStarted().hasCaughtUp(dragged))

        val ended = drag().saveStarted().saveEnded()
        assertFalse(ended.hasCaughtUp(saved))
        assertTrue(ended.hasCaughtUp(dragged))
    }

    @Test
    fun `dropping it shows the saved order again`() {
        assertEquals(saved, drag().dropped().shows(saved))
    }

    @Test
    fun `the neighbour is one place up or down, if there is one`() {
        assertEquals("a", saved.neighbour("b", up = true))
        assertEquals("c", saved.neighbour("b", up = false))
        assertNull(saved.neighbour("a", up = true))
        assertNull(saved.neighbour("c", up = false))
        assertNull(saved.neighbour("z", up = false))
    }
}
