package com.luna.workoutjournal.ui.playlists

import com.luna.workoutjournal.domain.Plan
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.w3c.dom.Element

class PlanTextTest {
    private val document = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        .parse(File("src/main/res/values/strings.xml"))

    private fun elements(tag: String) = document.getElementsByTagName(tag).let { list ->
        (0 until list.length).map { list.item(it) as Element }
    }

    private fun string(name: String) =
        elements("string").first { it.getAttribute("name") == name }.textContent

    private fun plural(name: String, count: Int): String {
        val items = elements("plurals").first { it.getAttribute("name") == name }
            .getElementsByTagName("item")
        val wanted = if (count == 1) "one" else "other"
        return (0 until items.length).map { items.item(it) as Element }
            .first { it.getAttribute("quantity") == wanted }
            .textContent
    }

    /** The wording the app ships. */
    private val words = object : PlanWords {
        override fun sets(sets: Int) = plural("plan_sets", sets).format(sets)

        override fun setsOfReps(sets: Int, reps: Int) =
            plural("plan_sets_of_reps", sets).format(sets, reps)

        override fun weight(plan: String, kg: String) = string("plan_weight").format(plan, kg)

        override fun bodyWeight(plan: String) = string("plan_body_weight").format(plan)

        override fun bodyWeightAdded(plan: String, kg: String) =
            string("plan_body_weight_added").format(plan, kg)
    }

    private fun text(plan: Plan, share: Int? = 0) = planText(plan, share, words)

    @Test
    fun `sets and reps with a blank weight`() {
        assertEquals("3 sets of 10", text(Plan()))
        assertEquals("3 sets of 10", text(Plan(), share = null))
    }

    @Test
    fun `with a weight`() {
        assertEquals("3 sets of 10, 60 kg", text(Plan(weightGrams = 60_000)))
        assertEquals("3 sets of 10, 62.5 kg", text(Plan(weightGrams = 62_500)))
        assertEquals("3 sets of 10, 1000 kg", text(Plan(weightGrams = 1_000_000)))
        assertEquals("3 sets of 10, 0 kg", text(Plan(weightGrams = 0)))
    }

    @Test
    fun `body weight`() {
        assertEquals("3 sets of 8, body weight", text(Plan(reps = 8), share = 100))
        assertEquals("3 sets of 8, body weight", text(Plan(reps = 8, weightGrams = 0), share = 65))
        assertEquals(
            "3 sets of 8, body weight + 10 kg",
            text(Plan(reps = 8, weightGrams = 10_000), share = 100)
        )
    }

    @Test
    fun `one set`() {
        assertEquals("1 set of 10", text(Plan(sets = 1)))
    }

    @Test
    fun `no planned reps`() {
        assertEquals("3 sets", text(Plan(reps = null)))
    }

    @Test
    fun `typed sets and reps go to the nearest limit`() {
        val plan = Plan()

        assertEquals(1, typedPlan(plan, PlanField.Sets, "0").sets)
        assertEquals(20, typedPlan(plan, PlanField.Sets, "21").sets)
        assertEquals(20, typedPlan(plan, PlanField.Sets, "99999999999999999999").sets)
        assertEquals(7, typedPlan(plan, PlanField.Sets, " 7 ").sets)
        assertEquals(1, typedPlan(plan, PlanField.Reps, "0").reps)
        assertEquals(100, typedPlan(plan, PlanField.Reps, "101").reps)
    }

    @Test
    fun `empty or unreadable sets and reps keep the old value`() {
        val plan = Plan(sets = 4, reps = 12)

        assertEquals(plan, typedPlan(plan, PlanField.Sets, ""))
        assertEquals(plan, typedPlan(plan, PlanField.Reps, "  "))
        assertEquals(plan, typedPlan(plan, PlanField.Reps, "-3"))
    }

    @Test
    fun `typed weights`() {
        val plan = Plan(weightGrams = 20_000)

        assertEquals(62_500L, typedPlan(plan, PlanField.Weight, "62,5").weightGrams)
        assertEquals(0L, typedPlan(plan, PlanField.Weight, "0").weightGrams)
        assertEquals(1_000_000L, typedPlan(plan, PlanField.Weight, "1001").weightGrams)
        assertNull(typedPlan(plan, PlanField.Weight, "").weightGrams)
        assertEquals(plan, typedPlan(plan, PlanField.Weight, "abc"))
    }

    @Test
    fun `a typed share is 0 to 100`() {
        assertEquals(0, parseShare("0"))
        assertEquals(100, parseShare(" 100 "))
        assertNull(parseShare("101"))
        assertNull(parseShare("-1"))
        assertNull(parseShare(""))
    }
}
