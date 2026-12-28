package com.luna.workoutjournal.domain

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

class MuscleGroupTest {
    @Test
    fun `every muscle in the built-in list is in exactly one group`() {
        val listed = Regex("\"muscle\"\\s*:\\s*\"([^\"]+)\"")
            .findAll(File("src/main/assets/exercises.json").readText())
            .map { it.groupValues[1] }
            .toSet()

        assertEquals(listed.sorted(), MuscleGroup.entries.flatMap { it.muscles }.sorted())
    }
}
