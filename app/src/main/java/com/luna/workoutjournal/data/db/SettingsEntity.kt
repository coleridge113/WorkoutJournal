package com.luna.workoutjournal.data.db

import androidx.room3.Entity
import androidx.room3.PrimaryKey
import com.luna.workoutjournal.domain.DEFAULT_REST_SECONDS
import com.luna.workoutjournal.domain.WeightUnit

/** The only row of the `settings` table has this id. */
const val SETTINGS_ID = "00000000-0000-0000-0000-000000000001"

@Entity(tableName = "settings")
data class SettingsEntity(
    @PrimaryKey val id: String = SETTINGS_ID,
    val bodyWeightGrams: Long? = null,
    val defaultRestSeconds: Int = DEFAULT_REST_SECONDS,
    val unit: WeightUnit = WeightUnit.KG,
    val nextRotationItemId: String? = null,
    /** The version of the bundled exercise list last loaded. */
    val exerciseListVersion: Int? = null
)
