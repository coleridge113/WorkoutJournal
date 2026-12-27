package com.luna.workoutjournal.data

import com.luna.workoutjournal.data.db.AppDatabase
import com.luna.workoutjournal.data.db.SettingsEntity
import com.luna.workoutjournal.domain.REST_SECONDS
import com.luna.workoutjournal.domain.WeightUnit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * What can be chosen in Settings. The body weight is only read here: it is saved by
 * [WorkoutRepository.setBodyWeight], which counts it for the unfinished workout too.
 */
data class AppSettings(
    val unit: WeightUnit,
    val defaultRestSeconds: Int,
    val bodyWeightGrams: Long?
)

interface SettingsRepository {
    /** The defaults until something is saved. */
    val settings: Flow<AppSettings>

    suspend fun setUnit(unit: WeightUnit)

    /** Within [REST_SECONDS]. */
    suspend fun setDefaultRest(seconds: Int)
}

class RoomSettingsRepository(database: AppDatabase) : SettingsRepository {
    private val dao = database.settingsDao()

    override val settings: Flow<AppSettings>
        get() =
            dao.row()
                .map {
                    val row = it ?: SettingsEntity()
                    AppSettings(row.unit, row.defaultRestSeconds, row.bodyWeightGrams)
                }
                // The row also holds things that aren't shown here.
                .distinctUntilChanged()

    override suspend fun setUnit(unit: WeightUnit) {
        dao.updateUnit(unit)
    }

    override suspend fun setDefaultRest(seconds: Int) {
        require(seconds in REST_SECONDS) {
            "A rest is ${REST_SECONDS.first} to ${REST_SECONDS.last} seconds"
        }
        dao.updateDefaultRest(seconds)
    }
}
