package com.luna.workoutjournal.domain

/** The most characters a note can have, as [cleanNote] leaves it. */
const val EXERCISE_NOTE_LENGTH = 200
const val WORKOUT_NOTE_LENGTH = 500

/** A note as it is saved: without spaces at the ends, and null if nothing is left. */
fun cleanNote(typed: String): String? = typed.trim().ifEmpty { null }
