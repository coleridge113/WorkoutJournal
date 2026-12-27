package com.luna.workoutjournal.domain

import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MonthGridTest {
    private val today = LocalDate.parse("2026-12-26")

    private fun workout(date: String, level: HeatLevel, id: String = date) =
        DayWorkout(id, LocalDate.parse(date), "Pull day", 6_000_000, level)

    private fun grid(month: String, workouts: List<DayWorkout> = emptyList()) =
        monthGrid(YearMonth.parse(month), today, workouts)

    @Test
    fun `a month starting on a Sunday has no blanks`() {
        val grid = grid("2026-11")

        assertEquals(0, grid.blanks)
        assertEquals(30, grid.days.size)
        assertEquals(LocalDate.parse("2026-11-01"), grid.days.first().date)
    }

    @Test
    fun `31 days starting on a Saturday take six weeks`() {
        val grid = grid("2026-08")

        assertEquals(6, grid.blanks)
        assertEquals(31, grid.days.size)
        assertEquals(6, (grid.blanks + grid.days.size + 6) / 7)
    }

    @Test
    fun `February in a leap year`() {
        val grid = grid("2028-02")

        assertEquals(2, grid.blanks)
        assertEquals(29, grid.days.size)
    }

    @Test
    fun `days before, on and after today`() {
        val days = grid("2026-12").days

        assertEquals(DayTime.PAST, days[24].time)
        assertEquals(DayTime.TODAY, days[25].time)
        assertEquals(DayTime.FUTURE, days[26].time)
    }

    @Test
    fun `a day with two workouts has the higher level and lists both`() {
        val low = workout("2026-12-10", HeatLevel.ONE, "low")
        val high = workout("2026-12-10", HeatLevel.FOUR, "high")

        val day = grid("2026-12", listOf(high, low)).days[9]

        assertEquals(HeatLevel.FOUR, day.level)
        assertEquals(listOf(high, low), day.workouts)
    }

    @Test
    fun `a workout on the last day, and none elsewhere`() {
        val days = grid("2026-11", listOf(workout("2026-11-30", HeatLevel.TWO))).days

        assertEquals(HeatLevel.TWO, days.last().level)
        assertNull(days.first().level)
        assertEquals(emptyList<DayWorkout>(), days.first().workouts)
    }

    @Test
    fun `an empty month totals nothing`() {
        assertEquals(0L, grid("2026-12").totalGrams)
    }

    @Test
    fun `the total counts every workout, on the first and last day too`() {
        val workouts =
            listOf(
                workout("2026-12-01", HeatLevel.ONE, "first"),
                workout("2026-12-10", HeatLevel.ONE, "a"),
                workout("2026-12-10", HeatLevel.ONE, "b"),
                workout("2026-12-31", HeatLevel.ONE, "last")
            )

        assertEquals(24_000_000L, grid("2026-12", workouts).totalGrams)
    }

    @Test
    fun `the weeks a month takes`() {
        assertEquals(5, grid("2026-12").weeks)
        assertEquals(6, grid("2027-01").weeks)
    }
}
