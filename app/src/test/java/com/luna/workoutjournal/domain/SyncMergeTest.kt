package com.luna.workoutjournal.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class SyncMergeTest {
    @Test
    fun `the newer change wins, and one never marked is older than any`() {
        assertEquals(Side.CLOUD, newerSide(phoneChangedAt = 1, cloudChangedAt = 2))
        assertEquals(Side.PHONE, newerSide(phoneChangedAt = 3, cloudChangedAt = 2))
        assertEquals(Side.SAME, newerSide(phoneChangedAt = 2, cloudChangedAt = 2))
        assertEquals(Side.CLOUD, newerSide(phoneChangedAt = null, cloudChangedAt = 0))
    }

    @Test
    fun `a deleted workout wins whatever the times`() {
        assertEquals(Side.CLOUD, workoutSide(false, true, false, 9, 1))
        assertEquals(Side.PHONE, workoutSide(true, false, false, 1, 9))
        assertEquals(Side.SAME, workoutSide(true, true, false, 1, 1))
        assertEquals(Side.CLOUD, workoutSide(false, false, false, 1, 9))
    }

    @Test
    fun `the cloud's copy of a workout finished twice wins however old`() {
        assertEquals(Side.CLOUD, workoutSide(false, false, true, 9, 1))
    }

    @Test
    fun `a taken name gets the next free number`() {
        val renamed = renames(
            builtIn = emptyList(),
            fromCloud = listOf(Named("c1", "Push"), Named("c2", "push (2)")),
            fromPhone = listOf(Named("p1", "PUSH"), Named("p2", "Push (3)"), Named("p3", "Legs"))
        )

        // "(3)" is another phone item's, which keeps its name.
        assertEquals(mapOf("p1" to "PUSH (4)"), renamed)
    }

    @Test
    fun `a numbered name stays within the longest one allowed`() {
        val long = "a".repeat(40)

        val renamed =
            renames(emptyList(), listOf(Named("c", long)), listOf(Named("p", long)))

        assertEquals("a".repeat(36) + " (2)", renamed["p"])
        assertEquals(
            NameCheck.Ok(renamed.getValue("p")),
            checkName(renamed.getValue("p"), listOf())
        )
    }

    @Test
    fun `a built-in name is never changed, so the other one is`() {
        val renamed =
            renames(listOf("Curl"), listOf(Named("c", "curl")), listOf(Named("p", "Curl")))

        assertEquals(mapOf("c" to "curl (2)", "p" to "Curl (3)"), renamed)
    }

    @Test
    fun `two of the cloud's with one name are left as they are`() {
        val renamed =
            renames(emptyList(), listOf(Named("c1", "Push"), Named("c2", "Push")), emptyList())

        assertEquals(emptyMap<String, String>(), renamed)
    }
}
