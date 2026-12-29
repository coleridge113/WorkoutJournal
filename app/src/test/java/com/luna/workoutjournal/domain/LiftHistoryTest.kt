package com.luna.workoutjournal.domain

import com.luna.workoutjournal.domain.WeightUnit.KG
import com.luna.workoutjournal.domain.WeightUnit.LBS
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class LiftHistoryTest {
    private val latest = LocalDate.parse("2026-12-23")

    private fun set(weightGrams: Long, reps: Int, share: Int = 0, body: Long = 70_000) =
        LiftHistorySet(Weight(weightGrams), reps, body, share)

    private fun session(date: LocalDate, vararg sets: LiftHistorySet) =
        LiftSession("w$date", date, "Push day", sets.toList())

    private fun history(vararg sessions: LiftSession) = LiftHistory("Bench", sessions.toList())

    /** A session [daysBefore] the latest, with one single of [kg]. */
    private fun ago(daysBefore: Long, kg: Int) =
        session(latest.minusDays(daysBefore), set(kg * 1_000L, 1))

    @Test
    fun `the best set is the highest estimate, not the heaviest`() {
        val heavy = set(80_000, 1)
        val best = set(75_000, 5)
        val history = history(session(latest.minusDays(7), heavy), session(latest, best))

        assertEquals(best, history.best.set)
        assertEquals(latest, history.best.session.date)
        assertEquals(87_500L, history.value(history.best.session))
    }

    @Test
    fun `of equal estimates the heavier, then more reps, then the earliest is best`() {
        // 90 kg × 10 and 100 kg × 6 are both 120 kg.
        val light = set(90_000, 10)
        val heavy = set(100_000, 6)
        assertEquals(heavy, history(session(latest, light, heavy)).best.set)

        val twelve = set(60_000, 12)
        val more = set(60_000, 15)
        assertEquals(more, history(session(latest, twelve, more)).best.set)

        val first = session(latest.minusDays(1), twelve)
        assertEquals(first, history(first, session(latest, twelve)).best.session)
    }

    @Test
    fun `with no weight in any set the values are reps`() {
        val history =
            history(
                session(latest.minusDays(7), set(0, 8, 100), set(0, 10, 100)),
                session(latest, set(0, 12, 100), set(0, 11, 100))
            )

        assertTrue(history.countsReps)
        assertEquals(listOf(10L, 12L), history.sessions.map(history::value))
        assertEquals(12, history.best.set.reps)
        assertEquals(LiftChange(2, latest.minusDays(7)), history.change())
    }

    @Test
    fun `an exercise with no share and no weight counts reps too`() {
        assertTrue(history(session(latest, set(0, 8))).countsReps)
    }

    @Test
    fun `one weighted set switches every session to estimates`() {
        val history =
            history(
                session(latest.minusDays(7), set(0, 12, 100)),
                session(latest, set(10_000, 8, 100), set(0, 10, 100))
            )

        assertFalse(history.countsReps)
        assertEquals(listOf(28_000L, 31_333L), history.sessions.map(history::value))
    }

    @Test
    fun `the best set and the change are worked out once`() {
        val history = history(ago(100, 40), ago(0, 50))

        assertSame(history.best, history.best)
        assertSame(history.change(), history.change())
    }

    @Test
    fun `one session has no change`() {
        assertNull(history(ago(0, 50)).change())
    }

    @Test
    fun `now is the best of the 30 days ending on the latest session`() {
        assertEquals(
            LiftChange(20_000, null),
            history(ago(100, 40), ago(29, 60), ago(0, 50)).change()
        )
        assertEquals(
            LiftChange(10_000, null),
            history(ago(100, 40), ago(30, 60), ago(0, 50)).change()
        )
    }

    @Test
    fun `before is the best of days 90 to 119, else the last session before them`() {
        // Day 89 is too recent to be compared with.
        assertEquals(
            LiftChange(10_000, latest.minusDays(89)),
            history(ago(89, 40), ago(0, 50)).change()
        )
        assertEquals(LiftChange(10_000, null), history(ago(90, 40), ago(0, 50)).change())
        assertEquals(LiftChange(10_000, null), history(ago(119, 40), ago(0, 50)).change())
        // In the period, so it beats an older one and the best of it counts.
        assertEquals(
            LiftChange(5_000, null),
            history(ago(200, 10), ago(119, 45), ago(90, 40), ago(0, 50)).change()
        )
        assertEquals(
            LiftChange(20_000, null),
            history(ago(200, 45), ago(120, 30), ago(89, 70), ago(0, 50)).change()
        )
        assertEquals(LiftChange(10_000, null), history(ago(120, 40), ago(0, 50)).change())
    }

    @Test
    fun `after a gap or across a year the days are counted the same`() {
        val january = LocalDate.parse("2027-01-10")
        val history =
            history(
                session(january.minusDays(400), set(30_000, 1)),
                session(january.minusDays(100), set(40_000, 1)),
                session(january, set(50_000, 1))
            )

        assertEquals(LiftChange(10_000, null), history.change())
    }

    @Test
    fun `under three months of history compares the latest with the first`() {
        // The best in between doesn't count.
        assertEquals(
            LiftChange(5_000, latest.minusDays(40)),
            history(ago(40, 40), ago(20, 60), ago(0, 45)).change()
        )
    }

    @Test
    fun `the change is exact, so the handover's example rounds to 2,5 kg`() {
        val history =
            history(
                session(latest.minusDays(100), set(38_000, 10)),
                session(latest, set(40_000, 10))
            )

        val change = history.change()!!

        assertEquals(2_666L, change.amount)
        assertEquals("2.5", amountText(estimateAmount(change.amount, KG), KG))
    }

    @Test
    fun `a drop is negative, and a small change rounds to 0`() {
        assertEquals(-10_000L, history(ago(100, 60), ago(0, 50)).change()!!.amount)

        val small =
            history(
                session(latest.minusDays(100), set(50_000, 1)),
                session(latest, set(50_200, 1))
            ).change()!!

        assertEquals(200L, small.amount)
        assertEquals(0L, estimateAmount(small.amount, KG))
    }

    @Test
    fun `best reps are by weight, heaviest first, on body or not`() {
        val history =
            history(
                session(latest.minusDays(7), set(60_000, 8), set(50_000, 12)),
                session(latest, set(60_000, 6), set(50_000, 10), set(0, 15, 100), set(0, 20))
            )

        assertEquals(
            listOf(
                BestReps(6_000, false, 8, Weight(60_000)),
                BestReps(5_000, false, 12, Weight(50_000)),
                BestReps(0, false, 20, Weight(0)),
                BestReps(0, true, 15, Weight(0))
            ),
            history.bestReps(KG)
        )
    }

    @Test
    fun `weights that read the same in pounds share a row, and in kg don't`() {
        val history = history(session(latest, set(60_000, 8), set(60_010, 10)))

        assertEquals(listOf(BestReps(1_323, false, 10, Weight(60_010))), history.bestReps(LBS))
        assertEquals(
            listOf(
                BestReps(6_001, false, 10, Weight(60_010)),
                BestReps(6_000, false, 8, Weight(60_000))
            ),
            history.bestReps(KG)
        )
    }

    @Test
    fun `a best reps row keeps the weight of the set holding the record, the first of equals`() {
        val fewer = LiftHistorySet(Weight(40_412, 20_412), 5, 70_000, 0)
        val record = LiftHistorySet(Weight(40_410, 18_144), 8, 70_000, 0)
        val later = LiftHistorySet(Weight(40_410), 8, 70_000, 0)
        val history =
            history(session(latest.minusDays(7), fewer, record), session(latest, later))

        assertEquals(record.weight, history.bestReps(KG).single().weight)
    }

    private fun plottedSets(history: LiftHistory) = plotted(history).points.map { it.session.sets }

    @Test
    fun `only the latest kind is plotted, best and compared`() {
        val plain = set(100_000, 5)
        val first = set(5_000, 5, share = 100)
        val last = set(10_000, 5, share = 50)
        val history =
            history(
                session(latest.minusDays(20), plain),
                session(latest.minusDays(10), first),
                session(latest, last)
            )

        assertEquals(listOf(listOf(first), listOf(last)), plottedSets(history))
        assertEquals(last, history.best.set)
        // Two shares above 0 are one kind.
        assertEquals(latest.minusDays(10), history.change()!!.since)
    }

    @Test
    fun `the kind is that of the last set, and a mixed session is judged on those sets`() {
        val onBody = set(20_000, 5, share = 100)
        val plain = set(40_000, 5)
        val history =
            history(
                session(latest.minusDays(20), set(30_000, 5)),
                session(latest.minusDays(10), set(10_000, 5, share = 100)),
                session(latest, onBody, plain)
            )

        assertEquals(listOf(listOf(set(30_000, 5)), listOf(plain)), plottedSets(history))
        assertEquals(plain, history.best.set)
        assertEquals(LiftChange(11_667, latest.minusDays(20)), history.change())
        // The sessions and the best reps keep every set.
        assertEquals(listOf(onBody, plain), history.sessions.last().sets)
        assertEquals(4, history.bestReps(KG).size)
    }

    @Test
    fun `three months back is found among the latest kind only`() {
        val history =
            history(
                ago(200, 40),
                session(latest.minusDays(100), set(90_000, 1, share = 100)),
                ago(0, 50)
            )

        assertEquals(LiftChange(10_000, null), history.change())
    }

    @Test
    fun `one session of the latest kind has no change`() {
        val onBody = session(latest.minusDays(100), set(10_000, 5, share = 100))

        assertNull(history(onBody, session(latest, set(40_000, 5))).change())
    }

    @Test
    fun `a lift that counts reps takes both kinds`() {
        val history =
            history(
                session(latest.minusDays(7), set(0, 15, share = 100)),
                session(latest, set(0, 10))
            )

        assertEquals(2, plotted(history).points.size)
        assertEquals(15, history.best.set.reps)
        assertEquals(LiftChange(-5, latest.minusDays(7)), history.change())
    }
}
