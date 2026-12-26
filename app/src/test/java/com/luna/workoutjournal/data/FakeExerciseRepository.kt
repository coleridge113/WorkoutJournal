package com.luna.workoutjournal.data

import com.luna.workoutjournal.domain.Exercise
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

/** Only remembers the shares it is given. */
class FakeExerciseRepository : ExerciseRepository {
    override val exercises: Flow<List<Exercise>> = emptyFlow()
    override val usedIds: Flow<Set<String>> = emptyFlow()

    val shares = mutableListOf<Pair<String, Int>>()

    var failing = false

    override suspend fun setShare(exerciseId: String, percent: Int) {
        check(!failing) { "The disk is full" }
        shares += exerciseId to percent
    }

    override suspend fun loadBuiltIn(): Unit = error("Not faked")

    override suspend fun addToPlaylist(
        playlistId: String,
        exerciseIds: List<String>,
        shares: Map<String, Int>
    ): Boolean = error("Not faked")

    override suspend fun createOwn(name: String, muscle: String, sharePercent: Int): CreateResult =
        error("Not faked")
}
