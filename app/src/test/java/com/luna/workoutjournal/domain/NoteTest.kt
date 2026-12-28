package com.luna.workoutjournal.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NoteTest {
    @Test
    fun `the ends are trimmed and line breaks inside are kept`() {
        assertEquals("Seat 4\n\nPin 7", cleanNote("  \n Seat 4\n\nPin 7 \n"))
    }

    @Test
    fun `a blank note is none`() {
        listOf("", "   ", "\n\n", " \t\n").forEach { assertNull(cleanNote(it)) }
    }
}
