package com.luna.workoutjournal.data

import com.luna.workoutjournal.domain.Exercise
import com.luna.workoutjournal.domain.NameCheck
import com.luna.workoutjournal.domain.WeightUnit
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

    /** The notes saved, as given. */
    val notes = mutableListOf<Pair<String, String>>()

    /** The units saved. */
    val units = mutableListOf<Pair<String, WeightUnit?>>()

    /** The loadings saved, as per side and bar. */
    val loadings = mutableListOf<Triple<String, Boolean, Long?>>()

    /** Every call to [createOwn]. */
    val creates = mutableListOf<Exercise>()

    /** Every call to [editOwn] that saved. */
    val edits = mutableListOf<Exercise>()

    /** Every call to [deleteOwn] that deleted. */
    val deletes = mutableListOf<String>()

    var deleteCalls = 0

    /** What [playlistsWith] gives, by exercise id. */
    var playlists = emptyMap<String, List<String>>()

    private val deleted = mutableMapOf<String, Exercise>()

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

    override suspend fun setNote(exerciseId: String, note: String) {
        save()
        notes += exerciseId to note
    }

    override suspend fun setUnit(exerciseId: String, unit: WeightUnit?) {
        save()
        units += exerciseId to unit
    }

    /** Set to hold the next loading only, so that a later one could pass it. */
    var slowLoading: CompletableDeferred<Unit>? = null

    override suspend fun setLoading(exerciseId: String, perSide: Boolean, barGrams: Long?) {
        slowLoading?.also { slowLoading = null }?.await()
        save()
        loadings += Triple(exerciseId, perSide, barGrams)
    }

    override suspend fun loadBuiltIn() {
        loads++
        save()
        show(*builtIn.toTypedArray())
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

    override suspend fun editOwn(
        id: String,
        name: String,
        muscle: String,
        sharePercent: Int
    ): NameCheck? {
        save()
        val old = current.find { it.id == id } ?: return null
        require(old.isCustom)
        val check = if (name.trim() == old.name) {
            NameCheck.Ok(old.name)
        } else {
            checkName(name, current.filter { it.id != id }.map { it.name })
        }
        if (check is NameCheck.Ok) {
            val exercise = Exercise(id, check.name, muscle, sharePercent, isCustom = true)
            edits += exercise
            show(*current.map { if (it.id == id) exercise else it }.toTypedArray())
        }
        return check
    }

    override suspend fun deleteOwn(id: String) {
        deleteCalls++
        save()
        val old = current.find { it.id == id } ?: return
        require(old.isCustom)
        deletes += id
        deleted[id] = old
        show(*current.filter { it.id != id }.toTypedArray())
    }

    override suspend fun playlistsWith(id: String): List<String> {
        check(!failing) { "The disk is full" }
        return playlists[id].orEmpty()
    }

    override suspend fun exercise(id: String): Exercise? {
        check(!failing) { "The disk is full" }
        return current.find { it.id == id } ?: deleted[id]
    }

    private suspend fun save() {
        gate?.await()
        check(!failing) { "The disk is full" }
    }
}
