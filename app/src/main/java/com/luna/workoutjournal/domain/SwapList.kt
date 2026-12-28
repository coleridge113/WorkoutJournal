package com.luna.workoutjournal.domain

/** A movement an exercise's name can have, to offer others like the one swapped out. */
enum class Movement(words: String) {
    Row("rows?"),
    Press("press(es)?"),
    Curl("curls?"),
    Raise("raises?"),
    Pulldown("pull-?downs?"),
    Fly("fly|flye|flyes|flies");

    private val word = Regex("\\b($words)\\b", RegexOption.IGNORE_CASE)

    fun isIn(name: String): Boolean = word.containsMatchIn(name)
}

fun movementOf(name: String): Movement? = Movement.entries.firstOrNull { it.isIn(name) }

/** The picker's list in its three parts, each in the order of [searchExercises]. */
data class SwapList(
    /** The chosen muscles' exercises with the movement. */
    val same: List<Exercise>,
    /** Those with the movement filed under a muscle that isn't chosen. */
    val others: List<Exercise>,
    /** The chosen muscles' other exercises. */
    val rest: List<Exercise>
)

fun swapList(
    all: List<Exercise>,
    query: String,
    muscles: Set<String>,
    yours: Set<String>,
    common: Set<String>,
    movement: Movement?
): SwapList {
    fun moves(exercise: Exercise) = movement?.isIn(exercise.name) == true

    val (same, rest) = searchExercises(all, query, muscles, yours, common).partition(::moves)
    // With no muscle chosen, every muscle is already in [same].
    val others = if (muscles.isEmpty()) {
        emptyList()
    } else {
        searchExercises(all, query, emptySet(), yours, common)
            .filter { it.muscle !in muscles && moves(it) }
    }
    return SwapList(same, others, rest)
}
