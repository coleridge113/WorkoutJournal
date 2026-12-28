@file:Suppress("ktlint:standard:filename")

package com.luna.workoutjournal.domain

import java.util.Locale

data class Exercise(
    val id: String,
    val name: String,
    val muscle: String,
    /** Null means unknown. */
    val sharePercent: Int?,
    val isCustom: Boolean
)

private val whitespace = Regex("\\s+")
private val ignored = Regex("[\\s-]")

private fun String.forMatching() = lowercase(Locale.ROOT).replace(ignored, "")

/**
 * [yours] first, then [common], then the rest, each A to Z. An exercise you
 * created is always yours. Every word of [query] must be in the name, and the
 * muscle one of [muscles], unless that is empty.
 */
fun searchExercises(
    all: List<Exercise>,
    query: String,
    muscles: Set<String>,
    yours: Set<String>,
    common: Set<String>
): List<Exercise> {
    val words = query.split(whitespace).map { it.forMatching() }.filter { it.isNotEmpty() }

    fun group(exercise: Exercise) = when {
        exercise.isCustom || exercise.id in yours -> 0
        exercise.id in common -> 1
        else -> 2
    }

    return all
        .filter { muscles.isEmpty() || it.muscle in muscles }
        .filter { exercise ->
            val name = exercise.name.forMatching()
            words.all { it in name }
        }
        .sortedWith(
            compareBy<Exercise> { group(it) }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }
        )
}
