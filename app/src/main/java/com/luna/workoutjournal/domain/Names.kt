@file:Suppress("ktlint:standard:filename")

package com.luna.workoutjournal.domain

import java.util.Locale

/** What a typed playlist or exercise name is worth. */
sealed interface NameCheck {
    data class Ok(val name: String) : NameCheck

    data object Blank : NameCheck

    data object TooLong : NameCheck

    data class Taken(val existing: String) : NameCheck
}

internal const val NAME_MAX_LENGTH = 40

/** When renaming, leave the thing's own name out of [taken]. */
fun checkName(typed: String, taken: List<String>): NameCheck {
    val name = typed.trim()
    if (name.isEmpty()) return NameCheck.Blank
    if (name.length > NAME_MAX_LENGTH) return NameCheck.TooLong

    val wanted = name.lowercase(Locale.ROOT)
    val existing = taken.firstOrNull { it.lowercase(Locale.ROOT) == wanted }
    return if (existing == null) NameCheck.Ok(name) else NameCheck.Taken(existing)
}
