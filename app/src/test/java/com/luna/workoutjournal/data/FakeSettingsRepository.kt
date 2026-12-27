package com.luna.workoutjournal.data

import com.luna.workoutjournal.domain.REST_SECONDS
import com.luna.workoutjournal.domain.WeightUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flow

/** [saved] has nothing until given a value, like a database still loading. */
class FakeSettingsRepository : SettingsRepository {
    val saved = MutableSharedFlow<AppSettings>(replay = 1)

    /** Set to have [settings] fail instead. */
    var readFailing = false

    /** Set to have the writes fail. */
    var failing = false

    /** Set to hold the writes until it is completed. */
    var gate: CompletableDeferred<Unit>? = null

    /** Every write that went through, as its name and argument. */
    val writes = mutableListOf<String>()

    override val settings: Flow<AppSettings>
        get() = if (readFailing) flow { fail() } else saved

    override suspend fun setUnit(unit: WeightUnit) = write("setUnit $unit") { it.copy(unit = unit) }

    override suspend fun setDefaultRest(seconds: Int) {
        require(seconds in REST_SECONDS)
        write("setDefaultRest $seconds") { it.copy(defaultRestSeconds = seconds) }
    }

    private suspend fun write(name: String, changed: (AppSettings) -> AppSettings) {
        gate?.await()
        if (failing) fail()
        writes += name
        saved.emit(changed(saved.replayCache.single()))
    }

    private fun fail(): Nothing = throw IllegalStateException("The disk is full")
}
