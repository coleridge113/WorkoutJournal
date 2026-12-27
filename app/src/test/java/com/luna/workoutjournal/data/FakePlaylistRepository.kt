package com.luna.workoutjournal.data

import com.luna.workoutjournal.domain.DEFAULT_REST_SECONDS
import com.luna.workoutjournal.domain.NameCheck
import com.luna.workoutjournal.domain.Plan
import com.luna.workoutjournal.domain.PlaylistSummary
import com.luna.workoutjournal.domain.RotationEntry
import com.luna.workoutjournal.domain.checkName
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow

/** Emits nothing until [show] or a change, like a database still loading. */
class FakePlaylistRepository : PlaylistRepository {
    private val saved = MutableSharedFlow<List<PlaylistSummary>>(replay = 1)
    private var current = emptyList<PlaylistSummary>()

    /** Set to have [playlists] fail instead. */
    var failingToRead = false

    override val playlists: Flow<List<PlaylistSummary>>
        get() =
            if (failingToRead) flow { throw IllegalStateException("The disk is full") } else saved
    override val defaultRestSeconds = MutableStateFlow(DEFAULT_REST_SECONDS)
    override val rotation = MutableSharedFlow<List<RotationEntry>>(replay = 1)

    /** Every name passed to [create] and every answer passed to [createStarters]. */
    val creates = mutableListOf<String>()
    val starters = mutableListOf<Boolean>()

    /** Every call to [addExercises]. */
    val adds = mutableListOf<Pair<List<String>, Map<String, Int>>>()

    var failing = false

    /** Set to false to save without the page hearing of it yet. */
    var publishing = true

    /** Set to hold saves until it is completed. */
    var gate: CompletableDeferred<Unit>? = null

    fun show(vararg names: String) {
        current = names.map { PlaylistSummary("id of $it", it, 0, inRotation = true) }
        saved.tryEmit(current)
        rotation.tryEmit(
            names.mapIndexed { index, name ->
                RotationEntry("item $index", name, index == 0, "id of $name", 0)
            }
        )
    }

    private val details = MutableSharedFlow<PlaylistDetail?>(replay = 1)
    private var detail: PlaylistDetail? = null

    /** Every plan passed to [savePlan], order and removal. */
    val plans = mutableListOf<Plan>()
    val orders = mutableListOf<List<String>>()
    val removals = mutableListOf<String>()

    /** Sets what every [playlist] shows; null is a deleted one. */
    fun showPage(playlist: PlaylistDetail?) {
        detail = playlist
        details.tryEmit(playlist)
    }

    override fun playlist(id: String): Flow<PlaylistDetail?> = details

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

    /** Set to refuse deletes, as for an unfinished workout with sets. */
    var workoutOpen = false

    override suspend fun delete(id: String): Boolean {
        save()
        if (workoutOpen) return false
        showPage(null)
        show(*current.filter { it.id != id }.map { it.name }.toTypedArray())
        return true
    }

    override suspend fun rename(id: String, name: String): NameCheck {
        save()
        val check = checkName(name, current.filter { it.id != id }.map { it.name })
        if (check is NameCheck.Ok) detail?.let { showPage(it.copy(name = check.name)) }
        return check
    }

    override suspend fun addExercises(
        playlistId: String,
        exerciseIds: List<String>,
        shares: Map<String, Int>
    ): Boolean {
        adds += exerciseIds.toList() to shares.toMap()
        save()
        return true
    }

    override suspend fun reorder(playlistId: String, exerciseIds: List<String>) {
        save()
        orders += exerciseIds
        val page = detail ?: return
        val reordered = page.copy(
            exercises = page.exercises.inOrder(exerciseIds) { it.exerciseId }
        )
        if (publishing) showPage(reordered)
    }

    override suspend fun savePlan(playlistId: String, exerciseId: String, plan: Plan) {
        save()
        plans += plan
        detail?.let { page ->
            val exercises = page.exercises.map {
                if (it.exerciseId == exerciseId) it.copy(plan = plan) else it
            }
            showPage(page.copy(exercises = exercises))
        }
    }

    override suspend fun removeExercise(playlistId: String, exerciseId: String) {
        save()
        removals += exerciseId
        detail?.let { page ->
            showPage(page.copy(exercises = page.exercises.filter { it.exerciseId != exerciseId }))
        }
    }

    private suspend fun save() {
        gate?.await()
        if (failing) throw IllegalStateException("The disk is full")
    }
}
