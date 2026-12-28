package com.luna.workoutjournal.ui.components

/** A muscle's name as the list has it, with a capital. */
fun muscleLabel(muscle: String): String = muscle.replaceFirstChar { it.uppercase() }
