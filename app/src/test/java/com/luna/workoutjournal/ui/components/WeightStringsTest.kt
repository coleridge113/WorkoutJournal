package com.luna.workoutjournal.ui.components

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Test
import org.w3c.dom.Element

/** Reads the app's files, so a weight can't be left saying kg to someone who chose lbs. */
class WeightStringsTest {
    private val strings: Map<String, String> =
        DocumentBuilderFactory.newInstance()
            .newDocumentBuilder()
            .parse(File("src/main/res/values/strings.xml"))
            .documentElement
            .let { root ->
                // A plural's items each count, under the plural's name.
                listOf("string", "plurals").flatMap { tag ->
                    val found = root.getElementsByTagName(tag)
                    (0 until found.length).map { found.item(it) as Element }
                }.associate { it.getAttribute("name") to it.textContent.trim() }
            }

    private val kg = Regex("""\bkg\b""", RegexOption.IGNORE_CASE)
    private val kgName = Regex("""(^|_)kg$""")

    @Test
    fun `every string saying kg has a pound twin`() {
        strings.filterValues { kg.containsMatchIn(it) }.forEach { (name, text) ->
            assertEquals("$name should end in kg", true, kgName.containsMatchIn(name))
            val twin = strings[name.removeSuffix("kg") + "lb"]
            var wanted: String? = text.replace("kg", "lb")
            var found = twin
            // The range is the one string whose numbers change with the unit.
            if (name == "body_weight_range_kg") {
                wanted = wanted?.replace(Regex("""\d+"""), "#")
                found = found?.replace(Regex("""\d+"""), "#")
            }
            assertEquals("the twin of $name", wanted, found)
        }
    }

    @Test
    fun `only WeightText picks a kg string, and no source writes kg itself`() {
        val comments = Regex("""/\*[\s\S]*?\*/|//.*""")
        val picked = Regex("""R\.string\.(\w+_)?kg\b""")
        val literal = Regex(""""[^"\n]*"""")
        // The repository's error message is for a programmer, not a screen.
        val allowed = setOf("\"A body weight is 20 to 300 kg\"")

        val found =
            File("src/main/java").walk()
                .filter { it.extension == "kt" && it.name != "WeightText.kt" }
                .flatMap { file ->
                    val code = file.readText().replace(comments, "")
                    val written = literal.findAll(code).map { it.value }
                        .filter { kg.containsMatchIn(it) && it !in allowed }
                    (picked.findAll(code).map { it.value } + written)
                        .map { "${file.name}: $it" }
                }
                .toList()

        assertEquals(emptyList<String>(), found)
    }
}
