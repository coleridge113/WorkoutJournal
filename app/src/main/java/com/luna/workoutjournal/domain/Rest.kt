package com.luna.workoutjournal.domain

/** The rest of an exercise that has none of its own. */
const val DEFAULT_REST_SECONDS = 90

/** Seconds to rest after a set; 0 is off. */
fun restLength(exerciseRest: Int?, defaultRest: Int): Int = exerciseRest ?: defaultRest
