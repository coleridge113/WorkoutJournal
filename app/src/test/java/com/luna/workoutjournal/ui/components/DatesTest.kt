package com.luna.workoutjournal.ui.components

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class DatesTest {
    private val today = LocalDate.of(2026, 12, 28)

    @Test
    fun `a workout of this year is dated without it`() {
        assertEquals("Sat 26 Dec", workoutDate(LocalDate.of(2026, 12, 26), today))
    }

    @Test
    fun `a workout of another year is dated with it`() {
        assertEquals("Tue 23 Dec 2025", workoutDate(LocalDate.of(2025, 12, 23), today))
    }
}
