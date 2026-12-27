package com.luna.workoutjournal.domain

/** The rest of an exercise that has none of its own. */
const val DEFAULT_REST_SECONDS = 90

/** 0 is off. */
val REST_SECONDS = 0..600
private const val REST_STEP_SECONDS = 15

/** Seconds to rest after a set; 0 is off. */
fun restLength(exerciseRest: Int?, defaultRest: Int): Int = exerciseRest ?: defaultRest

fun longerRest(seconds: Int): Int = (seconds + REST_STEP_SECONDS).coerceIn(REST_SECONDS)

fun shorterRest(seconds: Int): Int = (seconds - REST_STEP_SECONDS).coerceIn(REST_SECONDS)
