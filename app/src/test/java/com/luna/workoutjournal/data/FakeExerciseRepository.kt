package com.luna.workoutjournal.data

import com.luna.workoutjournal.domain.Exercise
import com.luna.workoutjournal.domain.NameCheck
import com.luna.workoutjournal.domain.checkName
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow

/** Emits no exercises until [show], like a database still loading. */
class FakeExerciseRepository : ExerciseRepository {
    private val saved = MutableSharedFlow<List<Exercise>>(replay = 1)
    private var current = emptyList<Exercise>()

    override val exercises: Flow<List<Exercise>> = saved
    override val usedIds = MutableStateFlow(emptySet<String>())

    val shares = mutableListOf<Pair<String, Int>>()

    /** Every call to [addToPlaylist] and [createOwn]. */
    val adds = mutableListOf<Pair<List<String>, Map<String, Int>>>()
    val creates = mutableListOf<Exercise>()

    var loads = 0

    /** What [loadBuiltIn] saves. */
    var builtIn = emptyList<Exercise>()

    var failing = false

    /** Set to hold saves until it is completed. */
    var gate: CompletableDeferred<Unit>? = null

    fun show(vararg exercises: Exercise) {
        current = exercises.toList()
        saved.tryEmit(current)
    }

    override suspend fun setShare(exerciseId: String, percent: Int) {
        save()
        shares += exerciseId to percent
    }

    override suspend fun loadBuiltIn() {
        loads++
        save()
        show(*builtIn.toTypedArray())
    }

    override suspend fun addToPlaylist(
        playlistId: String,
        exerciseIds: List<String>,
        shares: Map<String, Int>
    ): Boolean {
        adds += exerciseIds.toList() to shares.toMap()
        save()
        return true
    }

    override suspend fun createOwn(name: String, muscle: String, sharePercent: Int): CreateResult {
        save()
        val check = checkName(name, current.map { it.name })
        if (check !is NameCheck.Ok) return CreateResult.Refused(check)
        val id = "id of ${check.name}"
        val exercise = Exercise(id, check.name, muscle, sharePercent, isCustom = true)
        creates += exercise
        show(*(current + exercise).toTypedArray())
        return CreateResult.Created(id)
    }

    private suspend fun save() {
        gate?.await()
        check(!failing) { "The disk is full" }
    }
}
