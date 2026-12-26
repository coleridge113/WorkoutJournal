package com.luna.workoutjournal.data

import com.luna.workoutjournal.domain.NameCheck
import com.luna.workoutjournal.domain.Plan
import com.luna.workoutjournal.domain.checkName
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.emptyFlow

/** Emits nothing until [show] or a change, like a database still loading. */
class FakePlaylistRepository : PlaylistRepository {
    private val saved = MutableSharedFlow<List<PlaylistSummary>>(replay = 1)
    private var current = emptyList<PlaylistSummary>()

    override val playlists: Flow<List<PlaylistSummary>> = saved
    override val rotation = MutableSharedFlow<List<RotationEntry>>(replay = 1)

    /** Every name passed to [create] and every answer passed to [createStarters]. */
    val creates = mutableListOf<String>()
    val starters = mutableListOf<Boolean>()

    var failing = false

    /** Set to hold saves until it is completed. */
    var gate: CompletableDeferred<Unit>? = null

    fun show(vararg names: String) {
        current = names.map { PlaylistSummary("id of $it", it, 0, inRotation = true) }
        saved.tryEmit(current)
        rotation.tryEmit(
            names.mapIndexed { index, name -> RotationEntry("item $index", name, index == 0) }
        )
    }

    override fun playlist(id: String): Flow<PlaylistDetail?> = emptyFlow()

    override suspend fun create(name: String): CreateResult {
        creates += name
        save()
        val check = checkName(name, current.map { it.name })
        if (check !is NameCheck.Ok) return CreateResult.Refused(check)
        show(*(current.map { it.name } + check.name).toTypedArray())
        return CreateResult.Created("id of ${check.name}")
    }

    override suspend fun createStarters(filled: Boolean): Boolean {
        starters += filled
        save()
        if (current.isNotEmpty()) return false
        show("Push day", "Pull day", "Leg day")
        return true
    }

    override suspend fun delete(id: String) {
        show(*current.filter { it.id != id }.map { it.name }.toTypedArray())
    }

    override suspend fun rename(id: String, name: String): NameCheck = error("Not faked")

    override suspend fun move(playlistId: String, exerciseId: String, up: Boolean): Unit =
        error("Not faked")

    override suspend fun savePlan(playlistId: String, exerciseId: String, plan: Plan): Unit =
        error("Not faked")

    override suspend fun removeExercise(playlistId: String, exerciseId: String): Unit =
        error("Not faked")

    private suspend fun save() {
        gate?.await()
        if (failing) throw IllegalStateException("The disk is full")
    }
}
