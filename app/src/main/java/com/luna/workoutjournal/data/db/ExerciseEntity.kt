package com.luna.workoutjournal.data.db

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.PrimaryKey
import com.luna.workoutjournal.domain.WeightUnit

@Entity(tableName = "exercise")
data class ExerciseEntity(
    @PrimaryKey val id: String,
    val name: String,
    val muscle: String,
    val equipment: String,
    /** Null means unknown: a set can't be logged until it's filled in. */
    val bodyWeightSharePercent: Int?,
    val isCustom: Boolean = false,
    val hiddenAt: Long? = null,
    /** A reminder that stays until changed, the same in every playlist. */
    val note: String? = null,
    /** The unit its weights are shown and typed in; null is the app's. */
    val weightUnit: WeightUnit? = null,
    /** Whether the weight is typed as the plates on one side. */
    @ColumnInfo(defaultValue = "0") val perSide: Boolean = false,
    /** The bar under them; null is never picked, and 0 is no bar. */
    val barGrams: Long? = null
)
