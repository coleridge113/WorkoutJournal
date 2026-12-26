package com.luna.workoutjournal.data

import androidx.room3.withReadTransaction
import androidx.room3.withWriteTransaction
import com.luna.workoutjournal.data.db.AppDatabase
import com.luna.workoutjournal.data.db.LoggedSetEntity
import com.luna.workoutjournal.data.db.PlaylistExerciseEntity
import com.luna.workoutjournal.data.db.SettingsEntity
import com.luna.workoutjournal.data.db.WorkoutEntity
import com.luna.workoutjournal.data.db.WorkoutExerciseEntity
import com.luna.workoutjournal.domain.BODY_WEIGHT_GRAMS
import com.luna.workoutjournal.domain.FinishResult
import com.luna.workoutjournal.domain.FinishedSummary
import com.luna.workoutjournal.domain.OpenWorkout
import com.luna.workoutjournal.domain.Plan
import com.luna.workoutjournal.domain.PreFill
import com.luna.workoutjournal.domain.Rating
import com.luna.workoutjournal.domain.RotationItem
import com.luna.workoutjournal.domain.SetValues
import com.luna.workoutjournal.domain.StartResult
import com.luna.workoutjournal.domain.WorkoutDetail
import com.luna.workoutjournal.domain.WorkoutExercise
import com.luna.workoutjournal.domain.WorkoutSet
import com.luna.workoutjournal.domain.isStale
import com.luna.workoutjournal.domain.nextAfterFinish
import com.luna.workoutjournal.domain.preFill as preFillRule
import com.luna.workoutjournal.domain.rateWorkout
import com.luna.workoutjournal.domain.restLength
import com.luna.workoutjournal.domain.setVolumeGrams
import com.luna.workoutjournal.domain.swapSplit
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

interface WorkoutRepository {
    /** The unfinished workout, if there is one. */
    val openWorkout: Flow<OpenWorkout?>

    val lastFinished: Flow<FinishedSummary?>

    /**
     * Starts a workout with its own copy of the playlist's exercises, or resumes
     * the one open for it. An open workout without sets is dropped first.
     */
    suspend fun start(playlistId: String): StartResult

    /** Both happen or neither. If the playlist can't start, nothing is finished. */
    suspend fun finishAndStart(openWorkoutId: String, playlistId: String): StartResult

    /** Null once the workout is finished or gone. */
    fun workout(id: String): Flow<WorkoutDetail?>

    /**
     * False, saving nothing, unless [setNumber] is the exercise's next one. The
     * exercise must be in today's list.
     */
    suspend fun logSet(
        workoutId: String,
        exerciseId: String,
        setNumber: Int,
        weightGrams: Long,
        reps: Int
    ): Boolean

    /** Changes the weight and reps of a set in an unfinished workout, and nothing else. */
    suspend fun correctSet(setId: String, weightGrams: Long, reps: Int)

    /**
     * Saves the answered [shares] and adds [exerciseIds] to the end of today's
     * list in that order, skipping any already there. False, changing nothing,
     * if a share would still be unknown.
     */
    suspend fun addExercises(
        workoutId: String,
        exerciseIds: List<String>,
        shares: Map<String, Int>
    ): Boolean

    /**
     * Puts [newId] in the place of [oldId] for today. An exercise with sets stays,
     * planned for the sets done, and the new one follows it with the sets left.
     * False, changing nothing, if [oldId] isn't there or has no sets left, [newId]
     * is already there, or its share would be unknown.
     */
    suspend fun swapExercise(
        workoutId: String,
        oldId: String,
        newId: String,
        shares: Map<String, Int>
    ): Boolean

    /**
     * False, changing nothing, if it has sets, is the only one in today's list or
     * isn't there.
     */
    suspend fun removeExercise(workoutId: String, exerciseId: String): Boolean

    /**
     * Saves the body weight, within [BODY_WEIGHT_GRAMS], and counts it for the
     * unfinished workout's sets too.
     */
    suspend fun setBodyWeight(grams: Long)

    suspend fun undoLastSet(workoutId: String)

    /** What the next set of this exercise starts out showing. */
    suspend fun preFill(workoutId: String, exerciseId: String): PreFill

    suspend fun finish(workoutId: String): FinishResult

    /** Deletes an unfinished workout and its sets. A finished one stays. */
    suspend fun discard(workoutId: String)

    /** As [discard], but only if nothing was logged. */
    suspend fun discardIfEmpty(workoutId: String)
}

