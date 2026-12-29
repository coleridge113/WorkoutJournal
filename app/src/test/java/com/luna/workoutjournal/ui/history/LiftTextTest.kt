package com.luna.workoutjournal.ui.history

import com.luna.workoutjournal.R
import com.luna.workoutjournal.domain.BestReps
import com.luna.workoutjournal.domain.Grouping
import com.luna.workoutjournal.domain.LiftHistory
import com.luna.workoutjournal.domain.LiftHistorySet
import com.luna.workoutjournal.domain.LiftSession
import com.luna.workoutjournal.domain.Weight
import com.luna.workoutjournal.domain.WeightUnit
import com.luna.workoutjournal.domain.WeightUnit.KG
import com.luna.workoutjournal.domain.WeightUnit.LBS
import com.luna.workoutjournal.domain.both
import com.luna.workoutjournal.ui.workout.FakeSetWords
import com.luna.workoutjournal.ui.workout.SetWords
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private val words = object : LiftWords, SetWords by FakeSetWords {
    override fun withUnit(number: String, unit: WeightUnit) =
        if (unit == KG) "$number kg" else "$number lb"

    override fun added(weight: String) = "+$weight"

    override fun bodyWeight() = "Body weight"

    override fun bothParts(first: String, second: String) = "$first + $second"

    override fun totalParts(total: String, parts: String) = "$total = $parts"

    override fun reps(count: Int) = if (count == 1) "1 rep" else "$count reps"

    override fun oneSession(date: String) = "1 session, $date"

    override fun sessionsSince(count: Int, month: String) = "$count sessions since $month"

    override fun up(amount: String) = "Up $amount"

    override fun down(amount: String) = "Down $amount"

    override fun noChange() = "No change"

    override fun inThreeMonths() = "in 3 months"

    override fun since(date: String) = "since $date"

    override fun period(change: String, period: String) = "$change $period"

    override fun point(date: String, figures: String) = "$date: $figures"

    override fun withEstimate(set: String, estimate: String) = "$set, estimate $estimate"

    override fun estimateSubject() = "Estimated one-rep max"

    override fun repsSubject() = "Most reps in one set"

    override fun sessions(count: Int) = if (count == 1) "1 session" else "$count sessions"

    override fun chartLabel(subject: String, sessions: String, change: String, best: String) =
        "$subject, $sessions, $change. Best $best."
}

class LiftTextTest {
    private val today = LocalDate.parse("2026-12-28")

    private fun session(date: String, vararg sets: LiftHistorySet) =
        LiftSession("w$date", LocalDate.parse(date), "Push day", sets.toList())

    private fun history(vararg sessions: LiftSession) =
        LiftHistory("Bench press", sessions.toList())

    private fun set(grams: Long, reps: Int, share: Int = 0) =
        LiftHistorySet(Weight(grams), reps, 70_000, share)

    private fun onBody(grams: Long, reps: Int) = LiftHistorySet(Weight(grams), reps, 70_000, 100)

    @Test
    fun `the chart note tells one session from a change of body weight use`() {
        val first = session("2026-12-21", onBody(10_000, 8))

        assertEquals(R.string.lift_chart_starts, chartStartsNote(history(first)))
        assertEquals(
            R.string.lift_chart_starts_body_weight,
            chartStartsNote(history(first, session("2026-12-23", set(40_000, 8))))
        )
    }

    @Test
    fun `the session count names the first month, or the only day`() {
        assertEquals(
            "1 session, Wed 23 Dec",
            sessionCountText(history(session("2026-12-23", set(75_000, 5))), today, words)
        )
        assertEquals(
            "2 sessions since March 2026",
            sessionCountText(
                history(
                    session("2026-03-04", set(60_000, 5)),
                    session("2026-12-23", set(75_000, 5))
                ),
                today,
                words
            )
        )
        assertEquals(
            "1 session, Tue 23 Dec 2025",
            sessionCountText(history(session("2025-12-23", set(75_000, 5))), today, words)
        )
    }

    @Test
    fun `the best set and its estimate in kg and lb`() {
        val history = history(session("2026-12-23", set(75_000, 5)))

        assertEquals("75 kg × 5", bestSetText(history, KG, words))
        assertEquals("87.5 kg", estimateText(history, KG, words))
        assertEquals("165.3 lb × 5", bestSetText(history, LBS, words))
        assertEquals("193 lb", estimateText(history, LBS, words))
    }

