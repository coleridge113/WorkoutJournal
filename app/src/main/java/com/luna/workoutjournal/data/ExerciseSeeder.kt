package com.luna.workoutjournal.data

import androidx.room3.withWriteTransaction
import com.luna.workoutjournal.data.db.AppDatabase
import com.luna.workoutjournal.data.db.ExerciseEntity
import com.luna.workoutjournal.data.db.SyncKind
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Raise this with every change to `assets/exercises.json`, or phones never get it. */
const val EXERCISE_LIST_VERSION = 1

/**
 * Puts the built-in exercise list into the database, once per version of it. It
 * adds what is missing and corrects shares. Other edits and hidden exercises stay
 * as they are.
 *
 * To correct a share, give the entry `"was": [{"share": 0, "before": 2}]`: the old
 * value and the version that replaced it. It is applied once, to a list loaded
 * from an earlier version, and only while the saved share is still the old one.
 *
 * An entry's id is a version 5 UUID in the URL namespace, made from
 * `https://github.com/yuhonas/free-exercise-db/` + the source's id. Keep that
 * recipe if the list is rebuilt, or every exercise is added a second time.
 */
class ExerciseSeeder(
    private val database: AppDatabase,
    private val version: Int = EXERCISE_LIST_VERSION,
    private val now: () -> Instant = { Instant.now() },
    /** Returns the text of `assets/exercises.json`. */
    private val readList: () -> String
) {
    private val dao = database.exerciseDao()
    private val settings = database.settingsDao()
    private val sync = database.syncDao()

    @Volatile
    private var shares: Map<String, Int?>? = null

    /** Each built-in exercise's share as the bundled list has it, by id. */
    suspend fun bundledShares(): Map<String, Int?> = shares ?: withContext(Dispatchers.IO) {
        decodeList(readList()).associate { it.id to it.share }.also { shares = it }
    }

    suspend fun seed() = withContext(Dispatchers.IO) {
        if (settings.get()?.exerciseListVersion == version) return@withContext
        val list = decodeList(readList())
        database.withWriteTransaction {
            // A list loaded before versions were saved is the first one.
            val loaded = settings.get()?.exerciseListVersion ?: 1
            dao.insertMissing(list.map { it.toEntity() })
            list.forEach { entry ->
                entry.was.filter { loaded < it.before }.forEach {
                    correct(entry.id, it.share, entry.share)
                }
            }
            settings.updateExerciseListVersion(version)
        }
    }

    /**
     * Corrects a share still at [from]. An exercise with an upload mark has a copy
     * in the cloud, or will have, so a change marks it again: otherwise that copy
     * keeps the old share and gives it to the next phone. Only inside a write
     * transaction.
     */
    private suspend fun correct(id: String, from: Int?, to: Int?) {
        val marked = sync.get(SyncKind.EXERCISE, id) != null
        val before = dao.get(id)
        dao.correctShare(id, from, to)
        if (marked && dao.get(id) != before) sync.markNow(SyncKind.EXERCISE, id, now)
    }
}

@Serializable
private data class BuiltInExercise(
    val id: String,
    val name: String,
    val muscle: String,
    val equipment: String,
    val share: Int?,
    val was: List<OldShare> = emptyList()
) {
    fun toEntity() = ExerciseEntity(id, name, muscle, equipment, share)
}

/** A share the list had until version [before]. */
@Serializable
private data class OldShare(val share: Int?, val before: Int)

private fun decodeList(json: String) = Json.decodeFromString<List<BuiltInExercise>>(json)

fun parseExercises(json: String): List<ExerciseEntity> = decodeList(json).map { it.toEntity() }
