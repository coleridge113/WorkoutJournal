package com.luna.workoutjournal.domain

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class TodayTest {
    private var now = LocalDate.of(2026, 12, 31)
    private val today = Today { now }

    @Test
    fun `the date moves on only once refreshed`() {
        now = now.plusDays(1)
        assertEquals(LocalDate.of(2026, 12, 31), today.date.value)

        today.refresh()

        assertEquals(LocalDate.of(2027, 1, 1), today.date.value)
    }
}
