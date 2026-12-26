package com.luna.workoutjournal.domain

import com.luna.workoutjournal.domain.Goal.MatchesBest
import com.luna.workoutjournal.domain.Goal.NeedsMore
import com.luna.workoutjournal.domain.Goal.NewBest
import com.luna.workoutjournal.domain.Goal.ToBest
import com.luna.workoutjournal.domain.Goal.ToUsual
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VolumeGoalTest {
    /** Averages to 6,400 kg and peaks at 6,700 kg. */
    private val earlier = listOf(6_400_000L, 6_700_000L, 6_100_000L)

    private fun goal(volumeGrams: Long?) = volumeGoal(volumeGrams, earlier).goal

    @Test
    fun `the pull day example, set by set`() {
        assertEquals(ToUsual(4_095_000), goal(2_305_000))
        assertEquals(ToBest(300_000), goal(6_400_000))
        assertEquals(
            VolumeGoal(HeatLevel.NEW_BEST, 1f, NewBest),
            volumeGoal(6_830_000, earlier)
        )
    }

    @Test
    fun `before the first set there is no level and the bar is empty`() {
        assertEquals(VolumeGoal(null, 0f, ToUsual(6_400_000)), volumeGoal(null, earlier))
    }

    @Test
    fun `a set that lifted nothing still has a level`() {
        assertEquals(HeatLevel.ONE, volumeGoal(0, earlier).level)
    }

    @Test
    fun `two earlier workouts give no usual and no bar`() {
        val two = listOf(6_000_000L, 5_000_000L)

        assertEquals(VolumeGoal(null, null, NeedsMore(2)), volumeGoal(null, two))
        assertEquals(
            VolumeGoal(HeatLevel.THREE, null, NeedsMore(2)),
            volumeGoal(9_000_000, two)
        )
        assertEquals(NeedsMore(0), volumeGoal(1_000, emptyList()).goal)
    }

    @Test
    fun `three earlier workouts give a usual and a bar`() {
        val result = volumeGoal(3_350_000, earlier)

        assertEquals(ToUsual(3_050_000), result.goal)
        assertEquals(0.5f, result.fraction!!, 0.0001f)
    }

    @Test
    fun `the edges between goals`() {
        assertEquals(ToUsual(1), goal(6_399_999))
        assertEquals(ToBest(300_000), goal(6_400_000))
        assertEquals(ToBest(1), goal(6_699_999))
        assertEquals(MatchesBest, goal(6_700_000))
        assertEquals(NewBest, goal(6_700_001))
    }

    @Test
    fun `a usual equal to the best goes straight to matching it`() {
        val same = List(3) { 5_000_000L }

        assertEquals(ToUsual(1), volumeGoal(4_999_999, same).goal)
        assertEquals(MatchesBest, volumeGoal(5_000_000, same).goal)
        assertEquals(NewBest, volumeGoal(5_000_001, same).goal)
    }

    @Test
    fun `the bar stops at full`() {
        assertEquals(1f, volumeGoal(6_700_000, earlier).fraction)
        assertEquals(1f, volumeGoal(9_000_000, earlier).fraction)
    }

    @Test
    fun `a best of zero`() {
        val none = List(3) { 0L }

        assertEquals(VolumeGoal(HeatLevel.THREE, 1f, MatchesBest), volumeGoal(0, none))
        assertNull(volumeGoal(null, none).level)
    }

    @Test
    fun `the level is the one saved on finishing`() {
        listOf(0L, 6_099_000L, 6_200_000L, 6_400_000L, 6_720_000L).forEach {
            assertEquals(rateWorkout(it, earlier).level, volumeGoal(it, earlier).level)
        }
    }

    @Test
    fun `volume rounds to the nearest kg`() {
        assertEquals("0", volumeKgText(499))
        assertEquals("1", volumeKgText(500))
        assertEquals("6,830", volumeKgText(6_830_000))
        assertEquals("6,830", volumeKgText(6_830_499))
    }

    @Test
    fun `a distance rounds up, so it never reads 0`() {
        assertEquals("1", distanceKgText(1))
        assertEquals("1", distanceKgText(1_000))
        assertEquals("2", distanceKgText(1_001))
        assertEquals("4,095", distanceKgText(4_095_000))
    }
}
