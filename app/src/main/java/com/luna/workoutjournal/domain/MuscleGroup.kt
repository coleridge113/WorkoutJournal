package com.luna.workoutjournal.domain

/** Every muscle an exercise can have, in the groups and order they are chosen from. */
enum class MuscleGroup(val muscles: List<String>) {
    Arms(listOf("triceps", "biceps", "forearms")),
    ChestShoulders(listOf("chest", "shoulders")),
    BackNeck(listOf("lats", "middle back", "lower back", "traps", "neck")),
    Core(listOf("abdominals")),
    Legs(listOf("quadriceps", "hamstrings", "glutes", "calves", "adductors", "abductors"))
}
