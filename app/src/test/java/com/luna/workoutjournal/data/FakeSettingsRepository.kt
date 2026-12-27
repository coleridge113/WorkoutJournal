package com.luna.workoutjournal.data

import com.luna.workoutjournal.domain.REST_SECONDS
import com.luna.workoutjournal.domain.WeightUnit
import kotlinx.coroutines.flow.MutableSharedFlow

/** The flow emits nothing until given a value, like a database still loading. */
class FakeSettingsRepository : SettingsRepository {
    override val settings = MutableSharedFlow<AppSettings>(replay = 1)

    override suspend fun setUnit(unit: WeightUnit) = change { it.copy(unit = unit) }

    override suspend fun setDefaultRest(seconds: Int) {
        require(seconds in REST_SECONDS)
        change { it.copy(defaultRestSeconds = seconds) }
    }

    private suspend fun change(changed: (AppSettings) -> AppSettings) {
        settings.emit(changed(settings.replayCache.single()))
    }
}