    @Test
    fun `a lift that counts reps has no estimate, and one rep is singular`() {
        val one = history(session("2026-12-23", onBody(0, 1)))

        assertEquals("1 rep", bestSetText(one, KG, words))
        assertNull(estimateText(one, KG, words))
        assertEquals(
            "12 reps",
            bestSetText(history(session("2026-12-23", onBody(0, 12))), KG, words)
        )
    }

    @Test
    fun `with added weight the best set and estimate show what is added`() {
        val added = history(session("2026-12-23", onBody(10_000, 8)))

        assertEquals("+10 kg × 8", bestSetText(added, KG, words))
        // (70 + 10) × (1 + 8 ÷ 30) − 70
        assertEquals("+31.5 kg", estimateText(added, KG, words))

        val without =
            history(session("2026-12-16", onBody(2_500, 1)), session("2026-12-23", onBody(0, 20)))
        assertEquals("Body × 20", bestSetText(without, KG, words))
        assertEquals("+28 kg", estimateText(without, KG, words))
    }

    @Test
    fun `the change says which way and since when`() {
        fun change(first: String, from: Long, to: Long, last: String = "2026-12-23") = changeText(
            history(session(first, set(from, 1)), session(last, set(to, 1))),
            KG,
            today,
            words
        )

        assertEquals("Up 6.5 kg in 3 months", change("2026-03-04", 81_000, 87_500))
        assertEquals("Down 2.5 kg since October", change("2026-10-04", 80_000, 77_500))
        assertEquals("Up 2.5 kg since 16 Dec", change("2026-12-16", 50_000, 52_500))
        assertEquals("No change since 16 Dec", change("2026-12-16", 50_000, 50_100))
        assertEquals(
            "Up 5 kg since October 2025",
            change("2025-10-04", 50_000, 55_000, "2025-12-23")
        )
        assertEquals(
            "Up 5 kg since 4 Dec 2025",
            change("2025-12-04", 50_000, 55_000, "2025-12-23")
        )
    }

    @Test
    fun `a change in reps, and none with one session`() {
        val history =
            history(session("2026-12-16", onBody(0, 9)), session("2026-12-23", onBody(0, 10)))

        assertEquals("Up 1 rep since 16 Dec", changeText(history, KG, today, words))
        assertNull(
            changeText(history(session("2026-12-23", onBody(0, 9))), KG, today, words)
        )
    }

    @Test
    fun `the caption says what one point stands for`() {
        val weighted = history(session("2026-12-23", set(75_000, 5)))
        val body = history(session("2026-12-23", onBody(0, 5)))

        assertEquals(R.string.lift_estimate_each, chartCaption(weighted, Grouping.EACH))
        assertEquals(R.string.lift_reps_each, chartCaption(body, Grouping.EACH))
        assertEquals(R.string.lift_estimate_week, chartCaption(weighted, Grouping.WEEK))
        assertEquals(R.string.lift_reps_month, chartCaption(body, Grouping.MONTH))
    }

    @Test
    fun `a tapped point is read with its best set and estimate`() {
        fun caption(vararg sets: LiftHistorySet): String {
            val session = session("2026-10-17", *sets)
            return pointText(history(session), session, KG, today, words)
        }

        assertEquals("Sat 17 Oct: 67.5 kg × 7, estimate 83.5 kg", caption(set(67_500, 7)))
        assertEquals("Sat 17 Oct: 10 reps", caption(onBody(0, 8), onBody(0, 10)))
        assertEquals("Sat 17 Oct: +10 kg × 8, estimate +31.5 kg", caption(onBody(10_000, 8)))

        val body = session("2026-10-17", onBody(0, 12))
        val added = session("2026-10-24", onBody(5_000, 5))
        assertEquals(
            "Sat 17 Oct: Body × 12, estimate +28 kg",
            pointText(history(body, added), body, KG, today, words)
        )
    }

    @Test
    fun `the chart is summed up with its change and best`() {
        val weighted =
            history(session("2026-12-16", set(75_000, 1)), session("2026-12-23", set(75_000, 5)))
        val body =
            history(session("2026-12-16", onBody(0, 9)), session("2026-12-23", onBody(0, 12)))

        assertEquals(
            "Estimated one-rep max, 2 sessions, up 12.5 kg since 16 Dec. Best 87.5 kg.",
            chartLabel(weighted, KG, today, words)
        )
        assertEquals(
            "Most reps in one set, 2 sessions, up 3 reps since 16 Dec. Best 12 reps.",
            chartLabel(body, KG, today, words)
        )
    }