class RoomWorkoutRepository(
    private val database: AppDatabase,
    private val now: () -> Instant,
    private val zone: () -> ZoneId
) : WorkoutRepository {
    private val workouts = database.workoutDao()
    private val settings = database.settingsDao()

    override val openWorkout: Flow<OpenWorkout?> get() = workouts.openSummary()

    override val lastFinished: Flow<FinishedSummary?> get() = workouts.lastFinished()

    override suspend fun start(playlistId: String): StartResult =
        database.withWriteTransaction { startNow(playlistId) }

    override suspend fun finishAndStart(openWorkoutId: String, playlistId: String): StartResult =
        database.withWriteTransaction {
            if (startable(playlistId).isEmpty()) {
                StartResult.CannotStart
            } else {
                workouts.open()?.takeIf { it.id == openWorkoutId }?.let { finishOpen(it) }
                startNow(playlistId)
            }
        }

    override suspend fun discard(workoutId: String) {
        database.withWriteTransaction {
            openWorkoutWith(workoutId)?.let { workouts.delete(it) }
        }
    }

    override suspend fun discardIfEmpty(workoutId: String) {
        database.withWriteTransaction {
            openWorkoutWith(workoutId)
                ?.takeIf { workouts.sets(it.id).isEmpty() }
                ?.let { workouts.delete(it) }
        }
    }

    /** Only inside a write transaction. */
    private suspend fun startNow(playlistId: String): StartResult {
        val open = workouts.open()
        val openSets = open?.let { workouts.sets(it.id) }.orEmpty()
        // An empty one from another day isn't resumed: it would keep that date.
        if (open != null && open.playlistId == playlistId &&
            (openSets.isNotEmpty() || !isStale(open.startedAt, now().toEpochMilli()))
        ) {
            return StartResult.Started(open.id)
        }

        val entries = startable(playlistId)
        if (entries.isEmpty()) return StartResult.CannotStart
        if (open != null) {
            if (openSets.isNotEmpty()) {
                val playlist = checkNotNull(database.playlistDao().get(open.playlistId))
                return StartResult.OtherOpen(open.id, playlist.name)
            }
            workouts.delete(open)
        }
        return StartResult.Started(create(playlistId, entries))
    }

    /** What a workout of this playlist would hold: nothing once it is deleted. */
    private suspend fun startable(playlistId: String): List<PlaylistExerciseEntity> {
        val playlist = database.playlistDao().get(playlistId)
        if (playlist == null || playlist.hiddenAt != null) return emptyList()
        return database.playlistDao().exercises(playlistId)
    }

    /** Only inside a write transaction. */
    private suspend fun create(playlistId: String, entries: List<PlaylistExerciseEntity>): String {
        val startedAt = now()
        val workout =
            WorkoutEntity(
                id = newId(),
                playlistId = playlistId,
                date = startedAt.atZone(zone()).toLocalDate(),
                startedAt = startedAt.toEpochMilli()
            )
        workouts.insert(workout)
        entries.forEachIndexed { position, entry ->
            workouts.insert(
                WorkoutExerciseEntity(
                    id = newId(),
                    workoutId = workout.id,
                    exerciseId = entry.exerciseId,
                    position = position,
                    plannedSets = entry.plannedSets,
                    plannedReps = entry.plannedReps,
                    plannedWeightGrams = entry.plannedWeightGrams,
                    restSeconds = entry.restSeconds
                )
            )
        }
        return workout.id
    }

    override fun workout(id: String): Flow<WorkoutDetail?> = database.invalidationTracker
        .createFlow(
            "workout",
            "workout_exercise",
            "logged_set",
            "exercise",
            "playlist",
            "settings"
        )
        .map { database.withReadTransaction { detail(id) } }
        .distinctUntilChanged()

    /** Only inside a transaction. */
    private suspend fun detail(workoutId: String): WorkoutDetail? {
        val workout = openWorkoutWith(workoutId) ?: return null
        val saved = settings.get() ?: SettingsEntity()
        val logged = workouts.sets(workoutId)
        val sets = logged.groupBy { it.exerciseId }
        val exercises =
            workouts.exercises(workoutId).map { entry ->
                val exercise = checkNotNull(database.exerciseDao().get(entry.exerciseId))
                WorkoutExercise(
                    exerciseId = entry.exerciseId,
                    name = exercise.name,
                    sharePercent = exercise.bodyWeightSharePercent,
                    plan =
                        Plan(
                            entry.plannedSets,
                            entry.plannedReps,
                            entry.plannedWeightGrams,
                            entry.restSeconds
                        ),
                    restSeconds = restLength(entry.restSeconds, saved.defaultRestSeconds),
                    sets =
                        sets[entry.exerciseId].orEmpty()
                            .sortedBy { it.setNumber }
                            .map { it.toWorkoutSet() },
                    lastTimeSets = workouts.lastTimeSets(entry.exerciseId).map { it.toValues() }
                )
            }
        return WorkoutDetail(
            id = workoutId,
            playlistName = checkNotNull(database.playlistDao().get(workout.playlistId)).name,
            date = workout.date,
            // By the order logged, as in the open workout's summary.
            lastActivity = logged.lastOrNull()?.loggedAt ?: workout.startedAt,
            bodyWeightGrams = saved.bodyWeightGrams,
            earlierVolumes = workouts.finishedVolumes(workout.playlistId),
            exercises = exercises
        )
    }

    override suspend fun logSet(
        workoutId: String,
        exerciseId: String,
        setNumber: Int,
        weightGrams: Long,
        reps: Int
    ): Boolean {
        requireSetValues(weightGrams, reps)
        return database.withWriteTransaction {
            unfinished(workoutId)
            require(workouts.exercises(workoutId).any { it.exerciseId == exerciseId }) {
                "Not in today's list"
            }
            val exercise = requireNotNull(database.exerciseDao().get(exerciseId)) { "No exercise" }
            val share =
                requireNotNull(exercise.bodyWeightSharePercent) { "Body-weight share unknown" }
            val bodyWeight = settings.get()?.bodyWeightGrams
            require(share == 0 || bodyWeight != null) { "Body weight missing" }

            val sets = workouts.sets(workoutId)
            val expected = setNumber == nextSetNumber(sets.filter { it.exerciseId == exerciseId })
            if (expected) {
                workouts.insert(
                    LoggedSetEntity(
                        id = newId(),
                        workoutId = workoutId,
                        exerciseId = exerciseId,
                        setNumber = setNumber,
                        weightGrams = weightGrams,
                        reps = reps,
                        bodyWeightGrams = bodyWeight ?: 0,
                        sharePercent = share,
                        loggedAt = now().toEpochMilli(),
                        sequence = (sets.lastOrNull()?.sequence ?: 0) + 1
                    )
                )
            }
            expected
        }
    }

    override suspend fun correctSet(setId: String, weightGrams: Long, reps: Int) {
        requireSetValues(weightGrams, reps)
        val corrected = workouts.correctOpenSet(setId, weightGrams, reps)
        require(corrected == 1) { "No set of an unfinished workout" }
    }

    override suspend fun addExercises(
        workoutId: String,
        exerciseIds: List<String>,
        shares: Map<String, Int>
    ): Boolean = database.withWriteTransaction {
        unfinished(workoutId)
        val entries = workouts.exercises(workoutId)
        val there = entries.map { it.exerciseId }.toSet()
        val added = exerciseIds.distinct().filterNot { it in there }
        val known = database.exerciseDao().saveAnsweredShares(added, shares)
        if (known) {
            // A removal leaves a gap, so the count isn't the next position.
            val start = (entries.lastOrNull()?.position ?: -1) + 1
            val plan = Plan()
            added.forEachIndexed { index, exerciseId ->
                workouts.insert(
                    WorkoutExerciseEntity(
                        id = newId(),
                        workoutId = workoutId,
                        exerciseId = exerciseId,
                        position = start + index,
                        plannedSets = plan.sets,
                        plannedReps = plan.reps
                    )
                )
            }
        }
        known
    }

    override suspend fun swapExercise(
        workoutId: String,
        oldId: String,
        newId: String,
        shares: Map<String, Int>
    ): Boolean = database.withWriteTransaction {
        unfinished(workoutId)
        val entries = workouts.exercises(workoutId)
        val old = entries.firstOrNull { it.exerciseId == oldId }
        if (old == null || entries.any { it.exerciseId == newId }) {
            return@withWriteTransaction false
        }
        val logged = todaySets(workoutId, oldId).size
        val split = swapSplit(old.plannedSets, logged)
        // The shares are asked last, so that a refused swap saves none.
        if (split.given == 0 ||
            !database.exerciseDao().saveAnsweredShares(listOf(newId), shares)
        ) {
            return@withWriteTransaction false
        }

        val position =
            if (logged == 0) {
                workouts.delete(old)
                old.position
            } else {
                workouts.update(old.copy(plannedSets = split.kept))
                workouts.makeRoomAfter(workoutId, old.position)
                old.position + 1
            }
        workouts.insert(
            WorkoutExerciseEntity(
                id = newId(),
                workoutId = workoutId,
                exerciseId = newId,
                position = position,
                plannedSets = split.given,
                plannedReps = old.plannedReps,
                restSeconds = old.restSeconds
            )
        )
        true
    }

    override suspend fun removeExercise(workoutId: String, exerciseId: String): Boolean =
        database.withWriteTransaction {
            unfinished(workoutId)
            val entries = workouts.exercises(workoutId)
            val entry = entries.firstOrNull { it.exerciseId == exerciseId }
            val removable =
                entry != null && entries.size > 1 && todaySets(workoutId, exerciseId).isEmpty()
            if (removable) workouts.delete(checkNotNull(entry))
            removable
        }

    override suspend fun setBodyWeight(grams: Long) {
        require(grams in BODY_WEIGHT_GRAMS) { "A body weight is 20 to 300 kg" }
        database.withWriteTransaction {
            settings.updateBodyWeight(grams)
            workouts.setOpenBodyWeight(grams)
        }
    }

    override suspend fun undoLastSet(workoutId: String) {
        database.withWriteTransaction {
            unfinished(workoutId)
            workouts.lastSet(workoutId)?.let { workouts.delete(it) }
        }
    }

    override suspend fun preFill(workoutId: String, exerciseId: String): PreFill =
        database.withReadTransaction {
            val today = todaySets(workoutId, exerciseId)
            val planned = workouts.exercises(workoutId).firstOrNull { it.exerciseId == exerciseId }
            preFillRule(
                setNumber = nextSetNumber(today),
                lastTimeSets = workouts.lastTimeSets(exerciseId).map { it.toValues() },
                todaySets = today.map { it.toValues() },
                planned = PreFill(planned?.plannedWeightGrams, planned?.plannedReps)
            )
        }

    override suspend fun finish(workoutId: String): FinishResult = database.withWriteTransaction {
        val workout = workouts.get(workoutId)
        when {
            workout == null -> FinishResult.Discarded
            workout.finishedAt != null -> workout.savedResult()
            else -> finishOpen(workout)
        }
    }

    /** Only inside a write transaction. */
    private suspend fun finishOpen(workout: WorkoutEntity): FinishResult {
        val sets = workouts.sets(workout.id)
        if (sets.isEmpty()) {
            workouts.delete(workout)
            return FinishResult.Discarded
        }
        val volume =
            sets.sumOf {
                setVolumeGrams(it.weightGrams, it.reps, it.bodyWeightGrams, it.sharePercent)
            }
        val rating = rateWorkout(volume, workouts.finishedVolumes(workout.playlistId))
        val finishing = now().toEpochMilli()
        // A workout left for hours ended with its last set, not now.
        val lastSetAt = sets.last().loggedAt
        workouts.update(
            workout.copy(
                finishedAt = if (isStale(lastSetAt, finishing)) lastSetAt else finishing,
                volumeGrams = volume,
                usualGrams = rating.usualGrams,
                level = rating.level
            )
        )
        moveRotationOn(workout.playlistId)
        return FinishResult.Finished(volume, rating)
    }

    private suspend fun moveRotationOn(finishedPlaylistId: String) {
        val items = database.rotationDao().items().map { RotationItem(it.id, it.playlistId) }
        val nextId = settings.get()?.nextRotationItemId
        val movedTo = nextAfterFinish(items, nextId, finishedPlaylistId)
        if (movedTo != nextId) settings.moveMarker(movedTo)
    }

    private suspend fun openWorkoutWith(workoutId: String) =
        workouts.get(workoutId)?.takeIf { it.finishedAt == null }

    private suspend fun unfinished(workoutId: String) {
        val workout = requireNotNull(workouts.get(workoutId)) { "No workout" }
        require(workout.finishedAt == null) { "The workout is finished" }
    }

    private suspend fun todaySets(workoutId: String, exerciseId: String) =
        workouts.sets(workoutId).filter { it.exerciseId == exerciseId }

    private fun nextSetNumber(sets: List<LoggedSetEntity>) =
        (sets.maxOfOrNull { it.setNumber } ?: 0) + 1
}

private fun WorkoutEntity.savedResult() = FinishResult.Finished(
    volumeGrams = checkNotNull(volumeGrams),
    rating = Rating(usualGrams, checkNotNull(level))
)

private fun requireSetValues(weightGrams: Long, reps: Int) {
    require(reps >= 1) { "A set needs at least one rep" }
    require(weightGrams >= 0) { "Weight can't be below 0" }
}

private fun LoggedSetEntity.toValues() = SetValues(setNumber, weightGrams, reps)

private fun LoggedSetEntity.toWorkoutSet() = WorkoutSet(
    id = id,
    setNumber = setNumber,
    weightGrams = weightGrams,
    reps = reps,
    bodyWeightGrams = bodyWeightGrams,
    sharePercent = sharePercent,
    loggedAt = loggedAt,
    sequence = sequence
)
