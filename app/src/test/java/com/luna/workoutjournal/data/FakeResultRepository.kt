package com.luna.workoutjournal.data

import com.luna.workoutjournal.domain.DayWorkout
import com.luna.workoutjournal.domain.DraftExercise
import com.luna.workoutjournal.domain.DraftSet
import com.luna.workoutjournal.domain.FillIn
import com.luna.workoutjournal.domain.FinishedWorkout
import com.luna.workoutjournal.domain.LiftHistory
import com.luna.workoutjournal.domain.LiftTrend
import com.luna.workoutjournal.domain.MuscleSets
import com.luna.workoutjournal.domain.Plan
import com.luna.workoutjournal.domain.PlaylistRecord
import com.luna.workoutjournal.domain.PlaylistWorkout
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

/** The flows emit nothing until given a value, like a database still loading. */
class FakeResultRepository : ResultRepository {
    /** What [result] gives, whatever the id. */
    var finished: FinishedWorkout? = null

    var failing = false

    val monthWorkouts = MutableSharedFlow<List<DayWorkout>>(replay = 1)

    /** Months that answer apart from [monthWorkouts]. */
    val otherMonths = mutableMapOf<YearMonth, MutableSharedFlow<List<DayWorkout>>>()

    /** Set to have [month] fail instead. */
    var monthFailing = false

    /** The months asked for. */
    val months = mutableListOf<YearMonth>()

    val recordsByPlaylist = MutableSharedFlow<Map<String, PlaylistRecord>>(replay = 1)

    /** Set to have [records] fail instead. */
    var recordsFailing = false

    val historyWorkouts = MutableSharedFlow<List<PlaylistWorkout>>(replay = 1)

    /** Set to have [history] fail instead. */
    var historyFailing = false

    val liftTrends = MutableSharedFlow<List<LiftTrend>>(replay = 1)

    /** Set to have [lifts] fail instead. */
    var liftsFailing = false

    /** What [lift] gives, whatever the exercise. */
    val liftHistory = MutableSharedFlow<LiftHistory?>(replay = 1)

    /** Set to have [lift] fail instead. */
    var liftFailing = false

    override fun lift(exerciseId: String): Flow<LiftHistory?> =
        if (liftFailing) flow { fail() } else liftHistory

    val muscleCounts = MutableSharedFlow<MuscleSets>(replay = 1)

    /** Set to have [muscleSets] fail instead. */
    var musclesFailing = false

    /** The first days [muscleSets] was asked from. */
    val muscleDates = mutableListOf<LocalDate>()

    override fun muscleSets(first: LocalDate): Flow<MuscleSets> {
        muscleDates += first
        return if (musclesFailing) flow { fail() } else muscleCounts
    }

    /** What [fillIn] gives, whatever is asked. */
    var filledIn: FillIn? = null

    /** What [lastSets] gives each exercise asked for, else three blank sets of 10. */
    val lastDone = mutableMapOf<String, DraftExercise>()

    /** The dates [fillIn] and [lastSets] were asked about. */
    val datesAsked = mutableListOf<LocalDate>()

    override suspend fun fillIn(playlistId: String, date: LocalDate, workoutId: String): FillIn? {
        if (failing) fail()
        datesAsked += date
        return filledIn
    }

    override suspend fun lastSets(
        exerciseIds: List<String>,
        before: LocalDate
    ): List<DraftExercise> {
        if (failing) fail()
        datesAsked += before
        return exerciseIds.map { id ->
            lastDone[id]
                ?: DraftExercise(id, id, 0, Plan(), List(3) { DraftSet(null, 10) })
        }
    }

    override val firstDate = MutableSharedFlow<LocalDate?>(replay = 1)

    override val history
        get() = if (historyFailing) flow { fail() } else historyWorkouts

    override val lifts
        get() = if (liftsFailing) flow { fail() } else liftTrends

    override val records
        get() = if (recordsFailing) flow { fail() } else recordsByPlaylist

    override fun record(playlistId: String) = records.map { it[playlistId] }

    override suspend fun result(workoutId: String): FinishedWorkout? {
        if (failing) fail()
        return finished
    }

    override fun month(month: YearMonth): Flow<List<DayWorkout>> {
        months += month
        if (monthFailing) return flow { fail() }
        return otherMonths[month] ?: monthWorkouts
    }

    private fun fail(): Nothing = throw IllegalStateException("The disk is full")
}
