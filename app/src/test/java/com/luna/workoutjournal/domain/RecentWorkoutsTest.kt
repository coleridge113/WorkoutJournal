package com.luna.workoutjournal.domain

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class RecentWorkoutsTest {
    private val today = LocalDate.parse("2026-12-27")

    @Test
    fun `today, a weekday or a date`() {
        assertEquals(DayName.TODAY, dayName(today, today))
        assertEquals(DayName.WEEKDAY, dayName(today.minusDays(6), today))
        assertEquals(DayName.DATE, dayName(today.minusDays(7), today))
        // The phone's clock or zone moved back.
        assertEquals(DayName.DATE, dayName(today.plusDays(1), today))
    }

    private fun workout(number: Int, volume: Long) = DayWorkout(
        "w$number",
        LocalDate.of(2026, 12, number),
        "Pull day",
        volume,
        HeatLevel.THREE
    )

    @Test
    fun `a record of one workout has no usual`() {
        val record = playlistRecord(listOf(workout(1, 5_000)))

        assertEquals(PlaylistRecord(null, 5_000, 1, listOf(workout(1, 5_000))), record)
    }

    @Test
    fun `the usual includes the latest, and the recent ones are oldest first`() {
        val newestFirst = (9 downTo 1).map { workout(it, it * 1_000L) }

        val record = playlistRecord(newestFirst)

        // The average of the latest 8: 2,000 to 9,000.
        assertEquals(5_500L, record.usualGrams)
        assertEquals(9_000L, record.bestGrams)
        assertEquals(9, record.count)
        assertEquals((4..9).map { "w$it" }, record.recent.map { it.id })
    }
}
