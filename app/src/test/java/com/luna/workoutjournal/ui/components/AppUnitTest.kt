package com.luna.workoutjournal.ui.components

import com.luna.workoutjournal.domain.WeightUnit.KG
import com.luna.workoutjournal.domain.WeightUnit.LBS
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

class AppUnitTest {
    @Test
    fun `an exercise's own unit is shown, whatever the app's`() {
        assertEquals(LBS, LBS.orApp(KG))
        assertEquals(KG, KG.orApp(LBS))
    }

    @Test
    fun `an exercise with none is shown in the app's`() {
        assertEquals(KG, null.orApp(KG))
        assertEquals(LBS, null.orApp(LBS))
    }

    /** The screens can't be run here, so their source is read. */
    @Test
    fun `no screen picks between the two by itself`() {
        val picked = Regex("""\?:\s*(LocalWeightUnit\.current|appUnit\(?\)?)\b""")

        val found = File("src/main/java/com/luna/workoutjournal/ui").walk()
            .filter { it.extension == "kt" && it.name != "LocalWeightUnit.kt" }
            // The workout's own rule, which its state is made with.
            .filter { it.name != "WorkoutPages.kt" }
            .filter { picked.containsMatchIn(it.readText()) }
            .map { it.name }
            .toList()

        assertEquals(emptyList<String>(), found)
    }
}
