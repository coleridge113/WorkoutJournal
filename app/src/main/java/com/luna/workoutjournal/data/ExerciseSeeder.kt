package com.luna.workoutjournal.data

import com.luna.workoutjournal.data.db.ExerciseDao
import com.luna.workoutjournal.data.db.ExerciseEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Puts the built-in exercise list into the database. It only adds what is
 * missing, so edits and hidden exercises stay as they are.
 *
 * An entry's id is a version 5 UUID in the URL namespace, made from
 * `https://github.com/yuhonas/free-exercise-db/` + the source's id. Keep that
 * recipe if the list is rebuilt, or every exercise is added a second time.
 */
class ExerciseSeeder(
    private val dao: ExerciseDao,
    /** Returns the text of `assets/exercises.json`. */
    private val readList: () -> String
) {
    suspend fun seed() = withContext(Dispatchers.IO) {
        dao.insertMissing(parseExercises(readList()))
    }
}

@Serializable
private data class BuiltInExercise(
    val id: String,
    val name: String,
    val muscle: String,
    val equipment: String,
    val share: Int?
)

fun parseExercises(json: String): List<ExerciseEntity> =
    Json.decodeFromString<List<BuiltInExercise>>(json).map {
        ExerciseEntity(it.id, it.name, it.muscle, it.equipment, it.share)
    }
