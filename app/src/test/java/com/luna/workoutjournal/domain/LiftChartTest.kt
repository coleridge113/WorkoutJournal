package com.luna.workoutjournal.domain

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class LiftChartTest {
    private fun date(text: String) = LocalDate.parse(text)

    private fun session(date: LocalDate, kg: Int = 50, id: String = "$date") =
        LiftSession(id, date, "Push day", listOf(LiftHistorySet(kg * 1_000L, 1, 70_000, 0)))

    private fun history(sessions: List<LiftSession>) = LiftHistory("bench", "Bench", sessions)

    /** [count] sessions, [apart] days apart, from a Sunday. */
    private fun sessions(count: Int, apart: Long) =
        (0 until count).map { session(date("2026-01-04").plusDays(it * apart), id = "$it") }

    @Test
    fun `up to 60 sessions each is a point`() {
        listOf(1, 2, 60).forEach { count ->
            val plotted = plotted(history(sessions(count, 30)))

            assertEquals(Grouping.EACH, plotted.grouping)
            assertEquals(count, plotted.points.size)
        }
    }

    @Test
    fun `over 60 sessions the best of each week is a point`() {
        val sessions = sessions(61, 1)
        val plotted = plotted(history(sessions))

        assertEquals(Grouping.WEEK, plotted.grouping)
        assertEquals(9, plotted.points.size)
    }

    @Test
    fun `a week runs from Sunday to Saturday, and its point is its best session`() {
        // Sunday 4 to Saturday 10 January, then Sunday 11.
        val rest = (0 until 58).map { session(date("2026-02-01").plusDays(it % 7L), id = "r$it") }
        val sessions =
            listOf(
                session(date("2026-01-04"), 50),
                session(date("2026-01-07"), 70),
                session(date("2026-01-10"), 70),
                session(date("2026-01-11"), 40)
            ) + rest

        val points = plotted(history(sessions)).points

        assertEquals(
            listOf(date("2026-01-07"), date("2026-01-11"), date("2026-02-01")),
            points.map { it.session.date }
        )
        assertEquals(listOf(70_000L, 40_000L, 50_000L), points.map { it.value })
    }

    @Test
    fun `over 60 weeks the best of each month is a point`() {
        // 61 sessions, the last one 59 weeks after the first: 60 weeks in all.
        val sixty = sessions(60, 7) + session(date("2026-01-04").plusWeeks(59), id = "again")
        assertEquals(Grouping.WEEK, plotted(history(sixty)).grouping)

        val more = plotted(history(sessions(61, 7)))
        assertEquals(Grouping.MONTH, more.grouping)
        // January 2026 to February 2027.
        assertEquals(14, more.points.size)
    }

    @Test
    fun `points are placed by date`() {
        val places =
            places(listOf(date("2026-01-01"), date("2026-01-02"), date("2026-01-05")))

        assertEquals(listOf(0f, 0.25f, 1f), places)
    }

    @Test
    fun `one day spreads the points evenly, and a lone one sits on the right`() {
        val day = date("2026-01-01")

        assertEquals(listOf(0f, 0.5f, 1f), places(listOf(day, day, day)))
        assertEquals(listOf(1f), places(listOf(day)))
    }

    /** The plot of the page: 166 dp with 20 kept clear under the best. */
    private fun scale(vararg values: Double) = chartScale(values.toList(), 166f, 20f)

    @Test
    fun `guides are round values clear of the best line`() {
        assertEquals(ChartScale(70.0, 87.5, listOf(70.0, 80.0)), scale(87.5, 70.0, 80.0))
        assertEquals(ChartScale(7.0, 12.0, listOf(8.0, 10.0)), scale(7.0, 12.0))
        assertEquals(ChartScale(155.0, 605.0, listOf(200.0, 400.0)), scale(155.0, 605.0))
    }

    @Test
    fun `a lowest value saved a hair over a round one keeps its guide`() {
        // 140 lb is saved as 63,503 g, which reads back as 140.0001.
        val scale = scale(63_503 / 453.59237, 190.0)

        assertEquals(listOf(140.0, 160.0, 180.0), scale.guides)
    }

    @Test
    fun `equal values have no guides, and sit on the best line`() {
        val scale = scale(50.0, 50.0)

        assertEquals(ChartScale(50.0, 50.0, emptyList()), scale)
        assertEquals(1f, scale.place(50.0))
    }

    @Test
    fun `a range with no whole number has one guide under it`() {
        val scale = scale(83.2, 83.9)

        assertEquals(ChartScale(83.0, 83.9, listOf(83.0)), scale)
        assertEquals(0f, scale.place(83.0))
        assertEquals(1f, scale.place(83.9))
    }

    private fun texts(first: String, last: String) =
        monthLabels(date(first), date(last)).months.map { it.text }

    @Test
    fun `at most four months are labelled`() {
        assertEquals(listOf("Mar", "Jun", "Sep", "Dec"), texts("2026-03-02", "2026-12-23"))
        assertEquals(listOf("Aug", "Oct", "Dec"), texts("2026-08-02", "2026-12-23"))
        assertEquals(
            listOf("Apr 25", "Oct 25", "Apr 26", "Oct 26"),
            texts("2025-04-10", "2026-12-23")
        )
    }

    @Test
    fun `the first month starts at the first point, the others on their 1st`() {
        val labels = monthLabels(date("2026-11-30"), date("2026-12-02"))

        assertEquals(listOf(AxisLabel("Nov", 0f), AxisLabel("Dec", 0.5f)), labels.months)
        assertEquals(listOf(AxisLabel("30 Nov", 0f), AxisLabel("2 Dec", 1f)), labels.dates)
    }

    /** Every character 10 wide, 5 between labels, in a plot 300 wide. */
    private fun fit(first: String, last: String) =
        fitLabels(monthLabels(date(first), date(last)), { it.length * 10f }, 5f, 300f)

    @Test
    fun `labels are centred and kept inside the plot`() {
        // 1 October is half way from 1 August to 1 December.
        assertEquals(
            listOf(PlacedLabel("Aug", 0f), PlacedLabel("Oct", 135f), PlacedLabel("Dec", 270f)),
            fit("2026-08-01", "2026-12-01")
        )
    }

    @Test
    fun `a label that would touch the one before is left out`() {
        val labels =
            AxisLabels(
                listOf(AxisLabel("Aug", 0f), AxisLabel("Sep", 0.1f), AxisLabel("Oct", 0.5f)),
                emptyList()
            )

        assertEquals(
            listOf(PlacedLabel("Aug", 0f), PlacedLabel("Oct", 135f)),
            fitLabels(labels, { 30f }, 5f, 300f)
        )
    }

    @Test
    fun `with fewer than two months left, or one month, the dates are labelled`() {
        assertEquals(
            listOf(PlacedLabel("30 Nov", 0f), PlacedLabel("31 Dec", 240f)),
            fit("2026-11-30", "2026-12-31")
        )
        assertEquals(
            listOf(PlacedLabel("2 Dec", 0f), PlacedLabel("30 Dec", 240f)),
            fit("2026-12-02", "2026-12-30")
        )
        assertEquals(listOf(PlacedLabel("2 Dec", 0f)), fit("2026-12-02", "2026-12-02"))
    }

    @Test
    fun `the nearest point is picked, the later on a tie`() {
        val places = listOf(0f, 0.5f, 0.5f, 1f)

        assertEquals(0, nearest(places, -1f))
        assertEquals(0, nearest(places, 0.2f))
        assertEquals(2, nearest(places, 0.25f))
        assertEquals(2, nearest(places, 0.6f))
        assertEquals(3, nearest(places, 0.75f))
    }
}
