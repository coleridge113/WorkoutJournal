package com.luna.workoutjournal.domain

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class NamesTest {
    @Test
    fun `spaces around a name are dropped`() {
        assertEquals(NameCheck.Ok("Push day"), checkName("  Push day \n", emptyList()))
    }

    @Test
    fun `a name of nothing or only spaces is blank`() {
        assertEquals(NameCheck.Blank, checkName("", emptyList()))
        assertEquals(NameCheck.Blank, checkName("   ", emptyList()))
    }

    @Test
    fun `40 characters fit and 41 do not`() {
        assertEquals(NameCheck.Ok("a".repeat(40)), checkName("a".repeat(40), emptyList()))
        assertEquals(NameCheck.TooLong, checkName("a".repeat(41), emptyList()))
    }

    @Test
    fun `the limit counts the trimmed name`() {
        assertEquals(NameCheck.Ok("a".repeat(40)), checkName(" ${"a".repeat(40)} ", emptyList()))
    }

    @Test
    fun `the same name in other capitals is taken`() {
        assertEquals(
            NameCheck.Taken("Push day"),
            checkName(" pUSH DAY ", listOf("Pull day", "Push day"))
        )
    }

    @Test
    fun `renaming to its own name in other capitals is allowed`() {
        val others = listOf("Push day", "Pull day") - "Push day"

        assertEquals(NameCheck.Ok("PUSH DAY"), checkName("PUSH DAY", others))
    }

    @Test
    fun `capitals are compared the same in every language`() {
        val before = Locale.getDefault()
        Locale.setDefault(Locale.forLanguageTag("tr"))
        try {
            assertEquals(NameCheck.Taken("Incline"), checkName("INCLINE", listOf("Incline")))
        } finally {
            Locale.setDefault(before)
        }
    }
}
