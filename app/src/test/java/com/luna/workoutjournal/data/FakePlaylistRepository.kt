package com.luna.workoutjournal.data

import com.luna.workoutjournal.domain.NameCheck
import com.luna.workoutjournal.domain.Plan
import com.luna.workoutjournal.domain.PlaylistSummary
import com.luna.workoutjournal.domain.RotationEntry
import com.luna.workoutjournal.domain.RotationItem
import com.luna.workoutjournal.domain.checkName
import com.luna.workoutjournal.domain.nextAfterRemoving
import com.luna.workoutjournal.domain.nextAfterRemovingPlaylist
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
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

    /** Playlists with how many exercises each has; ids are as in [show]. */
    fun showCounts(vararg playlists: Pair<String, Int>) {
        current =
            playlists.map { (name, count) ->
                PlaylistSummary("id of $name", name, count, inRotation = true)
            }
        saved.tryEmit(current)
    }

    fun show(vararg names: String) {
        current = names.map { PlaylistSummary("id of $it", it, 0, inRotation = true) }
        saved.tryEmit(current)
        showRotation(*names)
    }

    private var places = emptyList<RotationEntry>()
    private var placeCount = 0

    /** Sets the rotation alone, where a name may repeat. Places are "item 0" and so on. */
    fun showRotation(vararg names: String, next: Int = 0) {
        places = names.mapIndexed { index, name ->
            RotationEntry("item $index", name, index == next, "id of $name", 0)
        }
        placeCount = names.size
        rotation.tryEmit(places)
    }

    /** Every call that edits the rotation, in the order they finished. */
    val rotationEdits = mutableListOf<String>()

    override suspend fun addToRotation(playlistId: String) {
        save()
        rotationEdits += "add $playlistId"
        val playlist = current.find { it.id == playlistId } ?: return
        val itemId = "item ${placeCount++}"
        publish(places + RotationEntry(itemId, playlist.name, places.isEmpty(), playlistId, 0))
    }

    override suspend fun removeFromRotation(itemId: String) {
        save()
        rotationEdits += "remove $itemId"
        val items = places.map { RotationItem(it.itemId, it.playlistId) }
        val nextId = places.find { it.isNext }?.itemId
        val movedTo = nextAfterRemoving(items, nextId, itemId)
        publish(places.filter { it.itemId != itemId }.nextAt(movedTo))
    }

    override suspend fun reorderRotation(itemIds: List<String>) {
        save()
        rotationEdits += "reorder ${itemIds.joinToString()}"
        publish(places.inOrder(itemIds) { it.itemId })
    }

    override suspend fun makeNext(itemId: String) {
        save()
        rotationEdits += "next $itemId"
        if (places.any { it.itemId == itemId }) publish(places.nextAt(itemId))
    }

    private fun List<RotationEntry>.nextAt(itemId: String?) =
        map { it.copy(isNext = it.itemId == itemId) }

    private fun publish(entries: List<RotationEntry>) {
        places = entries
        if (publishing) rotation.tryEmit(entries)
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
        val id = "id of ${check.name}"
        current = current + PlaylistSummary(id, check.name, 0, inRotation = true)
        saved.tryEmit(current)
        // Added to the rotation as it is, which may repeat a playlist.
        places += RotationEntry("item ${placeCount++}", check.name, places.isEmpty(), id, 0)
        rotation.tryEmit(places)
        return CreateResult.Created(id)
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
        current = current.filter { it.id != id }
        saved.tryEmit(current)
        val items = places.map { RotationItem(it.itemId, it.playlistId) }
        val nextId = places.find { it.isNext }?.itemId
        val movedTo = nextAfterRemovingPlaylist(items, nextId, id)
        places = places.filter { it.playlistId != id }.nextAt(movedTo)
        rotation.tryEmit(places)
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
