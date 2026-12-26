package com.luna.workoutjournal.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class RestTest {
    @Test
    fun `an exercise's own rest wins over the default`() {
        assertEquals(120, restLength(exerciseRest = 120, defaultRest = 90))
        assertEquals(90, restLength(exerciseRest = null, defaultRest = 90))
    }

    @Test
    fun `an exercise set to off stays off`() {
        assertEquals(0, restLength(exerciseRest = 0, defaultRest = 90))
    }
}
