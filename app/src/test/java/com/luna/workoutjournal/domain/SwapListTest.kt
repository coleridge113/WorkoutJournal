package com.luna.workoutjournal.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SwapListTest {
    private fun exercise(name: String, muscle: String) =
        Exercise(name, name, muscle, 0, isCustom = false)

    private val all = listOf(
        exercise("Face Pull", "middle back"),
        exercise("Bent Over Barbell Row", "middle back"),
        exercise("Lat Pulldown", "lats"),
        exercise("Cable Rows", "lats"),
        exercise("Barbell Curl", "biceps")
    )

    private fun list(query: String = "", muscles: Set<String>, movement: Movement?) =
        swapList(all, query, muscles, emptySet(), emptySet(), movement)

    private val List<Exercise>.names get() = map { it.name }

    @Test
    fun `a movement is a whole word of the name, plural or not`() {
        assertEquals(Movement.Row, movementOf("Seated Cable Rows"))
        assertEquals(Movement.Press, movementOf("Lying Triceps Press"))
        assertEquals(Movement.Fly, movementOf("Incline Cable Flye"))
        assertEquals(Movement.Fly, movementOf("Dumbbell Flyes"))
        assertEquals(Movement.Pulldown, movementOf("Wide-Grip Lat Pulldown"))
        assertEquals(Movement.Pulldown, movementOf("Cable Pull Down"))
        assertEquals(Movement.Pulldown, movementOf("Straight-Arm Pull-Downs"))
        assertNull(movementOf("Arrow Squat"))
        assertNull(movementOf("Face Pull"))
    }

    @Test
    fun `the same movement comes first, then from other muscles, then the rest`() {
        val list = list(muscles = setOf("middle back"), movement = Movement.Row)

        assertEquals(listOf("Bent Over Barbell Row"), list.same.names)
        assertEquals(listOf("Cable Rows"), list.others.names)
        assertEquals(listOf("Face Pull"), list.rest.names)
    }

    @Test
    fun `only muscles of the same group are offered as others`() {
        val list =
            swapList(
                all + exercise("Upright Row", "shoulders"),
                "",
                setOf("middle back"),
                emptySet(),
                emptySet(),
                Movement.Row
            )

        assertEquals(listOf("Cable Rows"), list.others.names)
    }

    @Test
    fun `the search narrows every part`() {
        val list = list("cable", setOf("middle back"), Movement.Row)

        assertEquals(emptyList<String>(), list.same.names)
        assertEquals(listOf("Cable Rows"), list.others.names)
        assertEquals(emptyList<String>(), list.rest.names)
    }

    @Test
    fun `with no muscle chosen nothing is another muscle's`() {
        val list = list(muscles = emptySet(), movement = Movement.Row)

        assertEquals(listOf("Bent Over Barbell Row", "Cable Rows"), list.same.names)
        assertEquals(emptyList<String>(), list.others.names)
        assertEquals(3, list.rest.size)
    }

    @Test
    fun `with no movement the list is as searched`() {
        val list = list(muscles = setOf("lats"), movement = null)

        assertEquals(emptyList<String>(), list.same.names)
        assertEquals(emptyList<String>(), list.others.names)
        assertEquals(listOf("Cable Rows", "Lat Pulldown"), list.rest.names)
    }
}
