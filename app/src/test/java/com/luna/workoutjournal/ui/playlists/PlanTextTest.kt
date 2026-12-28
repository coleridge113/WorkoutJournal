package com.luna.workoutjournal.ui.playlists

import com.luna.workoutjournal.domain.Plan
import com.luna.workoutjournal.domain.WeightUnit
import com.luna.workoutjournal.domain.WeightUnit.KG
import com.luna.workoutjournal.domain.WeightUnit.LBS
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

        override fun amount(number: String, unit: WeightUnit) =
            string(if (unit == KG) "amount_kg" else "amount_lb").format(number)
    }

    private fun text(plan: Plan, share: Int? = 0, unit: WeightUnit = KG) =
        planText(plan, share, unit, words)

    @Test
    fun `in pounds`() {
        assertEquals("3 sets of 10, 137.8 lb", text(Plan(weightGrams = 62_500), unit = LBS))
        assertEquals(
            "3 sets of 10, body weight + 22 lb",
            text(Plan(weightGrams = 10_000), share = 100, unit = LBS)
        )
    }

    @Test
    fun `kilograms show at most two decimals`() {
        assertEquals("3 sets of 10, 63.5 kg", text(Plan(weightGrams = 63_503)))
    }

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

        assertEquals(1, typedPlan(plan, PlanField.Sets, "0", KG).sets)
        assertEquals(20, typedPlan(plan, PlanField.Sets, "21", KG).sets)
        assertEquals(20, typedPlan(plan, PlanField.Sets, "99999999999999999999", KG).sets)
        assertEquals(7, typedPlan(plan, PlanField.Sets, " 7 ", KG).sets)
        assertEquals(1, typedPlan(plan, PlanField.Reps, "0", KG).reps)
        assertEquals(100, typedPlan(plan, PlanField.Reps, "101", KG).reps)
    }

    @Test
    fun `empty or unreadable sets and reps keep the old value`() {
        val plan = Plan(sets = 4, reps = 12)

        assertEquals(plan, typedPlan(plan, PlanField.Sets, "", KG))
        assertEquals(plan, typedPlan(plan, PlanField.Reps, "  ", KG))
        assertEquals(plan, typedPlan(plan, PlanField.Reps, "-3", KG))
    }

    @Test
    fun `typed weights`() {
        val plan = Plan(weightGrams = 20_000)

        assertEquals(62_500L, typedPlan(plan, PlanField.Weight, "62,5", KG).weightGrams)
        assertEquals(0L, typedPlan(plan, PlanField.Weight, "0", KG).weightGrams)
        assertEquals(1_000_000L, typedPlan(plan, PlanField.Weight, "1001", KG).weightGrams)
        assertNull(typedPlan(plan, PlanField.Weight, "", KG).weightGrams)
        assertEquals(plan, typedPlan(plan, PlanField.Weight, "abc", KG))
    }

    @Test
    fun `a typed share is 0 to 100`() {
        assertEquals(0, parseShare("0"))
        assertEquals(100, parseShare(" 100 "))
        assertNull(parseShare("101"))
        assertNull(parseShare("-1"))
        assertNull(parseShare(""))
    }

    @Test
    fun `typed pounds are kept in grams, and what is shown changes nothing`() {
        val plan = Plan()
        val planned = plan.withWeight(62_500)

        assertEquals(planned, typedPlan(planned, PlanField.Weight, "137.8", LBS))
        assertEquals(63_503L, typedPlan(planned, PlanField.Weight, "140", LBS).weightGrams)
        assertEquals(62_505L, typedPlan(plan, PlanField.Weight, "137.8", LBS).weightGrams)
    }

    @Test
    fun `sets and reps are typed without a unit`() {
        val plan = Plan(sets = 3, reps = 8)

        assertEquals(plan.withSets(4), typedPlan(plan, PlanField.Sets, "4", unit = null))
        assertEquals(plan.withReps(12), typedPlan(plan, PlanField.Reps, "12", unit = null))
    }
}