    @Test
    fun `a best reps row names its weight`() {
        assertEquals("75 kg", repsWeightText(BestReps(7_500, false, 5, Weight(0)), KG, words))
        assertEquals("+10 kg", repsWeightText(BestReps(1_000, true, 8, Weight(0)), KG, words))
        assertEquals("Body weight", repsWeightText(BestReps(0, true, 12, Weight(0)), KG, words))
        assertEquals("165.3 lb", repsWeightText(BestReps(1_653, false, 5, Weight(0)), LBS, words))
    }

    @Test
    fun `a session's sets don't break inside one set`() {
        val session = session("2026-12-23", set(75_000, 5), set(72_500, 6))
        val body = session("2026-12-23", onBody(0, 12), onBody(10_000, 8))

        assertEquals(
            "75\u00A0×\u00A05, 72.5\u00A0×\u00A06",
            sessionSetsText(session, KG, words)
        )
        assertEquals(
            "Body\u00A0×\u00A012, Body\u00A0+\u00A010\u00A0×\u00A08",
            sessionSetsText(body, KG, words)
        )
    }

    @Test
    fun `the chart counts its own sessions, and the page counts them all`() {
        val mixed = LiftHistorySet(Weight(40_412, 20_412), 5, 70_000, 0)
        val history = history(
            session("2026-12-02", mixed),
            session("2026-12-16", onBody(5_000, 5)),
            session("2026-12-23", onBody(10_000, 5))
        )

        assertTrue(", 2 sessions, " in chartLabel(history, KG, today, words))
        assertEquals("3 sessions since December 2026", sessionCountText(history, today, words))
        // No point of the chart is mixed.
        assertFalse(hasMixed(history, KG))
    }

    @Test
    fun `a mixed set is marked in the best set, a tapped point and the sessions`() {
        val mixed = LiftHistorySet(Weight(40_412, 20_412), 5, 70_000, 0)
        val session = session("2026-12-23", mixed)
        val history = history(session)

        assertEquals("40.41* kg × 5", bestSetText(history, KG, words))
        assertEquals("89.1* lb × 5", bestSetText(history, LBS, words))
        assertTrue(pointText(history, session, KG, today, words).contains("40.41* kg × 5"))
        assertEquals("40.41*\u00A0×\u00A05", sessionSetsText(session, KG, words))
    }

    @Test
    fun `estimates and best reps have no mark`() {
        val mixed = LiftHistorySet(Weight(40_412, 20_412), 5, 70_000, 0)
        val history = history(session("2026-12-23", mixed))

        assertFalse(estimateText(history, KG, words)!!.contains('*'))
        assertEquals("40.41 kg", repsWeightText(history.bestReps(KG).single(), KG, words))
    }

    @Test
    fun `a mixed weight's parts are the exercise's unit first, without a part of 0`() {
        assertEquals("20 kg + 45 lb", partsText(both, KG, words))
        assertEquals("45 lb + 20 kg", partsText(both, LBS, words))
        assertEquals("45 lb", partsText(Weight(20_412, 20_412), KG, words))
        assertEquals("20 kg", partsText(Weight(20_000, 0), LBS, words))
    }

    @Test
    fun `an unmixed weight has no parts`() {
        assertNull(partsText(Weight(40_000), KG, words))
        assertNull(partsText(Weight(40_000, 0), KG, words))
        assertNull(partsText(Weight(20_412, 20_412), LBS, words))
    }

    @Test
    fun `a session has one line for each different mix, in the order lifted`() {
        fun lifted(grams: Long, lb: Long?, reps: Int) =
            LiftHistorySet(Weight(grams, lb), reps, 70_000, 0)

        val session = session(
            "2026-12-23",
            lifted(75_412, 20_412, 5),
            lifted(80_000, null, 5),
            lifted(75_412, 20_412, 4),
            lifted(40_412, 20_412, 8)
        )

        assertEquals(
            listOf("75.41* = 55 kg + 45 lb", "40.41* = 20 kg + 45 lb"),
            sessionPartsTexts(session, KG, words)
        )
        assertEquals(
            emptyList<String>(),
            sessionPartsTexts(session("2026-12-23", set(75_000, 5)), KG, words)
        )
    }

    @Test
    fun `a tapped point has the parts of its best set`() {
        val mixed = LiftHistorySet(Weight(75_412, 20_412), 5, 70_000, 0)
        val plain = session("2026-12-16", set(60_000, 5))
        val best = session("2026-12-23", set(20_000, 5), mixed)
        val history = history(plain, best)

        assertEquals("55 kg + 45 lb", pointPartsText(history, best, KG, words))
        assertNull(pointPartsText(history, plain, KG, words))
        assertTrue(hasMixed(history, KG))
        assertFalse(hasMixed(history(plain), KG))
    }
}
