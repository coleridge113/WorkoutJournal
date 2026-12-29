package com.luna.workoutjournal.ui.account

import org.junit.Assert.assertEquals
import org.junit.Test

class AccountPlacementTest {
    @Test
    fun `the content is centered between the top of the screen and the bottom line`() {
        assertEquals(150, accountTop(lineTop = 800, height = 500, highest = 32))
    }

    @Test
    fun `content that nearly or never fits stays under the status bar`() {
        assertEquals(32, accountTop(lineTop = 540, height = 500, highest = 32))
        assertEquals(32, accountTop(lineTop = 300, height = 500, highest = 32))
    }

    @Test
    fun `an error leaves the height the content is placed by`() {
        val resting = RestingHeight()
        assertEquals(500, resting.of(500, errorShown = false))
        assertEquals(500, resting.of(526, errorShown = true))
        assertEquals(480, resting.of(480, errorShown = false))
    }

    @Test
    fun `a page that opens with an error is placed by the height it has`() {
        val resting = RestingHeight()
        assertEquals(526, resting.of(526, errorShown = true))
        assertEquals(500, resting.of(500, errorShown = false))
    }
}
