package com.luna.workoutjournal.domain

/**
 * The unit weights are shown and typed in. Saved weights are always grams.
 * Saved by name, so renaming one needs a database migration.
 */
enum class WeightUnit {
    KG,
    LBS
}
