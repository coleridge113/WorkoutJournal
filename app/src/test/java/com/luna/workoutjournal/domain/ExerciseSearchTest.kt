package com.luna.workoutjournal.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class ExerciseSearchTest {
    private fun exercise(name: String, muscle: String = "chest", isCustom: Boolean = false) =
        Exercise(id = name, name = name, muscle = muscle, sharePercent = 0, isCustom = isCustom)

    private val all =
        listOf(
            exercise("Pull-up", "lats"),
            exercise("Dumbbell Bench Press"),
            exercise("Barbell Curl", "biceps"),
            exercise("cable Crossover"),
            exercise("Arnold Press", "shoulders")
        )

    private fun search(
        query: String = "",
        muscle: String? = null,
        yours: Set<String> = emptySet(),
        common: Set<String> = emptySet(),
        list: List<Exercise> = all
    ) = searchExercises(list, query, setOfNotNull(muscle), yours, common).map { it.name }

    @Test
    fun `pull up and pullup find Pull-up`() {
        assertEquals(listOf("Pull-up"), search("pull up"))
        assertEquals(listOf("Pull-up"), search("pullup"))
        assertEquals(listOf("Pull-up"), search("PULL-UP"))
    }

    @Test
    fun `words match in any order`() {
        assertEquals(listOf("Dumbbell Bench Press"), search("bench dumbbell"))
    }

    @Test
    fun `every word must be in the name`() {
        assertEquals(emptyList<String>(), search("bench barbell"))
    }

    @Test
    fun `only the name is searched`() {
        assertEquals(emptyList<String>(), search("lats"))
    }

    @Test
    fun `a muscle filter keeps only that muscle`() {
        assertEquals(listOf("cable Crossover", "Dumbbell Bench Press"), search(muscle = "chest"))
        assertEquals(listOf("Arnold Press"), search("press", muscle = "shoulders"))
    }

    @Test
    fun `several muscles keep the exercises of any of them`() {
        assertEquals(
            listOf("Barbell Curl", "Pull-up"),
            searchExercises(all, "", setOf("lats", "biceps"), emptySet(), emptySet())
                .map { it.name }
        )
    }

    @Test
    fun `yours come first, then common, then the rest, each A to Z`() {
        assertEquals(
            listOf(
                "Barbell Curl",
                "Pull-up",
                "cable Crossover",
                "Dumbbell Bench Press",
                "Arnold Press"
            ),
            search(
                yours = setOf("Pull-up", "Barbell Curl"),
                common = setOf("Dumbbell Bench Press", "cable Crossover", "Pull-up")
            )
        )
    }

    @Test
    fun `results keep the group order`() {
        assertEquals(
            listOf("Dumbbell Bench Press", "Arnold Press"),
            search("press", common = setOf("Dumbbell Bench Press"))
        )
    }

    @Test
    fun `an exercise you created counts as yours`() {
        val list = all + exercise("Zed Press", isCustom = true)

        assertEquals(
            listOf("Zed Press", "Arnold Press", "Dumbbell Bench Press"),
            search("press", list = list)
        )
    }

    @Test
    fun `no match gives an empty list`() {
        assertEquals(emptyList<String>(), search("squat"))
    }
}
