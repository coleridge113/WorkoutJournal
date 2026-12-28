package com.luna.workoutjournal.domain

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class WeeklySetsTest {
    // A Wednesday. Its week starts on Sunday 27 December 2026.
    private val wednesday = date("2026-12-30")

    private fun date(text: String) = LocalDate.parse(text)

    private fun day(muscle: String, date: String, sets: Int = 1) =
        MuscleDay(muscle, date(date), sets)

    private fun read(vararg days: MuscleDay, muscles: List<String> = emptyList()) =
        MuscleSets(days.toList(), muscles)

    private fun counts(today: LocalDate, vararg days: MuscleDay) =
        weeklySets(read(*days), today).rows.single().sets

    @Test
    fun `a week starts on the Sunday on or before the date`() {
        assertEquals(date("2026-12-27"), weekStart(date("2026-12-27")))
        assertEquals(date("2026-12-27"), weekStart(date("2027-01-02")))
        assertEquals(date("2027-01-03"), weekStart(date("2027-01-03")))
    }

    @Test
    fun `the first day shown is the Sunday seven weeks before this week's`() {
        assertEquals(date("2026-11-08"), firstDayShown(wednesday))
        assertEquals(date("2026-11-08"), firstDayShown(date("2026-12-27")))
        assertEquals(date("2026-11-08"), firstDayShown(date("2027-01-02")))
    }

    @Test
    fun `on a Sunday, Saturday's sets are last week's`() {
        val row =
            weeklySets(
                read(day("chest", "2026-12-26", 3), day("chest", "2026-12-27", 5)),
                date("2026-12-27")
            )
                .rows
                .single()

        assertEquals(3, row.lastWeek)
        assertEquals(5, row.thisWeek)
    }

    @Test
    fun `on a Saturday, the Sunday before it is this week's and the Saturday before last week's`() {
        val row =
            weeklySets(
                read(day("chest", "2026-12-26", 3), day("chest", "2026-12-27", 5)),
                date("2027-01-02")
            )
                .rows
                .single()

        assertEquals(3, row.lastWeek)
        assertEquals(5, row.thisWeek)
    }

    @Test
    fun `a week across the new year is one week`() {
        val sets =
            counts(date("2027-01-04"), day("chest", "2026-12-31", 2), day("chest", "2027-01-01", 4))

        assertEquals(listOf(0, 0, 0, 0, 0, 0, 6, 0), sets)
    }

    @Test
    fun `the first day shown is counted and the day before it isn't`() {
        val sets =
            counts(wednesday, day("chest", "2026-11-07", 9), day("chest", "2026-11-08", 2))

        assertEquals(listOf(2, 0, 0, 0, 0, 0, 0, 0), sets)
    }

    @Test
    fun `a day in a week after this one isn't counted`() {
        val sets =
            counts(wednesday, day("chest", "2026-12-30", 2), day("chest", "2027-01-03", 9))

        assertEquals(listOf(0, 0, 0, 0, 0, 0, 0, 2), sets)
    }

    @Test
    fun `the days of a week add up, and a week without sets is 0`() {
        val sets =
            counts(
                wednesday,
                day("chest", "2026-12-13", 4),
                day("chest", "2026-12-27", 2),
                day("chest", "2026-12-29", 3)
            )

        assertEquals(listOf(0, 0, 0, 0, 0, 4, 0, 5), sets)
    }

    @Test
    fun `the most sets over the eight weeks come first, then A to Z`() {
        val weekly =
            weeklySets(
                read(
                    day("neck", "2026-12-28", 2),
                    day("chest", "2026-12-28", 2),
                    day("lats", "2026-11-09", 3),
                    day("lats", "2026-12-21", 3),
                    day("biceps", "2026-12-28", 5)
                ),
                wednesday
            )

        assertEquals(listOf("lats", "biceps", "chest", "neck"), weekly.rows.map { it.muscle })
    }

    @Test
    fun `muscles without sets in the eight weeks are named A to Z`() {
        val weekly =
            weeklySets(
                read(
                    day("chest", "2026-12-28"),
                    day("calves", "2026-11-07", 4),
                    muscles = listOf("neck", "chest", "calves", "abdominals")
                ),
                wednesday
            )

        assertEquals(listOf("chest"), weekly.rows.map { it.muscle })
        assertEquals(listOf("abdominals", "calves", "neck"), weekly.without)
    }

    @Test
    fun `a muscle with sets whose exercises are all hidden still has its row`() {
        val weekly =
            weeklySets(read(day("neck", "2026-12-28"), muscles = listOf("chest")), wednesday)

        assertEquals(listOf("neck"), weekly.rows.map { it.muscle })
        assertEquals(listOf("chest"), weekly.without)
    }

    @Test
    fun `heights are against the highest count of any muscle`() {
        val weekly =
            weeklySets(
                read(day("chest", "2026-12-28", 8), day("lats", "2026-12-28", 2)),
                wednesday
            )

        assertEquals(8, weekly.most)
        assertEquals(listOf(0f, 0.25f, 1f), barHeights(listOf(0, 2, 8), weekly.most))
    }

    @Test
    fun `with nothing in the eight weeks no bar has a height`() {
        val weekly = weeklySets(read(muscles = listOf("chest")), wednesday)

        assertEquals(emptyList<MuscleWeeks>(), weekly.rows)
        assertEquals(0, weekly.most)
        assertEquals(List(8) { 0f }, barHeights(List(8) { 0 }, weekly.most))
    }
}
