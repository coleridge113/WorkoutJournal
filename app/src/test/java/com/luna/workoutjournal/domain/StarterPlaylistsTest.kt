package com.luna.workoutjournal.domain

import com.luna.workoutjournal.data.parseExercises
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StarterPlaylistsTest {
    private val builtIn =
        parseExercises(File("src/main/assets/exercises.json").readText()).associateBy { it.id }

    private fun names(ids: Collection<String>) = ids.map { builtIn[it]?.name }

    @Test
    fun `the starter playlists hold the spec's exercises in order`() {
        assertEquals(
            listOf(
                "Push day" to
                    listOf(
                        "Barbell Bench Press - Medium Grip",
                        "Barbell Incline Bench Press - Medium Grip",
                        "Dumbbell Shoulder Press",
                        "Side Lateral Raise",
                        "Triceps Pushdown"
                    ),
                "Pull day" to
                    listOf(
                        "Pull-up",
                        "Bent Over Barbell Row",
                        "Wide-Grip Lat Pulldown",
                        "Face Pull",
                        "Barbell Curl"
                    ),
                "Leg day" to
                    listOf(
                        "Barbell Squat",
                        "Romanian Deadlift",
                        "Leg Press",
                        "Lying Leg Curls",
                        "Standing Calf Raises"
                    )
            ),
            StarterPlaylists.playlists.map { it.name to names(it.exerciseIds) }
        )
    }

    @Test
    fun `the 40 common exercises are the starters and 25 more`() {
        val more =
            listOf(
                "Dumbbell Bench Press",
                "Incline Dumbbell Press",
                "Machine Bench Press",
                "Dumbbell Flyes",
                "Cable Crossover",
                "Push-up",
                "Dips - Chest Version",
                "Dips - Triceps Version",
                "Standing Military Press",
                "Lying Triceps Press",
                "Chin-Up",
                "One-Arm Dumbbell Row",
                "Seated Cable Rows",
                "Barbell Shrug",
                "Barbell Deadlift",
                "Dumbbell Bicep Curl",
                "Hammer Curls",
                "Leg Extensions",
                "Seated Leg Curl",
                "Barbell Hip Thrust",
                "Dumbbell Lunges",
                "Split Squat with Dumbbells",
                "Seated Calf Raise",
                "Crunches",
                "Hanging Leg Raise"
            )
        val starters = StarterPlaylists.playlists.flatMap { it.exerciseIds }

        assertEquals(15, starters.toSet().size)
        assertEquals(40, StarterPlaylists.common.size)
        assertEquals(
            (names(starters) + more).toSet(),
            names(StarterPlaylists.common).toSet()
        )
    }

    @Test
    fun `every starter has a known share`() {
        val starters = StarterPlaylists.playlists.flatMap { it.exerciseIds }

        assertTrue(starters.isNotEmpty())
        assertTrue(starters.all { builtIn[it]?.bodyWeightSharePercent != null })
    }
}
